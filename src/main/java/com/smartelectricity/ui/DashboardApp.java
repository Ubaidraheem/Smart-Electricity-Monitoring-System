package com.smartelectricity.ui;

import com.smartelectricity.core.DataGenerator;
import com.smartelectricity.core.SequentialProcessor;
import com.smartelectricity.db.ResultRepository;
import com.smartelectricity.model.*;
import com.smartelectricity.net.MasterNode;
import com.smartelectricity.net.WorkerEndpoint;
import com.smartelectricity.net.WorkerNode;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.util.*;
import java.util.function.Function;

/**
 * Smart Electricity Load Monitoring & Distribution System - main window.
 *
 *   Tab 1  "Dashboard"                    : the regular monitoring interface (Step 8)
 *   Tab 2  "PDC Internals (Live Threads)" : shows threads / task distribution live
 *
 * Start with:  mvn javafx:run
 */
public class DashboardApp extends Application {

    // ---- controls ----
    private final TextField workersField = new TextField("localhost:5001,localhost:5002,localhost:5003");
    private final Spinner<Integer> recordsSpin = spinner(1_000, 500_000, 50_000, 5_000);
    private final Spinner<Integer> workSpin = spinner(1, 100_000, 1_000, 100);
    private final Spinner<Integer> threadsSpin =
            spinner(1, 16, Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors())), 1);
    private final CheckBox slowMo = new CheckBox("Slow-motion (so threads are visible)");
    private final Spinner<Integer> delaySpin = spinner(0, 3_000, 500, 100);
    private final Button startWorkersBtn = new Button("Start local workers");
    private final Button parallelBtn = new Button("Run Parallel");
    private final Button sequentialBtn = new Button("Run Sequential");
    private final Button compareBtn = new Button("Compare (benchmark)");
    private final Label status = new Label("Ready. Start the workers, then run.");

    // ---- dashboard widgets ----
    private final Label totalLbl = new Label("-"), peakLbl = new Label("-"), overLbl = new Label("-"),
            seqLbl = new Label("-"), parLbl = new Label("-"), speedLbl = new Label("-");
    private final TableView<AreaResult> table = new TableView<>();
    private final CategoryAxis xAxis = new CategoryAxis();
    private final BarChart<String, Number> usageChart = new BarChart<>(xAxis, new NumberAxis());
    private final BarChart<String, Number> perfChart = new BarChart<>(new CategoryAxis(), new NumberAxis());
    private final ListView<String> alerts = new ListView<>();
    private final ListView<String> history = new ListView<>();

    // ---- state ----
    private final LiveView live = new LiveView();
    private final ResultRepository repo = new ResultRepository();
    private final Set<Integer> startedPorts = new HashSet<>();
    private RunReport lastSeq, lastPar;

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        Tab dash = new Tab("Dashboard", buildDashboard());
        Tab internals = new Tab("PDC Internals (Live Threads)", live.node());
        dash.setClosable(false);
        internals.setClosable(false);
        TabPane tabs = new TabPane(dash, internals);

        stage.setTitle("Smart Electricity Load Monitoring & Distribution System");
        stage.setScene(new Scene(tabs, 1320, 820));
        stage.show();
        history.setItems(FXCollections.observableArrayList(repo.history(10)));
    }

    // =====================================================================  layout

    private Node buildDashboard() {
        recordsSpin.setEditable(true);
        workSpin.setEditable(true);
        threadsSpin.setEditable(true);
        delaySpin.setEditable(true);
        slowMo.setSelected(true);
        workersField.setPrefColumnCount(34);

        startWorkersBtn.setOnAction(e -> startLocalWorkers());
        parallelBtn.setOnAction(e -> run(Mode.PARALLEL));
        sequentialBtn.setOnAction(e -> run(Mode.SEQUENTIAL));
        compareBtn.setOnAction(e -> run(Mode.COMPARE));

        FlowPane controls = new FlowPane(10, 8,
                new Label("Workers:"), workersField,
                new Label("Records/area:"), recordsSpin,
                new Label("Work factor:"), workSpin,
                new Label("Threads/worker:"), threadsSpin,
                slowMo, new Label("delay ms:"), delaySpin);
        HBox buttons = new HBox(10, startWorkersBtn, parallelBtn, sequentialBtn, compareBtn);

        HBox summary = new HBox(12,
                card("Total consumption (kWh)", totalLbl), card("Highest peak", peakLbl),
                card("Areas in overload", overLbl), card("Sequential time", seqLbl),
                card("Parallel time", parLbl), card("Speedup", speedLbl));

        buildTable();
        table.setPrefHeight(230);

        usageChart.setTitle("Area-wise consumption vs. capacity limit (kWh per reading)");
        usageChart.setAnimated(false);
        perfChart.setTitle("Execution time (ms)");
        perfChart.setAnimated(false);
        perfChart.setLegendVisible(false);
        HBox charts = new HBox(10, usageChart, perfChart);
        HBox.setHgrow(usageChart, Priority.ALWAYS);
        perfChart.setPrefWidth(320);
        charts.setPrefHeight(300);

        alerts.setPlaceholder(new Label("No overload warnings yet"));
        history.setPlaceholder(new Label("No runs stored yet"));
        VBox alertBox = new VBox(4, new Label("Overload warnings"), alerts);
        VBox histBox = new VBox(4, new Label("Run history (SQLite)"), history);
        HBox bottom = new HBox(10, alertBox, histBox);
        HBox.setHgrow(alertBox, Priority.ALWAYS);
        HBox.setHgrow(histBox, Priority.ALWAYS);
        alerts.setPrefHeight(130);
        history.setPrefHeight(130);

        VBox content = new VBox(10, controls, buttons, summary, table, charts, bottom, status);
        content.setPadding(new Insets(12));
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        return sp;
    }

    private void buildTable() {
        table.getColumns().add(col("Area", 150, AreaResult::areaName));
        table.getColumns().add(col("Type", 90, AreaResult::areaType));
        table.getColumns().add(col("Total kWh", 100, r -> String.format("%,.0f", r.totalKwh())));
        table.getColumns().add(col("Avg", 70, r -> String.format("%.1f", r.avgKwh())));
        table.getColumns().add(col("Max", 70, r -> String.format("%.1f", r.maxKwh())));
        table.getColumns().add(col("Peak hour", 80, r -> String.format("%02d:00", r.peakHour())));
        table.getColumns().add(col("Limit", 70, r -> String.format("%.0f", r.capacityKwh())));
        table.getColumns().add(col("Overloads", 80, r -> String.format("%,d", r.overloadCount())));
        table.getColumns().add(col("Status", 90, AreaResult::status));
        table.getColumns().add(col("Processed by", 100, AreaResult::processedBy));
        table.getColumns().add(col("Chunks", 60, r -> String.valueOf(r.chunks())));
        table.getColumns().add(col("ms", 60, r -> String.valueOf(r.processingMs())));
        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(AreaResult r, boolean empty) {
                super.updateItem(r, empty);
                if (empty || r == null) setStyle("");
                else if (r.status().equals("OVERLOAD")) setStyle("-fx-background-color: #ffd6d6;");
                else if (r.status().equals("WARNING")) setStyle("-fx-background-color: #fff1c9;");
                else setStyle("");
            }
        });
    }

    // =====================================================================  actions

    private enum Mode { PARALLEL, SEQUENTIAL, COMPARE }

    private void startLocalWorkers() {
        try {
            int threads = val(threadsSpin);
            int started = 0;
            for (WorkerEndpoint w : WorkerEndpoint.parseList(workersField.getText())) {
                if (w.isLocal() && startedPorts.add(w.port())) {
                    Thread t = new Thread(new WorkerNode(w.port(), threads), "worker-" + w.port());
                    t.setDaemon(true);
                    t.start();
                    started++;
                }
            }
            status.setText(started + " local worker(s) started (" + threads + " threads each). "
                    + "Remote workers must be started manually on their machines.");
        } catch (Exception e) {
            status.setText("Invalid worker list: " + e.getMessage());
        }
    }

    private void run(Mode mode) {
        final List<WorkerEndpoint> endpoints;
        try {
            endpoints = WorkerEndpoint.parseList(workersField.getText());
        } catch (Exception e) {
            status.setText("Invalid worker list - use host:port,host:port");
            return;
        }
        final int records = val(recordsSpin), work = val(workSpin);
        final int delay = (slowMo.isSelected() && mode != Mode.COMPARE) ? val(delaySpin) : 0;

        setBusy(true);
        live.reset();
        live.setBusy(true);
        status.setText("Running " + mode + " ...");

        new Thread(() -> {
            try {
                List<AreaTask> tasks = DataGenerator.generate(records, work, delay);
                fire(ThreadEvent.of("Master", EventType.DATA_GENERATED, 0, "", "Master",
                        "Generated simulated data: " + tasks.size() + " areas x " + records + " records"));

                RunReport seqReport = null, parReport = null;   // local copies: no waiting on the UI thread

                if (mode == Mode.SEQUENTIAL || mode == Mode.COMPARE) {
                    seqReport = new SequentialProcessor(this::fire).run(tasks);
                    repo.save(seqReport);
                    final RunReport shown = seqReport;
                    Platform.runLater(() -> showReport(shown));
                }
                if (mode == Mode.COMPARE) {
                    Platform.runLater(live::reset);          // show the parallel run cleanly
                    fire(ThreadEvent.of("Master", EventType.DATA_GENERATED, 0, "", "Master",
                            "Same data, now processed in parallel"));
                }
                if (mode == Mode.PARALLEL || mode == Mode.COMPARE) {
                    parReport = new MasterNode(endpoints, this::fire).run(tasks);
                    repo.save(parReport);
                    final RunReport shown = parReport;
                    Platform.runLater(() -> showReport(shown));
                }
                if (mode == Mode.COMPARE) {
                    fire(ThreadEvent.of("Master", EventType.PERF_COMPARE, 0, "", "Master",
                            String.format("Sequential %d ms vs parallel %d ms -> speedup %.2fx",
                                    seqReport.elapsedMs(), parReport.elapsedMs(),
                                    (double) seqReport.elapsedMs() / Math.max(1, parReport.elapsedMs()))));
                }
                Platform.runLater(() -> status.setText(mode + " finished."));
            } catch (Exception e) {
                Platform.runLater(() -> status.setText("Error: " + e));
            } finally {
                Platform.runLater(() -> {
                    setBusy(false);
                    live.setBusy(false);
                    history.setItems(FXCollections.observableArrayList(repo.history(10)));
                });
            }
        }, "run-thread").start();
    }

    /** Called from any thread (master, dispatchers, workers' streams). */
    private void fire(ThreadEvent e) {
        Platform.runLater(() -> live.accept(e));
    }

    // =====================================================================  showing results

    private void showReport(RunReport r) {
        if (r.mode().equals("SEQUENTIAL")) lastSeq = r; else lastPar = r;

        table.setItems(FXCollections.observableArrayList(r.results()));

        double total = r.results().stream().mapToDouble(AreaResult::totalKwh).sum();
        AreaResult peak = r.results().stream().max(Comparator.comparingDouble(AreaResult::maxKwh)).orElse(null);
        long over = r.results().stream().filter(a -> a.status().equals("OVERLOAD")).count();
        totalLbl.setText(String.format("%,.0f", total));
        peakLbl.setText(peak == null ? "-" : peak.areaName() + String.format(" @ %02d:00", peak.peakHour()));
        overLbl.setText(over + " of " + r.results().size());
        if (lastSeq != null) seqLbl.setText(lastSeq.elapsedMs() + " ms");
        if (lastPar != null) parLbl.setText(lastPar.elapsedMs() + " ms (" + lastPar.workers() + " workers)");
        if (lastSeq != null && lastPar != null) {
            speedLbl.setText(String.format("%.2fx", (double) lastSeq.elapsedMs() / Math.max(1, lastPar.elapsedMs())));
        }

        // usage chart
        XYChart.Series<String, Number> avg = new XYChart.Series<>(), max = new XYChart.Series<>(), cap = new XYChart.Series<>();
        avg.setName("Average");
        max.setName("Maximum");
        cap.setName("Capacity limit");
        for (AreaResult a : r.results()) {
            avg.getData().add(new XYChart.Data<>(a.areaName(), a.avgKwh()));
            max.getData().add(new XYChart.Data<>(a.areaName(), a.maxKwh()));
            cap.getData().add(new XYChart.Data<>(a.areaName(), a.capacityKwh()));
        }
        usageChart.getData().setAll(avg, max, cap);

        // performance chart
        XYChart.Series<String, Number> perf = new XYChart.Series<>();
        if (lastSeq != null) perf.getData().add(new XYChart.Data<>("Sequential", lastSeq.elapsedMs()));
        if (lastPar != null) perf.getData().add(new XYChart.Data<>("Parallel", lastPar.elapsedMs()));
        perfChart.getData().setAll(perf);

        // alerts
        List<String> lines = new ArrayList<>();
        for (AreaResult a : r.results()) {
            if (a.status().equals("OVERLOAD")) {
                lines.add(String.format("[OVERLOAD] %s: %,d readings above the %.0f kWh limit (max %.1f)",
                        a.areaName(), a.overloadCount(), a.capacityKwh(), a.maxKwh()));
            } else if (a.status().equals("WARNING")) {
                lines.add(String.format("[WARNING]  %s: peak %.1f is within 10%% of the %.0f kWh limit",
                        a.areaName(), a.maxKwh(), a.capacityKwh()));
            }
        }
        alerts.setItems(FXCollections.observableArrayList(lines));

        live.accept(ThreadEvent.of("UI", EventType.DASHBOARD_UPDATE, 0, "", "UI",
                "Dashboard refreshed with the " + r.mode() + " report (" + r.results().size() + " areas)"));
    }

    // =====================================================================  small helpers

    private void setBusy(boolean b) {
        startWorkersBtn.setDisable(b);
        parallelBtn.setDisable(b);
        sequentialBtn.setDisable(b);
        compareBtn.setDisable(b);
    }

    private static Spinner<Integer> spinner(int min, int max, int initial, int step) {
        Spinner<Integer> s = new Spinner<>(min, max, initial, step);
        s.setPrefWidth(110);
        return s;
    }

    /** Reads the spinner value even if the user typed it and did not press Enter. */
    private static int val(Spinner<Integer> s) {
        try {
            s.increment(0);       // commits typed text
        } catch (Exception ignored) { }
        return s.getValue();
    }

    private static VBox card(String title, Label value) {
        Label t = new Label(title);
        t.setStyle("-fx-text-fill: #666; -fx-font-size: 11px;");
        value.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");
        VBox box = new VBox(2, t, value);
        box.setPadding(new Insets(8, 12, 8, 12));
        box.setStyle("-fx-background-color: #f2f5f9; -fx-background-radius: 8;");
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private static <T> TableColumn<T, String> col(String title, double width, Function<T, String> f) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(cd -> new SimpleStringProperty(f.apply(cd.getValue())));
        return c;
    }
}
