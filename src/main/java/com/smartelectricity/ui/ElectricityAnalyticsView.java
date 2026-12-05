package com.smartelectricity.ui;

import com.smartelectricity.db.ResultRepository;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.text.DecimalFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Analytics view backed by the most recently persisted PDC run. */
public class ElectricityAnalyticsView {

    private static final String BG = "#0B1120";
    private static final String CARD = "-fx-background-color: #111C2D; -fx-background-radius: 12; -fx-border-color: #26364D; -fx-border-radius: 12;";
    private static final String MUTED = "#8494AA";
    private static final String WHITE = "#E2E8F0";
    private static final DecimalFormat NUM = new DecimalFormat("#,##0.##");

    public Node createView(WorkspaceSession session, Runnable showLatest) {
        ResultRepository.AnalyticsSnapshot snapshot;
        try {
            snapshot = session.selectedSnapshot();
        } catch (RuntimeException ex) {
            return errorView("Analytics could not load", ex.getMessage());
        }

        if (snapshot == null || snapshot.areas().isEmpty()) {
            return emptyView();
        }

        List<ResultRepository.AreaAnalytics> areas = snapshot.areas();
        double total = areas.stream().mapToDouble(ResultRepository.AreaAnalytics::totalKwh).sum();
        double avg = areas.stream().mapToDouble(ResultRepository.AreaAnalytics::avgKwh).average().orElse(0);
        double max = areas.stream().mapToDouble(ResultRepository.AreaAnalytics::maxKwh).max().orElse(0);
        int overloads = areas.stream().mapToInt(ResultRepository.AreaAnalytics::overloadCount).sum();
        long overloadedAreas = areas.stream().filter(a -> a.overloadCount() > 0).count();
        String peakArea = areas.stream().max(Comparator.comparingDouble(ResultRepository.AreaAnalytics::maxKwh))
                .map(ResultRepository.AreaAnalytics::areaName).orElse("—");
        int peakHour = areas.stream().max(Comparator.comparingDouble(ResultRepository.AreaAnalytics::maxKwh))
                .map(ResultRepository.AreaAnalytics::peakHour).orElse(0);

        VBox page = new VBox(18);
        page.setPadding(new Insets(28));
        page.setStyle("-fx-background-color: " + BG + ";");

        Label breadcrumb = label("WORKSPACE  /  ELECTRICITY ANALYTICS", 10, MUTED, true);
        Label title = label("Electricity Analytics", 27, WHITE, true);
        Label subtitle = label("Area-level consumption, peak demand and capacity violations from the latest completed PDC run.", 12, MUTED, false);
        Label runInfo = label((session.selectedRunId() == 0 ? "LATEST RUN  #" : "HISTORY RUN  #")
                + snapshot.runId() + "   •   " + safe(snapshot.mode()) + "   •   "
                + safe(snapshot.startedAt()) + "   •   " + snapshot.elapsedMs() + " ms   •   "
                + snapshot.workers() + " worker(s)", 10, "#93C5FD", true);
        Button latest = new Button("SHOW LATEST RUN");
        latest.setDisable(session.selectedRunId() == 0);
        latest.setOnAction(e -> {
            session.selectRun(0);
            showLatest.run();
        });

        HBox metrics = new HBox(12,
                metric("TOTAL CONSUMPTION", NUM.format(total) + " kWh"),
                metric("AVERAGE READING", NUM.format(avg) + " kWh"),
                metric("HIGHEST SINGLE READING", NUM.format(max) + " kWh"),
                metric("CAPACITY VIOLATIONS", NUM.format(overloads))
        );
        metrics.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        BarChart<String, Number> consumptionChart = buildConsumptionChart(areas);
        PieChart overloadChart = buildOverloadChart(areas);
        VBox peakCard = card("PEAK DEMAND", "Area with the highest recorded reading",
                label(peakArea, 22, WHITE, true),
                label(String.format("Peak hour: %02d:00–%02d:00", peakHour, (peakHour + 1) % 24), 12, MUTED, false));
        VBox riskCard = card("OVERLOAD SUMMARY", "Areas with at least one capacity violation",
                label(overloadedAreas + " of " + areas.size() + " areas affected", 20,
                        overloadedAreas > 0 ? "#FCA5A5" : "#86EFAC", true),
                label("Total recorded violations: " + overloads, 12, MUTED, false));

        HBox charts = new HBox(14,
                card("AREA CONSUMPTION VS CAPACITY", "Average and peak readings versus capacity per reading (kWh)", consumptionChart),
                card("OVERLOAD DISTRIBUTION", "Recorded violations by area", overloadChart)
        );
        HBox.setHgrow(charts.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(charts.getChildren().get(1), Priority.ALWAYS);
        HBox.setHgrow(consumptionChart, Priority.ALWAYS);
        HBox.setHgrow(overloadChart, Priority.ALWAYS);

        HBox insights = new HBox(14, peakCard, riskCard);
        HBox.setHgrow(peakCard, Priority.ALWAYS);
        HBox.setHgrow(riskCard, Priority.ALWAYS);

        TableView<ResultRepository.AreaAnalytics> table = buildAreaTable(areas);
        VBox tableCard = card("AREA-LEVEL RESULTS", "Sorted by total consumption, highest first", table);

        Label footer = label("Records processed: " + NUM.format(snapshot.totalRecords()) +
                "    |    Execution mode: " + safe(snapshot.mode()) +
                "    |    Execution time: " + snapshot.elapsedMs() + " ms", 10, MUTED, false);

        page.getChildren().addAll(breadcrumb, title, subtitle, runInfo, latest,
                metrics, charts, insights, tableCard, footer);
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        return scroll;
    }

    private BarChart<String, Number> buildConsumptionChart(List<ResultRepository.AreaAnalytics> areas) {
        CategoryAxis x = new CategoryAxis();
        x.setLabel("Electricity area");
        NumberAxis y = new NumberAxis();
        y.setLabel("kWh");
        BarChart<String, Number> chart = new BarChart<>(x, y);
        chart.setAnimated(false);
        chart.setLegendVisible(true);
        chart.setCategoryGap(18);
        chart.setPrefHeight(300);
        chart.setMinHeight(260);

        XYChart.Series<String, Number> consumption = new XYChart.Series<>();
        consumption.setName("Average reading");
        XYChart.Series<String, Number> peak = new XYChart.Series<>();
        peak.setName("Peak reading");
        XYChart.Series<String, Number> capacity = new XYChart.Series<>();
        capacity.setName("Capacity limit");

        for (ResultRepository.AreaAnalytics area : areas) {
            consumption.getData().add(new XYChart.Data<>(area.areaName(), area.avgKwh()));
            peak.getData().add(new XYChart.Data<>(area.areaName(), area.maxKwh()));
            capacity.getData().add(new XYChart.Data<>(area.areaName(), area.capacityKwh()));
        }
        chart.getData().addAll(consumption, peak, capacity);
        styleChart(chart);
        return chart;
    }

    private PieChart buildOverloadChart(List<ResultRepository.AreaAnalytics> areas) {
        List<PieChart.Data> data = areas.stream()
                .filter(a -> a.overloadCount() > 0)
                .map(a -> new PieChart.Data(a.areaName() + " (" + a.overloadCount() + ")", a.overloadCount()))
                .toList();

        PieChart chart;
        if (data.isEmpty()) {
            chart = new PieChart(FXCollections.observableArrayList(
                    new PieChart.Data("No overloads recorded", 1)));
        } else {
            chart = new PieChart(FXCollections.observableArrayList(data));
        }
        chart.setTitle("");
        chart.setLegendVisible(true);
        chart.setLabelsVisible(true);
        chart.setPrefHeight(300);
        chart.setMinHeight(260);
        chart.setStyle("-fx-background-color: transparent; -fx-text-fill: " + WHITE + ";");
        return chart;
    }

    private TableView<ResultRepository.AreaAnalytics> buildAreaTable(List<ResultRepository.AreaAnalytics> areas) {
        TableView<ResultRepository.AreaAnalytics> table = new TableView<>();
        table.setItems(FXCollections.observableArrayList(areas));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(330);
        table.setMinHeight(260);
        table.getColumns().addAll(
                column("AREA", ResultRepository.AreaAnalytics::areaName),
                column("TYPE", ResultRepository.AreaAnalytics::areaType),
                numberColumn("TOTAL kWh", ResultRepository.AreaAnalytics::totalKwh),
                numberColumn("AVG kWh", ResultRepository.AreaAnalytics::avgKwh),
                numberColumn("MAX kWh", ResultRepository.AreaAnalytics::maxKwh),
                column("PEAK HOUR", a -> String.format("%02d:00", a.peakHour())),
                numberColumn("OVERLOADS", ResultRepository.AreaAnalytics::overloadCount),
                column("STATUS", ResultRepository.AreaAnalytics::status),
                column("WORKER", ResultRepository.AreaAnalytics::processedBy)
        );
        table.setStyle("-fx-control-inner-background: #0F1929; -fx-background-color: #0F1929; -fx-table-cell-border-color: #26364D; -fx-text-background-color: #CBD5E1;");
        return table;
    }

    private TableColumn<ResultRepository.AreaAnalytics, String> column(
            String title, java.util.function.Function<ResultRepository.AreaAnalytics, String> getter) {
        TableColumn<ResultRepository.AreaAnalytics, String> c = new TableColumn<>(title);
        c.setCellValueFactory(v -> new javafx.beans.property.SimpleStringProperty(safe(getter.apply(v.getValue()))));
        return c;
    }

    private TableColumn<ResultRepository.AreaAnalytics, String> numberColumn(
            String title, java.util.function.ToDoubleFunction<ResultRepository.AreaAnalytics> getter) {
        TableColumn<ResultRepository.AreaAnalytics, String> c = new TableColumn<>(title);
        c.setCellValueFactory(v -> new javafx.beans.property.SimpleStringProperty(NUM.format(getter.applyAsDouble(v.getValue()))));
        return c;
    }

    private VBox emptyView() {
        VBox page = new VBox(14);
        page.setPadding(new Insets(32));
        page.setStyle("-fx-background-color: " + BG + ";");
        page.getChildren().addAll(
                label("WORKSPACE  /  ELECTRICITY ANALYTICS", 10, MUTED, true),
                label("Electricity Analytics", 27, WHITE, true),
                card("NO ANALYTICS DATA YET",
                        "Analytics are generated from real completed PDC executions.",
                        label("Run a workload first", 18, WHITE, true),
                        label("Open Task Management, start a run, and return here. The completed results will be saved to SQLite and displayed in this workspace.", 12, MUTED, false))
        );
        return page;
    }

    private VBox errorView(String title, String message) {
        VBox page = new VBox(14);
        page.setPadding(new Insets(32));
        page.setStyle("-fx-background-color: " + BG + ";");
        page.getChildren().addAll(label(title, 24, WHITE, true),
                label(safe(message), 12, "#FCA5A5", false));
        return page;
    }

    private VBox metric(String heading, String value) {
        VBox box = new VBox(9, label(heading, 9, MUTED, true), label(value, 21, WHITE, true));
        box.setPadding(new Insets(16));
        box.setMinHeight(86);
        box.setStyle(CARD);
        return box;
    }

    private VBox card(String title, String subtitle, Node... content) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(16));
        box.setStyle(CARD);
        box.getChildren().addAll(label(title, 10, WHITE, true), label(subtitle, 10, MUTED, false));
        box.getChildren().addAll(content);
        for (Node node : content) {
            if (node instanceof Region region) VBox.setVgrow(region, Priority.ALWAYS);
        }
        return box;
    }

    private Label label(String text, int size, String color, boolean bold) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setStyle("-fx-text-fill: " + color + "; -fx-font-size: " + size + "px;" +
                (bold ? " -fx-font-weight: bold;" : ""));
        return label;
    }

    private void styleChart(BarChart<String, Number> chart) {
        chart.setStyle("-fx-background-color: transparent; -fx-text-fill: " + WHITE + ";");
        chart.setVerticalGridLinesVisible(false);
        chart.setHorizontalGridLinesVisible(true);
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
