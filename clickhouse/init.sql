CREATE DATABASE IF NOT EXISTS bionicpro;

CREATE TABLE IF NOT EXISTS bionicpro.crm_clients (
    id UInt32,
    keycloak_id String,
    username String,
    email String,
    first_name String,
    last_name String,
    prosthesis_model String,
    region String,
    created_at DateTime
) ENGINE = ReplacingMergeTree()
ORDER BY id;

CREATE TABLE IF NOT EXISTS bionicpro.crm_telemetry (
    id UInt64,
    client_id UInt32,
    ts DateTime,
    steps_count UInt32,
    battery_level Float32,
    signal_strength Float32,
    error_code UInt16,
    wear_hours Float32
) ENGINE = ReplacingMergeTree()
ORDER BY (client_id, ts, id);

CREATE TABLE IF NOT EXISTS bionicpro.report_user_daily (
    report_date Date,
    client_id UInt32,
    keycloak_id String,
    username String,
    full_name String,
    email String,
    prosthesis_model String,
    region String,
    total_steps UInt64,
    avg_battery_level Float32,
    min_battery_level Float32,
    avg_signal_strength Float32,
    error_count UInt32,
    total_wear_hours Float32,
    records_count UInt32,
    etl_loaded_at DateTime DEFAULT now()
) ENGINE = ReplacingMergeTree(etl_loaded_at)
ORDER BY (report_date, client_id);

-- ============================================================
-- CDC: Kafka Engine tables for Debezium CDC events
-- ============================================================

CREATE TABLE IF NOT EXISTS bionicpro.kafka_cdc_clients (
    message String
) ENGINE = Kafka
SETTINGS
    kafka_broker_list = 'kafka:9092',
    kafka_topic_list = 'crm.public.clients',
    kafka_group_name = 'clickhouse_clients_consumer',
    kafka_format = 'JSONAsString',
    kafka_num_consumers = 1;

CREATE TABLE IF NOT EXISTS bionicpro.kafka_cdc_telemetry (
    message String
) ENGINE = Kafka
SETTINGS
    kafka_broker_list = 'kafka:9092',
    kafka_topic_list = 'crm.public.telemetry',
    kafka_group_name = 'clickhouse_telemetry_consumer',
    kafka_format = 'JSONAsString',
    kafka_num_consumers = 1;

-- Target tables for CDC data (ReplacingMergeTree to handle updates)

CREATE TABLE IF NOT EXISTS bionicpro.cdc_clients (
    id UInt32,
    keycloak_id String,
    username String,
    email String,
    first_name String,
    last_name String,
    prosthesis_model String,
    region String,
    created_at DateTime,
    _op String,
    _ts_ms UInt64
) ENGINE = ReplacingMergeTree(_ts_ms)
ORDER BY id;

CREATE TABLE IF NOT EXISTS bionicpro.cdc_telemetry (
    id UInt64,
    client_id UInt32,
    ts DateTime,
    steps_count UInt32,
    battery_level Float32,
    signal_strength Float32,
    error_code UInt16,
    wear_hours Float32,
    _op String,
    _ts_ms UInt64
) ENGINE = ReplacingMergeTree(_ts_ms)
ORDER BY (client_id, ts, id);

-- Materialized Views: consume from Kafka and insert into target tables

CREATE MATERIALIZED VIEW IF NOT EXISTS bionicpro.mv_cdc_clients
TO bionicpro.cdc_clients AS
SELECT
    JSONExtractUInt(JSONExtractRaw(message, 'after'), 'id') AS id,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'keycloak_id') AS keycloak_id,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'username') AS username,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'email') AS email,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'first_name') AS first_name,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'last_name') AS last_name,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'prosthesis_model') AS prosthesis_model,
    JSONExtractString(JSONExtractRaw(message, 'after'), 'region') AS region,
    now() AS created_at,
    JSONExtractString(message, 'op') AS _op,
    JSONExtractUInt(JSONExtractRaw(message, 'source'), 'ts_ms') AS _ts_ms
FROM bionicpro.kafka_cdc_clients
WHERE JSONExtractString(message, 'op') IN ('c', 'r', 'u');

CREATE MATERIALIZED VIEW IF NOT EXISTS bionicpro.mv_cdc_telemetry
TO bionicpro.cdc_telemetry AS
SELECT
    JSONExtractUInt(JSONExtractRaw(message, 'after'), 'id') AS id,
    JSONExtractUInt(JSONExtractRaw(message, 'after'), 'client_id') AS client_id,
    fromUnixTimestamp64Milli(JSONExtractInt(JSONExtractRaw(message, 'after'), 'ts') / 1000) AS ts,
    JSONExtractUInt(JSONExtractRaw(message, 'after'), 'steps_count') AS steps_count,
    JSONExtractFloat(JSONExtractRaw(message, 'after'), 'battery_level') AS battery_level,
    JSONExtractFloat(JSONExtractRaw(message, 'after'), 'signal_strength') AS signal_strength,
    JSONExtractUInt(JSONExtractRaw(message, 'after'), 'error_code') AS error_code,
    JSONExtractFloat(JSONExtractRaw(message, 'after'), 'wear_hours') AS wear_hours,
    JSONExtractString(message, 'op') AS _op,
    JSONExtractUInt(JSONExtractRaw(message, 'source'), 'ts_ms') AS _ts_ms
FROM bionicpro.kafka_cdc_telemetry
WHERE JSONExtractString(message, 'op') IN ('c', 'r', 'u');

-- CDC Report Mart: aggregated daily view built from CDC tables

CREATE TABLE IF NOT EXISTS bionicpro.cdc_report_user_daily (
    report_date Date,
    client_id UInt32,
    keycloak_id String,
    username String,
    full_name String,
    email String,
    prosthesis_model String,
    region String,
    total_steps UInt64,
    avg_battery_level Float32,
    min_battery_level Float32,
    avg_signal_strength Float32,
    error_count UInt32,
    total_wear_hours Float32,
    records_count UInt32,
    updated_at DateTime DEFAULT now()
) ENGINE = ReplacingMergeTree(updated_at)
ORDER BY (report_date, client_id);

-- This MV auto-aggregates telemetry into daily reports as CDC data arrives
CREATE MATERIALIZED VIEW IF NOT EXISTS bionicpro.mv_cdc_report_daily
TO bionicpro.cdc_report_user_daily AS
SELECT
    toDate(t.ts) AS report_date,
    t.client_id AS client_id,
    c.keycloak_id AS keycloak_id,
    c.username AS username,
    concat(c.first_name, ' ', c.last_name) AS full_name,
    c.email AS email,
    c.prosthesis_model AS prosthesis_model,
    c.region AS region,
    sum(t.steps_count) AS total_steps,
    avg(t.battery_level) AS avg_battery_level,
    min(t.battery_level) AS min_battery_level,
    avg(t.signal_strength) AS avg_signal_strength,
    countIf(t.error_code > 0) AS error_count,
    sum(t.wear_hours) AS total_wear_hours,
    count() AS records_count
FROM bionicpro.cdc_telemetry t
INNER JOIN bionicpro.cdc_clients c ON t.client_id = c.id
GROUP BY
    report_date, t.client_id, c.keycloak_id, c.username,
    full_name, c.email, c.prosthesis_model, c.region;
