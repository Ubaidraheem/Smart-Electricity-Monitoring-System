package com.smartelectricity.ui;

import com.smartelectricity.model.*;
import com.smartelectricity.net.MasterNode;
import com.smartelectricity.net.WorkerEndpoint;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TaskManagementView {
    private final WorkspaceSession session;

    public TaskManagementView(WorkspaceSession session) {
        this.session = session;
        session.onEvent(this::handleEvent);
        session.onReport(this::finishRun);
    }

    private static final String CARD =
            "-fx-background-color: #111C2D; " +
                    "-fx-background-radius: 12; " +
                    "-fx-border-color: #26364D; " +
                    "-fx-border-radius: 12;";

    private static final String MUTED = "#8494AA";
    private static final String WHITE = "#E2E8F0";

    private static final DecimalFormat NUMBER =
            new DecimalFormat("#,##0.##");

    private final ObservableList<TaskRow> taskRows =
            FXCollections.observableArrayList();

    private final ObservableList<String> eventLines =
            FXCollections.observableArrayList();

    private final Map<Integer, TaskRow> rowsById =
            new HashMap<>();

    private final Label statusValue = new Label("READY");
    private final Label taskCountValue = new Label("0");
    private final Label completedValue = new Label("0");
    private final Label recordsValue = new Label("0");
    private final Label durationValue = new Label("—");
    private final Label statusMessage = new Label(
            "Configure the run and distribute tasks to the worker nodes."
    );

    private final Button runButton =
            new Button("GENERATE & DISTRIBUTE");

    private final TextField recordsField =
            new TextField("1000");

    private final TextField workFactorField =
            new TextField("3");

    private final TextField delayField =
            new TextField("20");

    private final TextField endpointsField =
            new TextField(
                    "localhost:5001, localhost:5002, localhost:5003"
            );

    private TableView<TaskRow> taskTable;

    public Node createView() {
        if (!session.dataset().isEmpty()) {
            recordsField.setText(String.valueOf(session.recordsPerArea()));
            workFactorField.setText(String.valueOf(session.workFactor()));
        }
        endpointsField.setText(session.endpoints());

        VBox page = new VBox(20);
        page.setPadding(new Insets(28));
        page.setStyle("-fx-background-color: #0B1120;");

        Label breadcrumb = label(
                "WORKSPACE  /  TASK MANAGEMENT",
                10, MUTED, true
        );

        Label title = label(
                "Task Management",
                27, WHITE, true
        );

        Label description = label(
                "Generate electricity workloads, distribute area tasks " +
                        "to worker nodes, and monitor actual execution results.",
                12, MUTED, false
        );

        VBox heading = new VBox(
                7, breadcrumb, title, description
        );

        HBox metrics = new HBox(
                12,
                metric("TASKS CREATED", taskCountValue),
                metric("TASKS COMPLETED", completedValue),
                metric("TOTAL RECORDS", recordsValue),
                metric("EXECUTION TIME", durationValue)
        );

        for (Node node : metrics.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }

        VBox controls = buildControls();

        taskTable = buildTaskTable();

        ListView<String> eventList =
                new ListView<>(eventLines);

        eventList.setPlaceholder(
                label(
                        "Execution events will appear here.",
                        11, MUTED, false
                )
        );

        eventList.setPrefHeight(250);

        eventList.setStyle(
                "-fx-control-inner-background: #0F1929; " +
                        "-fx-background-color: #0F1929; " +
                        "-fx-text-fill: #CBD5E1; " +
                        "-fx-border-color: #26364D; " +
                        "-fx-border-radius: 8;"
        );

        VBox tasksCard = card(
                "TASK QUEUE & EXECUTION",
                "Live status of each generated area task",
                taskTable
        );

        VBox eventsCard = card(
                "LIVE EXECUTION LOG",
                "Events received from Master and worker nodes",
                eventList
        );

        HBox lower = new HBox(
                14, tasksCard, eventsCard
        );

        HBox.setHgrow(tasksCard, Priority.ALWAYS);
        HBox.setHgrow(eventsCard, Priority.ALWAYS);

        tasksCard.setPrefWidth(760);
        eventsCard.setPrefWidth(480);

        statusMessage.setStyle(
                "-fx-text-fill: #94A3B8; -fx-font-size: 11px;"
        );

        VBox statusCard = new VBox(
                7,
                label("RUN STATUS", 9, MUTED, true),
                statusValue,
                statusMessage
        );

        statusCard.setPadding(new Insets(14, 17, 14, 17));
        statusCard.setStyle(CARD);

        statusValue.setStyle(
                "-fx-text-fill: #4ADE80; " +
                        "-fx-font-size: 15px; " +
                        "-fx-font-weight: bold;"
        );

        page.getChildren().addAll(
                heading,
                metrics,
                controls,
                statusCard,
                lower
        );

        ScrollPane scroll = new ScrollPane(page);

        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(
                ScrollPane.ScrollBarPolicy.NEVER
        );

        scroll.setStyle(
                "-fx-background: #0B1120; " +
                        "-fx-background-color: #0B1120;"
        );

        return scroll;
    }

    // =====================================================
    // RUN CONFIGURATION
    // =====================================================

    private VBox buildControls() {

        VBox box = new VBox(13);
        box.setPadding(new Insets(18));
        box.setStyle(CARD);

        Label heading = label(
                "RUN CONFIGURATION", 10, MUTED, true
        );

        Label endpointLabel = label(
                "WORKER ENDPOINTS", 9, MUTED, true
        );

        endpointsField.setPromptText(
                "host:port, host:port"
        );

        styleInput(endpointsField);

        HBox endpointRow = new HBox(endpointsField);

        HBox.setHgrow(
                endpointsField,
                Priority.ALWAYS
        );

        Label recordsLabel = label(
                "RECORDS PER AREA", 9, MUTED, true
        );

        Label factorLabel = label(
                "CPU WORK FACTOR", 9, MUTED, true
        );

        Label delayLabel = label(
                "DEMO DELAY (ms)", 9, MUTED, true
        );

        styleInput(recordsField);
        styleInput(workFactorField);
        styleInput(delayField);

        VBox recordsBox = new VBox(
                6, recordsLabel, recordsField
        );

        VBox factorBox = new VBox(
                6, factorLabel, workFactorField
        );

        VBox delayBox = new VBox(
                6, delayLabel, delayField
        );

        HBox settings = new HBox(
                12, recordsBox, factorBox, delayBox
        );

        HBox.setHgrow(recordsBox, Priority.ALWAYS);
        HBox.setHgrow(factorBox, Priority.ALWAYS);
        HBox.setHgrow(delayBox, Priority.ALWAYS);

        runButton.setStyle(
                "-fx-background-color: #2563EB; " +
                        "-fx-text-fill: white; " +
                        "-fx-font-size: 10px; " +
                        "-fx-font-weight: bold; " +
                        "-fx-background-radius: 7; " +
                        "-fx-padding: 12 18 12 18; " +
                        "-fx-cursor: hand;"
        );

        runButton.setOnAction(e -> startRun());

        Label hint = label(
                "Eight area tasks are generated for each run. " +
                        "Workers must be running on the configured ports; " +
                        "unavailable workers trigger the Master Node's local fallback.",
                10, MUTED, false
        );

        hint.setWrapText(true);

        box.getChildren().addAll(
                heading,
                endpointLabel,
                endpointRow,
                settings,
                runButton,
                hint
        );

        return box;
    }

    // =====================================================
    // TASK TABLE
    // =====================================================

    private TableView<TaskRow> buildTaskTable() {

        TableView<TaskRow> table =
                new TableView<>(taskRows);

        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY
        );

        table.setPlaceholder(
                label(
                        "No tasks yet. Generate a workload to begin.",
                        11, MUTED, false
                )
        );

        table.setPrefHeight(390);
        table.setMinHeight(300);

        table.getColumns().addAll(
                textColumn("ID", "id", 45),
                textColumn("AREA", "area", 155),
                textColumn("RECORDS", "records", 75),
                textColumn("STATUS", "status", 105),
                textColumn("WORKER", "worker", 105),
                textColumn("RESULT", "result", 125),
                textColumn("OVERLOADS", "overloads", 75)
        );

        table.setStyle(
                "-fx-control-inner-background: #0F1929; " +
                        "-fx-background-color: #0F1929; " +
                        "-fx-table-cell-border-color: #26364D; " +
                        "-fx-text-background-color: #CBD5E1;"
        );

        return table;
    }

    private TableColumn<TaskRow, String> textColumn(
            String title,
            String property,
            double width
    ) {

        TableColumn<TaskRow, String> column =
                new TableColumn<>(title);

        column.setPrefWidth(width);

        column.setCellValueFactory(data ->
                switch (property) {
                    case "id" ->
                            data.getValue().idProperty();

                    case "area" ->
                            data.getValue().areaProperty();

                    case "records" ->
                            data.getValue().recordsProperty();

                    case "status" ->
                            data.getValue().statusProperty();

                    case "worker" ->
                            data.getValue().workerProperty();

                    case "result" ->
                            data.getValue().resultProperty();

                    case "overloads" ->
                            data.getValue().overloadsProperty();

                    default ->
                            new SimpleStringProperty("");
                }
        );

        return column;
    }

    // =====================================================
    // START DISTRIBUTED RUN
    // =====================================================

    private void startRun() {

        if (runButton.isDisabled()) {
            return;
        }

        final int recordsPerArea;
        final int workFactor;
        final int demoDelay;
        final List<WorkerEndpoint> endpoints;

        try {

            recordsPerArea = Integer.parseInt(
                    recordsField.getText().trim()
            );

            workFactor = Integer.parseInt(
                    workFactorField.getText().trim()
            );

            demoDelay = Integer.parseInt(
                    delayField.getText().trim()
            );

            endpoints = WorkerEndpoint.parseList(
                    endpointsField.getText()
            );

            if (recordsPerArea < 1 ||
                    recordsPerArea > 500_000) {

                throw new IllegalArgumentException(
                        "Records per area must be between 1 and 500000."
                );
            }

            if (workFactor < 1 || workFactor > 100_000) {

                throw new IllegalArgumentException(
                        "CPU work factor must be between 1 and 100000."
                );
            }

            if (demoDelay < 0 || demoDelay > 5000) {

                throw new IllegalArgumentException(
                        "Demo delay must be between 0 and 5000 ms."
                );
            }

            if (endpoints.isEmpty()) {

                throw new IllegalArgumentException(
                        "Enter at least one worker endpoint."
                );
            }

        } catch (Exception ex) {

            showError(
                    "Invalid run configuration",
                    ex.getMessage()
            );

            return;
        }

        if (!session.tryStartRun()) {
            showError("Run already in progress", "Wait for the current processing run to finish.");
            return;
        }
        session.setEndpoints(endpointsField.getText());
        List<AreaTask> tasks = session.tasksForRun(recordsPerArea, workFactor, demoDelay);

        taskRows.clear();
        rowsById.clear();
        eventLines.clear();

        for (AreaTask task : tasks) {

            TaskRow row = new TaskRow(
                    task.taskId(),
                    task.areaName(),
                    task.recordCount()
            );

            taskRows.add(row);
            rowsById.put(task.taskId(), row);
        }

        taskCountValue.setText(
                String.valueOf(tasks.size())
        );

        completedValue.setText("0");

        recordsValue.setText(
                NUMBER.format(
                        (long) recordsPerArea * tasks.size()
                )
        );

        durationValue.setText("Running…");

        statusValue.setText("RUNNING");

        statusValue.setStyle(
                "-fx-text-fill: #60A5FA; " +
                        "-fx-font-size: 15px; " +
                        "-fx-font-weight: bold;"
        );

        statusMessage.setText(
                "Generated " + tasks.size() +
                        " area tasks. Dispatching to " +
                        endpoints.size() +
                        " configured worker endpoint(s)…"
        );

        runButton.setDisable(true);
        runButton.setText("PROCESSING…");

        addEvent(
                "DATA_GENERATED | Generated " +
                        tasks.size() + " area tasks with " +
                        recordsPerArea + " records each."
        );
        session.publish(ThreadEvent.of("Master", EventType.DATA_GENERATED, 0, "", "Master",
                "Prepared " + tasks.size() + " area tasks from the shared simulation dataset"));

        Task<RunReport> backgroundRun = new Task<>() {

            @Override
            protected RunReport call() throws Exception {

                MasterNode master = new MasterNode(
                        endpoints,
                        session::publish
                );

                RunReport report = master.run(tasks);
                session.complete(report);
                return report;
            }
        };

        backgroundRun.setOnSucceeded(e -> session.endRun());

        backgroundRun.setOnFailed(e -> {

            Throwable error =
                    backgroundRun.getException();

            statusValue.setText("FAILED");

            statusValue.setStyle(
                    "-fx-text-fill: #F87171; " +
                            "-fx-font-size: 15px; " +
                            "-fx-font-weight: bold;"
            );

            statusMessage.setText(
                    error == null
                            ? "The task run failed."
                            : error.getMessage()
            );

            addEvent(
                    "RUN_FAILED | " +
                            (error == null ? "Unknown error" : error)
            );

            resetRunButton();
            session.endRun();
        });

        Thread thread = new Thread(
                backgroundRun,
                "TaskManagement-MasterRun"
        );

        thread.setDaemon(true);
        thread.start();
    }

    // =====================================================
    // LIVE EVENT HANDLING
    // =====================================================

    private void handleEvent(ThreadEvent event) {

        if (event.type() == EventType.DATA_GENERATED && !"RUNNING".equals(statusValue.getText())) {
            taskRows.clear();
            rowsById.clear();
            for (AreaTask task : session.dataset()) {
                TaskRow newRow = new TaskRow(task.taskId(), task.areaName(), task.recordCount());
                taskRows.add(newRow);
                rowsById.put(task.taskId(), newRow);
            }
            taskCountValue.setText(String.valueOf(taskRows.size()));
            completedValue.setText("0");
            recordsValue.setText(NUMBER.format(session.recordsPerArea() * (long) taskRows.size()));
            durationValue.setText("Running…");
            statusValue.setText("RUNNING");
            statusMessage.setText("Processing the shared simulation dataset...");
            eventLines.clear();
        }

        TaskRow row =
                rowsById.get(event.taskId());

        if (row != null) {

            switch (event.type()) {

                case TASK_CREATED, TASK_QUEUED ->
                        row.setStatus("QUEUED");

                case TASK_ASSIGNED -> {

                    row.setStatus("ASSIGNED");
                    row.setWorker(event.worker());
                }

                case WORKER_RECEIVED, THREAD_START -> {

                    row.setStatus("PROCESSING");

                    if (event.worker() != null &&
                            !event.worker().isBlank()) {

                        row.setWorker(event.worker());
                    }
                }

                case RESULT_RECEIVED -> {

                    row.setStatus("COMPLETED");
                    row.setWorker(event.worker());
                }

                case WORKER_FAILED ->
                        row.setStatus("RETRYING");

                case FALLBACK -> {

                    row.setStatus("MASTER FALLBACK");
                    row.setWorker("Master/Local");
                }

                default -> {
                }
            }
        }

        addEvent(event.toString());
    }

    // =====================================================
    // FINAL REPORT
    // =====================================================

    private void finishRun(RunReport report) {

        for (AreaResult result : report.results()) {

            TaskRow row =
                    rowsById.get(result.taskId());

            if (row != null) {

                row.setStatus("COMPLETED");

                row.setWorker(
                        result.processedBy()
                );

                row.setResult(
                        NUMBER.format(result.totalKwh()) +
                                " kWh"
                );

                row.setOverloads(
                        String.valueOf(result.overloadCount())
                );
            }
        }

        completedValue.setText(
                String.valueOf(report.results().size())
        );

        durationValue.setText(
                report.elapsedMs() + " ms"
        );

        statusValue.setText("COMPLETED");

        statusValue.setStyle(
                "-fx-text-fill: #4ADE80; " +
                        "-fx-font-size: 15px; " +
                        "-fx-font-weight: bold;"
        );

        statusMessage.setText(
                "Master collected " +
                        report.results().size() +
                        " results covering " +
                        NUMBER.format(report.totalRecords()) +
                        " records using " +
                        report.workers() +
                        " configured worker(s)."
        );

        addEvent(
                "REPORT_READY | " +
                        report.mode() +
                        " run completed in " +
                        report.elapsedMs() +
                        " ms; " +
                        report.results().size() +
                        " area results collected."
        );

        resetRunButton();
    }

    private void resetRunButton() {

        runButton.setDisable(false);

        runButton.setText(
                "GENERATE & DISTRIBUTE"
        );
    }

    // =====================================================
    // UI HELPERS
    // =====================================================

    private void addEvent(String message) {

        eventLines.add(0, message);

        if (eventLines.size() > 250) {
            eventLines.remove(eventLines.size() - 1);
        }
    }

    private void showError(
            String title,
            String message
    ) {

        Alert alert = new Alert(
                Alert.AlertType.ERROR
        );

        alert.setTitle(title);
        alert.setHeaderText(title);

        alert.setContentText(
                message == null || message.isBlank()
                        ? "Check the configuration and try again."
                        : message
        );

        alert.showAndWait();
    }

    private VBox metric(
            String title,
            Label value
    ) {

        VBox box = new VBox(
                9,
                label(title, 9, MUTED, true),
                value
        );

        box.setPadding(new Insets(15));
        box.setMinHeight(82);
        box.setStyle(CARD);

        value.setStyle(
                "-fx-text-fill: #F1F5F9; " +
                        "-fx-font-size: 22px; " +
                        "-fx-font-weight: bold;"
        );

        return box;
    }

    private VBox card(
            String title,
            String subtitle,
            Node content
    ) {

        VBox box = new VBox(10);
        box.setPadding(new Insets(16));
        box.setStyle(CARD);

        Label heading = label(
                title, 10, WHITE, true
        );

        Label sub = label(
                subtitle, 10, MUTED, false
        );

        box.getChildren().addAll(
                heading, sub, content
        );

        VBox.setVgrow(
                content,
                Priority.ALWAYS
        );

        return box;
    }

    private static Label label(
            String text,
            int size,
            String color,
            boolean bold
    ) {

        Label label = new Label(text);

        label.setStyle(
                "-fx-text-fill: " + color +
                        "; -fx-font-size: " + size + "px;" +
                        (bold ? " -fx-font-weight: bold;" : "")
        );

        return label;
    }

    private static void styleInput(
            TextField field
    ) {

        field.setStyle(
                "-fx-background-color: #0F1929; " +
                        "-fx-background-radius: 7; " +
                        "-fx-border-color: #293B53; " +
                        "-fx-border-radius: 7; " +
                        "-fx-text-fill: #E2E8F0; " +
                        "-fx-prompt-text-fill: #718096; " +
                        "-fx-padding: 10 12 10 12; " +
                        "-fx-font-size: 11px;"
        );
    }

    // =====================================================
    // TABLE ROW MODEL
    // =====================================================

    private static final class TaskRow {

        private final SimpleStringProperty id;
        private final SimpleStringProperty area;
        private final SimpleStringProperty records;

        private final SimpleStringProperty status =
                new SimpleStringProperty("QUEUED");

        private final SimpleStringProperty worker =
                new SimpleStringProperty("—");

        private final SimpleStringProperty result =
                new SimpleStringProperty("—");

        private final SimpleStringProperty overloads =
                new SimpleStringProperty("—");

        private TaskRow(
                int id,
                String area,
                int records
        ) {

            this.id = new SimpleStringProperty(
                    String.valueOf(id)
            );

            this.area = new SimpleStringProperty(area);

            this.records = new SimpleStringProperty(
                    NUMBER.format(records)
            );
        }

        private SimpleStringProperty idProperty() {
            return id;
        }

        private SimpleStringProperty areaProperty() {
            return area;
        }

        private SimpleStringProperty recordsProperty() {
            return records;
        }

        private SimpleStringProperty statusProperty() {
            return status;
        }

        private SimpleStringProperty workerProperty() {
            return worker;
        }

        private SimpleStringProperty resultProperty() {
            return result;
        }

        private SimpleStringProperty overloadsProperty() {
            return overloads;
        }

        private void setStatus(String value) {
            status.set(value);
        }

        private void setWorker(String value) {
            worker.set(
                    value == null || value.isBlank()
                            ? "—"
                            : value
            );
        }

        private void setResult(String value) {
            result.set(value);
        }

        private void setOverloads(String value) {
            overloads.set(value);
        }
    }
}
