package com.smartelectricity.db;

import com.smartelectricity.model.AreaResult;
import com.smartelectricity.model.RunReport;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Persists completed PDC runs and exposes the latest run for analytics.
 * SQLite database is created in the application's working directory.
 */
public final class ResultRepository {

    private static final String URL = "jdbc:sqlite:smart_electricity.db";

    public ResultRepository() {
        try (Connection c = DriverManager.getConnection(URL);
             Statement st = c.createStatement()) {

            st.execute("""
                    CREATE TABLE IF NOT EXISTS runs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        mode TEXT,
                        started_at TEXT,
                        elapsed_ms INTEGER,
                        workers INTEGER,
                        total_records INTEGER
                    )
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS area_results (
                        run_id INTEGER,
                        area TEXT,
                        area_type TEXT,
                        total_kwh REAL,
                        avg_kwh REAL,
                        max_kwh REAL,
                        peak_hour INTEGER,
                        capacity_kwh REAL,
                        overload_count INTEGER,
                        status TEXT,
                        processed_by TEXT
                    )
                    """);
        } catch (SQLException e) {
            throw new IllegalStateException("Database initialization failed: " + e.getMessage(), e);
        }
    }

    public void save(RunReport report) {
        String insertRun = """
                INSERT INTO runs(mode, started_at, elapsed_ms, workers, total_records)
                VALUES (?, ?, ?, ?, ?)
                """;
        String insertArea = """
                INSERT INTO area_results
                (run_id, area, area_type, total_kwh, avg_kwh, max_kwh,
                 peak_hour, capacity_kwh, overload_count, status, processed_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection c = DriverManager.getConnection(URL)) {
            c.setAutoCommit(false);

            long runId;
            try (PreparedStatement ps = c.prepareStatement(insertRun)) {
                ps.setString(1, report.mode());
                ps.setString(2, LocalDateTime.now().format(
                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                ps.setLong(3, report.elapsedMs());
                ps.setInt(4, report.workers());
                ps.setLong(5, report.totalRecords());
                ps.executeUpdate();
            }

            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT last_insert_rowid()")) {
                if (!rs.next()) {
                    throw new SQLException("Could not obtain the saved run ID.");
                }
                runId = rs.getLong(1);
            }

            try (PreparedStatement ps = c.prepareStatement(insertArea)) {
                for (AreaResult area : report.results()) {
                    ps.setLong(1, runId);
                    ps.setString(2, area.areaName());
                    ps.setString(3, area.areaType());
                    ps.setDouble(4, area.totalKwh());
                    ps.setDouble(5, area.avgKwh());
                    ps.setDouble(6, area.maxKwh());
                    ps.setInt(7, area.peakHour());
                    ps.setDouble(8, area.capacityKwh());
                    ps.setInt(9, area.overloadCount());
                    ps.setString(10, area.status());
                    ps.setString(11, area.processedBy());
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            c.commit();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save completed run: " + e.getMessage(), e);
        }
    }

    /** Returns the latest completed run and its area-level results, or null if none exists. */
    public AnalyticsSnapshot latestSnapshot() {
        return loadSnapshot(null);
    }

    /** Returns the saved report selected in Run History. */
    public AnalyticsSnapshot snapshot(long runId) {
        return loadSnapshot(runId);
    }

    private AnalyticsSnapshot loadSnapshot(Long selectedId) {
        String runSql = selectedId == null ? """
                SELECT id, mode, started_at, elapsed_ms, workers, total_records
                FROM runs ORDER BY id DESC LIMIT 1
                """ : """
                SELECT id, mode, started_at, elapsed_ms, workers, total_records
                FROM runs WHERE id = ?
                """;

        try (Connection c = DriverManager.getConnection(URL);
             PreparedStatement runStatement = c.prepareStatement(runSql)) {
            if (selectedId != null) runStatement.setLong(1, selectedId);
            try (ResultSet run = runStatement.executeQuery()) {

            if (!run.next()) {
                return null;
            }

            long runId = run.getLong("id");
            List<AreaAnalytics> areas = new ArrayList<>();

            String areaSql = """
                    SELECT area, area_type, total_kwh, avg_kwh, max_kwh,
                           peak_hour, capacity_kwh, overload_count, status, processed_by
                    FROM area_results
                    WHERE run_id = ?
                    ORDER BY total_kwh DESC
                    """;

            try (PreparedStatement areaStatement = c.prepareStatement(areaSql)) {
                areaStatement.setLong(1, runId);

                try (ResultSet rs = areaStatement.executeQuery()) {
                    while (rs.next()) {
                        areas.add(new AreaAnalytics(
                                rs.getString("area"),
                                rs.getString("area_type"),
                                rs.getDouble("total_kwh"),
                                rs.getDouble("avg_kwh"),
                                rs.getDouble("max_kwh"),
                                rs.getInt("peak_hour"),
                                rs.getDouble("capacity_kwh"),
                                rs.getInt("overload_count"),
                                rs.getString("status"),
                                rs.getString("processed_by")
                        ));
                    }
                }
            }

            return new AnalyticsSnapshot(
                    runId,
                    run.getString("mode"),
                    run.getString("started_at"),
                    run.getLong("elapsed_ms"),
                    run.getInt("workers"),
                    run.getLong("total_records"),
                    areas
            );

            }

        } catch (SQLException e) {
            throw new IllegalStateException("Could not load analytics: " + e.getMessage(), e);
        }
    }

    /** Latest run history, newest first, formatted for display. */
    public List<String> history(int limit) {
        List<String> lines = new ArrayList<>();
        String sql = """
                SELECT mode, started_at, elapsed_ms, workers, total_records
                FROM runs ORDER BY id DESC LIMIT ?
                """;

        try (Connection c = DriverManager.getConnection(URL);
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, limit));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lines.add(String.format(
                            "%s | %-10s | %,d ms | %d worker(s) | %,d records",
                            rs.getString("started_at"),
                            rs.getString("mode"),
                            rs.getLong("elapsed_ms"),
                            rs.getInt("workers"),
                            rs.getLong("total_records")
                    ));
                }
            }
        } catch (SQLException e) {
            lines.add("History unavailable: " + e.getMessage());
        }
        return lines;
    }

    public record AnalyticsSnapshot(
            long runId,
            String mode,
            String startedAt,
            long elapsedMs,
            int workers,
            long totalRecords,
            List<AreaAnalytics> areas
    ) {}

    public record AreaAnalytics(
            String areaName,
            String areaType,
            double totalKwh,
            double avgKwh,
            double maxKwh,
            int peakHour,
            double capacityKwh,
            int overloadCount,
            String status,
            String processedBy
    ) {}
}
