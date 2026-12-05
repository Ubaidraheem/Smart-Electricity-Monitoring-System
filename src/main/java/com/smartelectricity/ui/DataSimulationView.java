
package com.smartelectricity.ui;

import com.smartelectricity.model.AreaTask;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;

public class DataSimulationView {
    private final WorkspaceSession session;

    public DataSimulationView(WorkspaceSession session) {
        this.session = session;
    }

    private static final String CARD =
            "-fx-background-color:#111C2D;-fx-background-radius:12;" +
                    "-fx-border-color:#26364D;-fx-border-radius:12;";

    private final Label areaCount = new Label("0");
    private final Label recordCount = new Label("0");
    private final Label totalConsumption = new Label("0 kWh");

    private final Spinner<Integer> records =
            new Spinner<>(1, 500000, 1000, 100);

    private final Spinner<Integer> workFactor =
            new Spinner<>(1, 100000, 3);

    private final TableView<SimulationRow> table = new TableView<>();

    private final CategoryAxis xAxis = new CategoryAxis();
    private final NumberAxis yAxis = new NumberAxis();

    private final BarChart<String, Number> chart =
            new BarChart<>(xAxis, yAxis);

    public Node createView() {

        VBox page = new VBox(18);
        page.setPadding(new Insets(28));
        page.setStyle("-fx-background-color:#0B1120;");

        Label title = label("Data & Simulation", 27, "#F1F5F9", true);
        Label description = label(
                "Configure simulated electricity workloads and inspect generated consumption data.",
                12, "#8494AA", false
        );

        records.setEditable(true);
        workFactor.setEditable(true);

        styleSpinner(records);
        styleSpinner(workFactor);

        VBox recordsBox = new VBox(
                7, label("RECORDS PER AREA", 9, "#8494AA", true), records
        );

        VBox factorBox = new VBox(
                7, label("CPU WORK FACTOR", 9, "#8494AA", true), workFactor
        );

        HBox settings = new HBox(15, recordsBox, factorBox);
        HBox.setHgrow(recordsBox, Priority.ALWAYS);
        HBox.setHgrow(factorBox, Priority.ALWAYS);

        Button generate = new Button("GENERATE SIMULATION");
        generate.setStyle(
                "-fx-background-color:#2563EB;-fx-text-fill:white;" +
                        "-fx-font-weight:bold;-fx-padding:12 20;"
        );
        generate.setOnAction(e -> generateData());

        HBox metrics = new HBox(
                12,
                metric("GENERATED AREAS", areaCount),
                metric("TOTAL RECORDS", recordCount),
                metric("TOTAL CONSUMPTION", totalConsumption)
        );
        metrics.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        chart.setTitle("Average consumption by area");
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setPrefHeight(330);

        buildTable();

        VBox chartCard = card("CONSUMPTION VISUALIZATION", chart);
        VBox tableCard = card("GENERATED DATASET", table);

        Label status = label(
                "Generated readings are shared with Task Management and the Live PDC Monitor. Runs are saved after processing.",
                11, "#60A5FA", false
        );

        page.getChildren().addAll(
                title, description, settings, generate,
                metrics, chartCard, tableCard, status
        );

        if (session.dataset().isEmpty()) generateData();
        else {
            records.getValueFactory().setValue(session.recordsPerArea());
            workFactor.getValueFactory().setValue(session.workFactor());
            showData(session.dataset());
        }

        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setStyle(
                "-fx-background:#0B1120;-fx-background-color:#0B1120;"
        );

        return scroll;
    }

    private void generateData() {
        try {
            if (session.isRunning())
                throw new IllegalStateException("Wait for the current processing run to finish.");
            int recordValue = records.getValue();
            int factorValue = workFactor.getValue();

            if (recordValue < 1 || recordValue > 500000)
                throw new IllegalArgumentException("Records must be between 1 and 500000.");

            List<AreaTask> tasks = session.generate(recordValue, factorValue);
            showData(tasks);

        } catch (Exception ex) {
            new Alert(Alert.AlertType.ERROR,
                    "Simulation failed: " + ex.getMessage()).showAndWait();
        }
    }

    private void showData(List<AreaTask> tasks) {

            List<SimulationRow> rows = new ArrayList<>();
            XYChart.Series<String, Number> series =
                    new XYChart.Series<>();

            double total = 0;
            long count = 0;

            for (AreaTask task : tasks) {
                double sum = 0;
                double max = 0;

                for (double value : task.kwh()) {
                    sum += value;
                    max = Math.max(max, value);
                }

                double average = task.recordCount() == 0
                        ? 0 : sum / task.recordCount();

                total += sum;
                count += task.recordCount();

                rows.add(new SimulationRow(
                        task.areaName(),
                        task.areaType(),
                        task.recordCount(),
                        average,
                        max,
                        task.capacityKwh()
                ));

                series.getData().add(
                        new XYChart.Data<>(task.areaName(), average)
                );
            }

            table.setItems(FXCollections.observableArrayList(rows));
            chart.getData().setAll(series);

            areaCount.setText(String.valueOf(tasks.size()));
            recordCount.setText(String.format("%,d", count));
            totalConsumption.setText(String.format("%,.2f kWh", total));

    }

    private void buildTable() {
        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY
        );
        table.setPrefHeight(330);

        table.getColumns().addAll(
                column("AREA", SimulationRow::area),
                column("TYPE", SimulationRow::type),
                column("RECORDS", r -> String.valueOf(r.records())),
                column("AVERAGE kWh", r -> String.format("%.2f", r.average())),
                column("MAX kWh", r -> String.format("%.2f", r.maximum())),
                column("CAPACITY", r -> String.format("%.2f", r.capacity()))
        );

        table.setPlaceholder(label(
                "Generate a simulation to view data.",
                11, "#8494AA", false
        ));
    }

    private TableColumn<SimulationRow, String> column(
            String heading,
            java.util.function.Function<SimulationRow, String> getter
    ) {
        TableColumn<SimulationRow, String> col =
                new TableColumn<>(heading);

        col.setCellValueFactory(v ->
                new javafx.beans.property.SimpleStringProperty(
                        getter.apply(v.getValue())
                )
        );
        return col;
    }

    private VBox metric(String heading, Label value) {
        VBox box = new VBox(
                8, label(heading, 9, "#8494AA", true), value
        );
        box.setPadding(new Insets(16));
        box.setStyle(CARD);

        value.setStyle(
                "-fx-text-fill:#F1F5F9;-fx-font-size:21px;-fx-font-weight:bold;"
        );
        return box;
    }

    private VBox card(String heading, Node content) {
        VBox box = new VBox(
                12, label(heading, 10, "#E2E8F0", true), content
        );
        box.setPadding(new Insets(17));
        box.setStyle(CARD);
        VBox.setVgrow(content, Priority.ALWAYS);
        return box;
    }

    private Label label(String text, int size, String color, boolean bold) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setStyle(
                "-fx-text-fill:" + color + ";-fx-font-size:" + size +
                        "px;" + (bold ? "-fx-font-weight:bold;" : "")
        );
        return l;
    }

    private void styleSpinner(Spinner<Integer> spinner) {
        spinner.setMaxWidth(Double.MAX_VALUE);
        spinner.setPrefHeight(38);
        spinner.getEditor().setStyle(
                "-fx-background-color:#0F1929;-fx-text-fill:#E2E8F0;"
        );
    }

    private record SimulationRow(
            String area,
            String type,
            int records,
            double average,
            double maximum,
            double capacity
    ) {}
}
