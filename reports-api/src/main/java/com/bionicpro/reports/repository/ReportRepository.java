package com.bionicpro.reports.repository;

import com.bionicpro.reports.model.UserDailyReport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

@Repository
public class ReportRepository {

    private static final String CDC_TABLE = "bionicpro.cdc_report_user_daily";
    private static final String ETL_TABLE = "bionicpro.report_user_daily";

    private final JdbcTemplate jdbcTemplate;

    public ReportRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Primary lookup — CDC mart (real-time via Debezium → Kafka → ClickHouse).
     * Falls back to ETL mart if CDC table is empty.
     */
    public List<UserDailyReport> findByUsername(String username,
                                                LocalDate from,
                                                LocalDate to) {
        List<UserDailyReport> result = queryTable(CDC_TABLE, "username", username, from, to);
        if (result.isEmpty()) {
            result = queryTable(ETL_TABLE, "username", username, from, to);
        }
        return result;
    }

    public List<UserDailyReport> findByKeycloakId(String keycloakId,
                                                   LocalDate from,
                                                   LocalDate to) {
        List<UserDailyReport> result = queryTable(CDC_TABLE, "keycloak_id", keycloakId, from, to);
        if (result.isEmpty()) {
            result = queryTable(ETL_TABLE, "keycloak_id", keycloakId, from, to);
        }
        return result;
    }

    public LocalDate getLastProcessedDate() {
        for (String table : new String[]{CDC_TABLE, ETL_TABLE}) {
            try {
                String sql = "SELECT max(report_date) FROM " + table;
                String result = jdbcTemplate.queryForObject(sql, String.class);
                if (result != null && !result.isEmpty() && !"1970-01-01".equals(result)) {
                    return LocalDate.parse(result);
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private List<UserDailyReport> queryTable(String table, String filterColumn,
                                              String filterValue,
                                              LocalDate from, LocalDate to) {
        String sql = "SELECT report_date, client_id, keycloak_id, username, full_name, "
                + "email, prosthesis_model, region, total_steps, avg_battery_level, "
                + "min_battery_level, avg_signal_strength, error_count, "
                + "total_wear_hours, records_count "
                + "FROM " + table + " "
                + "WHERE " + filterColumn + " = ? AND report_date >= ? AND report_date <= ? "
                + "ORDER BY report_date DESC";

        try {
            return jdbcTemplate.query(sql, new ReportRowMapper(), filterValue,
                    from.toString(), to.toString());
        } catch (Exception e) {
            return List.of();
        }
    }

    private static class ReportRowMapper implements RowMapper<UserDailyReport> {
        @Override
        public UserDailyReport mapRow(ResultSet rs, int rowNum) throws SQLException {
            UserDailyReport r = new UserDailyReport();
            r.setReportDate(LocalDate.parse(rs.getString("report_date")));
            r.setClientId(rs.getInt("client_id"));
            r.setKeycloakId(rs.getString("keycloak_id"));
            r.setUsername(rs.getString("username"));
            r.setFullName(rs.getString("full_name"));
            r.setEmail(rs.getString("email"));
            r.setProsthesisModel(rs.getString("prosthesis_model"));
            r.setRegion(rs.getString("region"));
            r.setTotalSteps(rs.getLong("total_steps"));
            r.setAvgBatteryLevel(rs.getFloat("avg_battery_level"));
            r.setMinBatteryLevel(rs.getFloat("min_battery_level"));
            r.setAvgSignalStrength(rs.getFloat("avg_signal_strength"));
            r.setErrorCount(rs.getInt("error_count"));
            r.setTotalWearHours(rs.getFloat("total_wear_hours"));
            r.setRecordsCount(rs.getInt("records_count"));
            return r;
        }
    }
}
