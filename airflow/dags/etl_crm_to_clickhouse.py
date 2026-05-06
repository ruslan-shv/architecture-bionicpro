"""
ETL DAG: CRM PostgreSQL → ClickHouse OLAP
Extracts clients and telemetry from CRM, loads into ClickHouse,
then builds a daily aggregated report materialized view (report_user_daily).
Scheduled to run daily at 02:00 UTC.
"""

from datetime import datetime, timedelta

from airflow import DAG
from airflow.operators.python import PythonOperator
from airflow.providers.postgres.hooks.postgres import PostgresHook
from airflow.providers.http.hooks.http import HttpHook

import json
import logging

logger = logging.getLogger(__name__)

CLICKHOUSE_HTTP_CONN = "clickhouse_http"
CRM_POSTGRES_CONN = "crm_postgres"

default_args = {
    "owner": "bionicpro",
    "depends_on_past": False,
    "email_on_failure": False,
    "retries": 2,
    "retry_delay": timedelta(minutes=5),
}


def _execute_clickhouse(sql: str):
    hook = HttpHook(method="POST", http_conn_id=CLICKHOUSE_HTTP_CONN)
    response = hook.run(endpoint="/", data=sql, headers={"Content-Type": "text/plain"})
    if response.status_code != 200:
        raise Exception(f"ClickHouse error: {response.text}")
    return response.text


def extract_and_load_clients(**context):
    pg = PostgresHook(postgres_conn_id=CRM_POSTGRES_CONN)
    rows = pg.get_records(
        "SELECT id, keycloak_id, username, email, first_name, last_name, "
        "prosthesis_model, region, created_at FROM clients"
    )
    if not rows:
        logger.info("No clients found in CRM")
        return

    values = []
    for r in rows:
        created = r[8].strftime("%Y-%m-%d %H:%M:%S") if r[8] else "1970-01-01 00:00:00"
        vals = ", ".join([
            str(r[0]),
            f"'{r[1]}'", f"'{r[2]}'", f"'{r[3] or ''}'",
            f"'{r[4] or ''}'", f"'{r[5] or ''}'",
            f"'{r[6] or ''}'", f"'{r[7] or ''}'",
            f"'{created}'"
        ])
        values.append(f"({vals})")

    insert_sql = (
        "INSERT INTO bionicpro.crm_clients "
        "(id, keycloak_id, username, email, first_name, last_name, "
        "prosthesis_model, region, created_at) VALUES " + ", ".join(values)
    )
    _execute_clickhouse(insert_sql)
    logger.info("Loaded %d clients into ClickHouse", len(rows))


def extract_and_load_telemetry(**context):
    execution_date = context["ds"]
    pg = PostgresHook(postgres_conn_id=CRM_POSTGRES_CONN)

    rows = pg.get_records(
        "SELECT id, client_id, ts, steps_count, battery_level, "
        "signal_strength, error_code, wear_hours "
        "FROM telemetry WHERE ts::date = %s",
        parameters=(execution_date,),
    )
    if not rows:
        logger.info("No telemetry for %s", execution_date)
        return

    batch_size = 1000
    for i in range(0, len(rows), batch_size):
        batch = rows[i : i + batch_size]
        values = []
        for r in batch:
            ts = r[2].strftime("%Y-%m-%d %H:%M:%S") if r[2] else "1970-01-01 00:00:00"
            vals = (
                f"{r[0]}, {r[1]}, '{ts}', {r[3]}, "
                f"{r[4]}, {r[5]}, {r[6]}, {r[7]}"
            )
            values.append(f"({vals})")

        insert_sql = (
            "INSERT INTO bionicpro.crm_telemetry "
            "(id, client_id, ts, steps_count, battery_level, "
            "signal_strength, error_code, wear_hours) VALUES " + ", ".join(values)
        )
        _execute_clickhouse(insert_sql)

    logger.info("Loaded %d telemetry rows for %s", len(rows), execution_date)


def build_daily_report(**context):
    """Aggregate telemetry per client per day into the report_user_daily mart."""
    execution_date = context["ds"]

    delete_sql = (
        f"ALTER TABLE bionicpro.report_user_daily "
        f"DELETE WHERE report_date = '{execution_date}'"
    )
    _execute_clickhouse(delete_sql)

    insert_sql = f"""
    INSERT INTO bionicpro.report_user_daily
        (report_date, client_id, keycloak_id, username, full_name, email,
         prosthesis_model, region,
         total_steps, avg_battery_level, min_battery_level,
         avg_signal_strength, error_count, total_wear_hours, records_count)
    SELECT
        toDate(t.ts) AS report_date,
        c.id AS client_id,
        c.keycloak_id,
        c.username,
        concat(c.first_name, ' ', c.last_name) AS full_name,
        c.email,
        c.prosthesis_model,
        c.region,
        sum(t.steps_count) AS total_steps,
        avg(t.battery_level) AS avg_battery_level,
        min(t.battery_level) AS min_battery_level,
        avg(t.signal_strength) AS avg_signal_strength,
        countIf(t.error_code > 0) AS error_count,
        sum(t.wear_hours) AS total_wear_hours,
        count() AS records_count
    FROM bionicpro.crm_telemetry t
    JOIN bionicpro.crm_clients c ON t.client_id = c.id
    WHERE toDate(t.ts) = '{execution_date}'
    GROUP BY
        report_date, c.id, c.keycloak_id, c.username,
        full_name, c.email, c.prosthesis_model, c.region
    """
    _execute_clickhouse(insert_sql)
    logger.info("Built daily report for %s", execution_date)


REPORTS_API_URL = "http://reports-api:8001"


def invalidate_report_cache(**context):
    """Invalidate all cached reports in S3 after ETL refresh."""
    import requests
    try:
        resp = requests.post(f"{REPORTS_API_URL}/reports/cache/invalidate", timeout=30)
        resp.raise_for_status()
        logger.info("Cache invalidation response: %s", resp.json())
    except Exception as e:
        logger.warning("Cache invalidation failed (non-critical): %s", e)


with DAG(
    dag_id="etl_crm_to_clickhouse",
    default_args=default_args,
    description="Daily ETL: CRM → ClickHouse → report mart",
    schedule_interval="0 2 * * *",
    start_date=datetime(2025, 1, 1),
    catchup=False,
    tags=["bionicpro", "etl", "reports"],
) as dag:

    t_clients = PythonOperator(
        task_id="extract_and_load_clients",
        python_callable=extract_and_load_clients,
    )

    t_telemetry = PythonOperator(
        task_id="extract_and_load_telemetry",
        python_callable=extract_and_load_telemetry,
    )

    t_report = PythonOperator(
        task_id="build_daily_report",
        python_callable=build_daily_report,
    )

    t_invalidate = PythonOperator(
        task_id="invalidate_report_cache",
        python_callable=invalidate_report_cache,
    )

    t_clients >> t_telemetry >> t_report >> t_invalidate
