
package com.smartelectricity.ui;

import com.smartelectricity.db.ResultRepository;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public class OverviewView {

    private static final String CARD =
            "background-color: #111C2D; " +
                    "-fx-background-color: #111C2D; " +
                    "-fx-background-radius: 12; " +
                    "-fx-border-color: #26364D; " +
                    "-fx-border-radius: 12;";

    private static final String MUTED = "#8494AA";
    private static final String WHITE = "#E2E8F0";

    public static Node createView(WorkspaceSession session, Consumer<String> navigate) {
        ResultRepository.AnalyticsSnapshot snapshot = session.repository().latestSnapshot();
        List<ResultRepository.AreaAnalytics> areas = snapshot == null ? List.of() : snapshot.areas();
        double totalKwh = areas.stream().mapToDouble(ResultRepository.AreaAnalytics::totalKwh).sum();
        long overloadAreas = areas.stream().filter(a -> "OVERLOAD".equals(a.status())).count();
        double speedup = session.speedup();

        VBox page = new VBox(22);
        page.setPadding(new Insets(30));
        page.setStyle("-fx-background-color: #0B1120;");

        // PAGE HEADING
        Label breadcrumb = label(
                "WORKSPACE  /  OVERVIEW", 10, MUTED, true
        );

        Label heading = label(
                "System Overview", 27, WHITE, true
        );

        Label subtitle = label(
                "Electricity distribution and parallel processing performance",
                12, MUTED, false
        );

        VBox headingBox = new VBox(7,
                breadcrumb, heading, subtitle
        );

        Button prepare = new Button("1  PREPARE DATA");
        Button workers = new Button("2  WORKER NODES");
        Button process = new Button("3  PROCESS TASKS");
        Button analyze = new Button("4  VIEW ANALYTICS");
        prepare.setOnAction(e -> navigate.accept("Data & Simulation"));
        workers.setOnAction(e -> navigate.accept("Worker Nodes"));
        process.setOnAction(e -> navigate.accept("Task Management"));
        analyze.setOnAction(e -> navigate.accept("Electricity Analytics"));
        HBox workflow = new HBox(10, prepare, workers, process, analyze);

        // KPI CARDS
        HBox metrics = new HBox(14);
        metrics.setAlignment(Pos.CENTER);
        metrics.getChildren().addAll(
                metricCard("TOTAL CONSUMPTION",
                        String.format("%,.0f", totalKwh), "kWh", "Latest completed run", "#60A5FA"),
                metricCard("ACTIVE WORKERS",
                        String.valueOf(session.onlineWorkers()), "Nodes",
                        session.availableThreads() + " worker threads available", "#34D399"),
                metricCard("OVERLOAD AREAS",
                        String.valueOf(overloadAreas), "Areas", "Latest completed run", "#F87171"),
                metricCard("PARALLEL SPEEDUP",
                        speedup == 0 ? "—" : String.format("%.2fx", speedup), "",
                        "Same session comparison", "#A78BFA")
        );

        for (Node card : metrics.getChildren()) {
            HBox.setHgrow(card, Priority.ALWAYS);
        }

        // CONSUMPTION CHART
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Electricity distribution areas");

        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Consumption (kWh per reading)");
        yAxis.setForceZeroInRange(true);

        BarChart<String, Number> chart =
                new BarChart<>(xAxis, yAxis);

        chart.setTitle("Area-wise Electricity Consumption");
        chart.setLegendVisible(true);
        chart.setAnimated(false);
        chart.setCategoryGap(25);
        chart.setBarGap(4);
        chart.setPrefHeight(340);
        chart.setMinHeight(300);

        XYChart.Series<String, Number> average = new XYChart.Series<>();
        XYChart.Series<String, Number> maximum = new XYChart.Series<>();
        XYChart.Series<String, Number> capacity = new XYChart.Series<>();
        average.setName("Average");
        maximum.setName("Maximum");
        capacity.setName("Capacity");
        for (ResultRepository.AreaAnalytics area : areas) {
            average.getData().add(new XYChart.Data<>(area.areaName(), area.avgKwh()));
            maximum.getData().add(new XYChart.Data<>(area.areaName(), area.maxKwh()));
            capacity.getData().add(new XYChart.Data<>(area.areaName(), area.capacityKwh()));
        }
        chart.getData().addAll(average, maximum, capacity);

        VBox chartCard = card(
                "CONSUMPTION ANALYTICS",
                "Comparison of average, peak and capacity values",
                chart
        );

        // AREA MONITORING TABLE
        TableView<AreaRow> table = new TableView<>();

        table.setItems(FXCollections.observableArrayList(areas.stream()
                .map(a -> new AreaRow(a.areaName(), a.areaType(),
                        String.format("%,.0f", a.totalKwh()), String.format("%.1f", a.maxKwh()),
                        String.format("%.0f", a.capacityKwh()), a.status()))
                .toList()));

        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        table.setPlaceholder(new Label("No monitoring data available"));

        table.getColumns().addAll(
                column("AREA", "area", 150),
                column("TYPE", "type", 100),
                column("TOTAL kWh", "total", 115),
                column("MAX", "maximum", 70),
                column("LIMIT", "limit", 70),
                column("STATUS", "status", 100)
        );

        table.setPrefHeight(320);
        table.setMinHeight(260);

        VBox tableCard = card(
                "AREA MONITORING",
                "Current status across all monitored electricity areas",
                table
        );

        // ACTIVITY FEED
        VBox activity = new VBox(13);

        if (snapshot != null) {
            activity.getChildren().add(activityItem("●", "#34D399",
                    snapshot.mode() + " execution completed",
                    snapshot.workers() + " worker(s) processed " + areas.size() + " area tasks"));
            areas.stream().filter(a -> "OVERLOAD".equals(a.status()))
                    .limit(2).forEach(a -> activity.getChildren().add(activityItem("●", "#F87171",
                            "Overload detected", a.areaName() + " exceeded its capacity limit")));
            activity.getChildren().add(activityItem("●", "#A78BFA", "Results saved",
                    "Run #" + snapshot.runId() + " is available in analytics and history"));
        } else {
            activity.getChildren().add(activityItem("●", "#60A5FA", "Ready to begin",
                    "Prepare a dataset, start workers, and process the area tasks"));
        }

        VBox activityCard = card(
                "RECENT SYSTEM ACTIVITY",
                "Latest events from the monitoring platform",
                activity
        );

        HBox bottomSection = new HBox(16, tableCard, activityCard);
        HBox.setHgrow(tableCard, Priority.ALWAYS);
        HBox.setHgrow(activityCard, Priority.ALWAYS);
        tableCard.setPrefWidth(680);
        activityCard.setPrefWidth(400);

        Label disclaimer = label(
                snapshot == null ? "No completed run yet. The monitoring cards update after processing."
                        : "Showing saved results from run #" + snapshot.runId(),
                10, "#64748B", false
        );

        page.getChildren().addAll(
                headingBox,
                workflow,
                metrics,
                chartCard,
                bottomSection,
                disclaimer
        );

        ScrollPane scrollPane = new ScrollPane(page);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setStyle(
                "-fx-background: #0B1120;" +
                        "-fx-background-color: #0B1120;"
        );

        return scrollPane;


    }

    // =====================================================
    // KPI CARDS
    // =====================================================

    private static VBox metricCard(
            String title,
            String value,
            String unit,
            String description,
            String accent
    ) {

        VBox box = new VBox(12);
        box.setPadding(new Insets(20));
        box.setStyle(CARD);
        box.setMinHeight(135);

        Label heading = label(title, 10, MUTED, true);
        Label number = label(value, 27, WHITE, true);

        Label unitLabel = label(unit, 11, accent, true);

        HBox numberRow = new HBox(8, number, unitLabel);
        numberRow.setAlignment(Pos.BASELINE_LEFT);

        Label detail = label(description, 10, MUTED, false);

        Region line = new Region();
        line.setPrefHeight(3);
        line.setMaxWidth(65);
        line.setStyle(
                "-fx-background-color: " + accent +
                        "; -fx-background-radius: 5;"
        );

        box.getChildren().addAll(
                heading, numberRow, detail, line
        );

        return box;
    }

    // =====================================================
    // CHART DATA
    // =====================================================

    private static XYChart.Series<String, Number> series(
            String name, double[] values
    ) {

        String[] areas = {
                "Res-North",
                "Comm-Central",
                "Ind-West",
                "Res-South",
                "Comm-East",
                "Ind-Port",
                "Res-East",
                "Ind-North"
        };

        XYChart.Series<String, Number> series =
                new XYChart.Series<>();

        series.setName(name);

        for (int i = 0; i < areas.length; i++) {
            series.getData().add(
                    new XYChart.Data<>(areas[i], values[i])
            );
        }

        return series;
    }

    // =====================================================
    // REUSABLE CARD
    // =====================================================

    private static VBox card(
            String title,
            String subtitle,
            Node content
    ) {

        VBox box = new VBox(14);
        box.setPadding(new Insets(20));
        box.setStyle(CARD);

        Label heading = label(title, 12, WHITE, true);
        Label description = label(subtitle, 10, MUTED, false);

        box.getChildren().addAll(
                heading, description, content
        );

        return box;
    }

    // =====================================================
    // ACTIVITY FEED
    // =====================================================

    private static HBox activityItem(
            String symbol,
            String color,
            String title,
            String description
    ) {

        Label icon = label(symbol, 13, color, true);

        Label heading = label(title, 11, WHITE, true);
        Label detail = label(description, 10, MUTED, false);

        VBox text = new VBox(5, heading, detail);

        HBox row = new HBox(12, icon, text);
        row.setAlignment(Pos.TOP_LEFT);
        row.setPadding(new Insets(9, 0, 9, 0));

        return row;
    }

    // =====================================================
    // TABLE COLUMNS
    // =====================================================

    private static TableColumn<AreaRow, String> column(
            String title, String property, double width
    ) {

        TableColumn<AreaRow, String> column =
                new TableColumn<>(title);

        column.setCellValueFactory(
                new javafx.scene.control.cell.PropertyValueFactory<>(property)
        );

        column.setPrefWidth(width);

        return column;
    }

    // =====================================================
    // TEXT HELPER
    // =====================================================

    private static Label label(
            String text,
            double size,
            String color,
            boolean bold
    ) {

        Label label = new Label(text);

        label.setStyle(
                "-fx-font-size: " + size + "px;" +
                        "-fx-text-fill: " + color + ";" +
                        "-fx-font-weight: " + (bold ? "bold" : "normal") + ";"
        );

        label.setWrapText(true);

        return label;
    }

    // =====================================================
    // TABLE MODEL
    // =====================================================

    public static class AreaRow {

        private final String area;
        private final String type;
        private final String total;
        private final String maximum;
        private final String limit;
        private final String status;

        public AreaRow(
                String area,
                String type,
                String total,
                String maximum,
                String limit,
                String status
        ) {
            this.area = area;
            this.type = type;
            this.total = total;
            this.maximum = maximum;
            this.limit = limit;
            this.status = status;
        }

        public String getArea() { return area; }
        public String getType() { return type; }
        public String getTotal() { return total; }
        public String getMaximum() { return maximum; }
        public String getLimit() { return limit; }
        public String getStatus() { return status; }
    }
}
