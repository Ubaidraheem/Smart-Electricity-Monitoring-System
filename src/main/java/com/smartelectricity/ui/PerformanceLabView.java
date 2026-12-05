
package com.smartelectricity.ui;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.sql.*;
import java.util.*;

public class PerformanceLabView {
    private final WorkspaceSession session;

    public PerformanceLabView(WorkspaceSession session) {
        this.session = session;
    }

    private static final String DB = "jdbc:sqlite:smart_electricity.db";
    private static final String BG = "#0B1120";
    private static final String CARD =
            "-fx-background-color:#111C2D;" +
                    "-fx-background-radius:12;" +
                    "-fx-border-color:#26364D;" +
                    "-fx-border-radius:12;";

    public Node createView() {

        VBox page = new VBox(18);
        page.setPadding(new Insets(28));
        page.setStyle("-fx-background-color:" + BG + ";");

        Label title = label(
                "Performance Lab", 27, "#F1F5F9", true
        );

        Label description = label(
                "Compare sequential and distributed PDC execution using actual saved benchmark runs.",
                12, "#8494AA", false
        );

        // KPI VALUES
        Label sequential = new Label("0");
        Label parallel = new Label("0");
        Label averageSpeedup = new Label("—");
        Label sameDataSpeedup = new Label(session.speedup() == 0 ? "—"
                : String.format("%.2fx", session.speedup()));

        // KPI CARDS
        HBox metrics = new HBox(
                12,
                metric("SEQUENTIAL RUNS", sequential),
                metric("PARALLEL RUNS", parallel),
                metric("AVERAGE SPEEDUP", averageSpeedup),
                metric("CURRENT DATASET SPEEDUP", sameDataSpeedup)
        );

        metrics.getChildren().forEach(n ->
                HBox.setHgrow(n, Priority.ALWAYS)
        );

        // PERFORMANCE CHART
        CategoryAxis x = new CategoryAxis();
        x.setLabel("Execution mode");

        NumberAxis y = new NumberAxis();
        y.setLabel("Execution time (ms)");

        BarChart<String, Number> chart =
                new BarChart<>(x, y);

        chart.setTitle("Average execution time");
        chart.setAnimated(false);
        chart.setPrefHeight(320);
        chart.setStyle("-fx-background-color:transparent;");

        // BENCHMARK TABLE
        TableView<Benchmark> table = new TableView<>();

        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY
        );

        table.setPrefHeight(300);

        table.getColumns().addAll(
                column("DATE", Benchmark::date),
                column("MODE", Benchmark::mode),
                column("TIME (ms)",
                        b -> String.valueOf(b.time())),
                column("WORKERS",
                        b -> String.valueOf(b.workers())),
                column("RECORDS",
                        b -> String.format("%,d", b.records()))
        );

        // STATUS
        Label status = label(
                "Loading saved benchmark results...",
                11, "#8494AA", false
        );

        // REFRESH BUTTON
        Button refresh = new Button("REFRESH BENCHMARKS");

        refresh.setOnAction(e ->
                load(
                        sequential,
                        parallel,
                        averageSpeedup,
                        chart,
                        table,
                        status
                )
        );

        refresh.setStyle(
                "-fx-background-color:#2563EB;" +
                        "-fx-text-fill:white;" +
                        "-fx-font-weight:bold;" +
                        "-fx-padding:11 18;"
        );

        // CONTENT CARDS
        VBox chartCard = card(
                "EXECUTION COMPARISON", chart
        );

        VBox tableCard = card(
                "BENCHMARK HISTORY", table
        );

        // PAGE LAYOUT
        page.getChildren().addAll(
                title,
                description,
                metrics,
                refresh,
                status,
                chartCard,
                tableCard
        );

        // INITIAL DATABASE LOAD
        load(
                sequential,
                parallel,
                averageSpeedup,
                chart,
                table,
                status
        );

        ScrollPane scroll = new ScrollPane(page);

        scroll.setFitToWidth(true);

        scroll.setStyle(
                "-fx-background:#0B1120;" +
                        "-fx-background-color:#0B1120;"
        );

        return scroll;
    }

    // LOAD BENCHMARK DATA
    private void load(
            Label seq,
            Label par,
            Label speed,
            BarChart<String, Number> chart,
            TableView<Benchmark> table,
            Label status
    ) {

        try (
                Connection c = DriverManager.getConnection(DB);
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery(
                        "SELECT mode, started_at, elapsed_ms, workers, total_records " +
                                "FROM runs ORDER BY id DESC"
                )
        ) {

            List<Benchmark> rows = new ArrayList<>();

            long seqTotal = 0;
            long parTotal = 0;

            int seqCount = 0;
            int parCount = 0;

            while (rs.next()) {

                String mode = rs.getString("mode");
                long time = rs.getLong("elapsed_ms");

                rows.add(new Benchmark(
                        rs.getString("started_at"),
                        mode,
                        time,
                        rs.getInt("workers"),
                        rs.getLong("total_records")
                ));

                if ("SEQUENTIAL".equalsIgnoreCase(mode)) {

                    seqTotal += time;
                    seqCount++;

                } else if ("PARALLEL".equalsIgnoreCase(mode)) {

                    parTotal += time;
                    parCount++;
                }
            }

            // UPDATE TABLE
            table.setItems(
                    FXCollections.observableArrayList(rows)
            );

            // UPDATE KPI VALUES
            seq.setText(String.valueOf(seqCount));
            par.setText(String.valueOf(parCount));

            double seqAvg = seqCount == 0
                    ? 0
                    : (double) seqTotal / seqCount;

            double parAvg = parCount == 0
                    ? 0
                    : (double) parTotal / parCount;

            // CALCULATE SPEEDUP
            speed.setText(
                    seqCount > 0 && parCount > 0
                            ? String.format(
                            "%.2fx",
                            seqAvg / Math.max(1, parAvg)
                    )
                            : "Need both modes"
            );

            // UPDATE CHART
            XYChart.Series<String, Number> series =
                    new XYChart.Series<>();

            series.setName("Average time");

            if (seqCount > 0) {

                series.getData().add(
                        new XYChart.Data<>(
                                "Sequential", seqAvg
                        )
                );
            }

            if (parCount > 0) {

                series.getData().add(
                        new XYChart.Data<>(
                                "Parallel", parAvg
                        )
                );
            }

            chart.getData().setAll(series);

            // UPDATE STATUS
            status.setText(
                    rows.isEmpty()
                            ? "No benchmark data yet. Run workloads through Task Management."
                            : rows.size() + " saved execution(s) loaded."
            );

        } catch (SQLException ex) {

            status.setText(
                    "Could not load benchmarks: " +
                            ex.getMessage()
            );

            seq.setText("—");
            par.setText("—");
            speed.setText("—");

            chart.getData().clear();
            table.getItems().clear();
        }
    }

    // TABLE COLUMN BUILDER
    private TableColumn<Benchmark, String> column(
            String name,
            java.util.function.Function<Benchmark, String> getter
    ) {

        TableColumn<Benchmark, String> col =
                new TableColumn<>(name);

        col.setCellValueFactory(v ->
                new javafx.beans.property.SimpleStringProperty(
                        getter.apply(v.getValue())
                )
        );

        return col;
    }

    // KPI CARD BUILDER
    private VBox metric(String heading, Label value) {

        VBox box = new VBox(
                9,
                label(heading, 9, "#8494AA", true),
                value
        );

        box.setPadding(new Insets(17));
        box.setStyle(CARD);
        box.setMinHeight(85);

        value.setStyle(
                "-fx-text-fill:#F1F5F9;" +
                        "-fx-font-size:22px;" +
                        "-fx-font-weight:bold;"
        );

        return box;
    }

    // CONTENT CARD BUILDER
    private VBox card(String heading, Node content) {

        VBox box = new VBox(
                12,
                label(heading, 10, "#E2E8F0", true),
                content
        );

        box.setPadding(new Insets(17));
        box.setStyle(CARD);

        VBox.setVgrow(content, Priority.ALWAYS);

        return box;
    }

    // LABEL BUILDER
    private Label label(
            String text,
            int size,
            String color,
            boolean bold
    ) {

        Label l = new Label(text);

        l.setWrapText(true);

        l.setStyle(
                "-fx-text-fill:" + color +
                        ";-fx-font-size:" + size +
                        "px;" +
                        (bold ? "-fx-font-weight:bold;" : "")
        );

        return l;
    }

    // BENCHMARK MODEL
    private record Benchmark(
            String date,
            String mode,
            long time,
            int workers,
            long records
    ) {}

}
