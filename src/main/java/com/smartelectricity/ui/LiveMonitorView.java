
package com.smartelectricity.ui;

import com.smartelectricity.core.SequentialProcessor;
import com.smartelectricity.model.AreaTask;
import com.smartelectricity.model.EventType;
import com.smartelectricity.model.ThreadEvent;
import com.smartelectricity.net.MasterNode;
import com.smartelectricity.net.WorkerEndpoint;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;

public final class LiveMonitorView {
    private final WorkspaceSession session;
    private final WorkersView workersView;

    private final LiveView live = new LiveView();

    private final TextField workersField =
            new TextField("localhost:5001,localhost:5002,localhost:5003");

    private final Spinner<Integer> recordsSpin =
            new Spinner<>(1, 500000, 20000, 100);

    private final Spinner<Integer> threadsSpin =
            new Spinner<>(1, 16,
                    Math.max(2, Math.min(4,
                            Runtime.getRuntime().availableProcessors())), 1);

    private final Spinner<Integer> workSpin =
            new Spinner<>(1, 100000, 1000, 100);

    private final Spinner<Integer> delaySpin =
            new Spinner<>(0, 3000, 300, 100);

    private final CheckBox slowMotion =
            new CheckBox("Slow motion");

    private final Button startWorkersButton =
            new Button("Start Local Workers");

    private final Button parallelButton =
            new Button("Run Distributed");

    private final Button sequentialButton =
            new Button("Run Sequential");

    private final Button compareButton =
            new Button("Compare Both");

    private final Button resetButton =
            new Button("Reset Monitor");

    private final Label status =
            new Label("Ready. Start workers, then run a processing mode.");

    public LiveMonitorView(WorkspaceSession session, WorkersView workersView) {
        this.session = session;
        this.workersView = workersView;
        session.onEvent(event -> {
            if (event.type() == EventType.DATA_GENERATED) {
                live.reset();
                live.setBusy(true);
            }
            live.accept(event);
        });
        session.onReport(report -> {
            live.setBusy(false);
            status.setText(report.mode() + " run completed in " + report.elapsedMs() + " ms.");
        });

        workersField.setPrefWidth(340);

        recordsSpin.setEditable(true);
        threadsSpin.setEditable(true);
        workSpin.setEditable(true);
        delaySpin.setEditable(true);

        slowMotion.setSelected(true);

        startWorkersButton.setOnAction(e -> startWorkers());
        parallelButton.setOnAction(e -> runDistributed());
        sequentialButton.setOnAction(e -> runSequential());
        compareButton.setOnAction(e -> runProcessing(true, true));
        resetButton.setOnAction(e -> reset());

        reset();
    }

    public Node createView() {
        workersField.setText(session.endpoints());
        if (!session.dataset().isEmpty()) {
            recordsSpin.getValueFactory().setValue(session.recordsPerArea());
            workSpin.getValueFactory().setValue(session.workFactor());
        }
        return contentNode();
    }

    private VBox contentNode() {

        VBox content = new VBox(10);
        content.setPadding(new Insets(12));
        content.setStyle("-fx-background-color: #0b1423;");

        Node controls = controlsNode();
        Node monitor = live.node();

        content.getChildren().addAll(controls, monitor);

        VBox.setVgrow(controls, Priority.NEVER);
        VBox.setVgrow(monitor, Priority.ALWAYS);

        return content;
    }

    private Node controlsNode() {

        VBox controls = new VBox(10);
        controls.setPadding(new Insets(14));

        controls.setStyle(
                "-fx-background-color: #111c2e;" +
                        "-fx-background-radius: 12;"
        );

        Label description = new Label(
                "Configure processing and monitor actual backend events."
        );

        description.setStyle("-fx-text-fill: #aab8ca;");

        GridPane settings = new GridPane();
        settings.setHgap(14);
        settings.setVgap(8);

        addSetting(settings, 0, "Worker endpoints", workersField);
        addSetting(settings, 1, "Records per area", recordsSpin);
        addSetting(settings, 2, "Threads per worker", threadsSpin);
        addSetting(settings, 3, "Work factor", workSpin);
        addSetting(settings, 4, "Thread delay (ms)", delaySpin);

        HBox actions = new HBox(10,
                startWorkersButton,
                parallelButton,
                sequentialButton,
                compareButton,
                resetButton
        );

        status.setStyle(
                "-fx-text-fill: #8fd3ff;" +
                        "-fx-font-size: 12px;"
        );

        controls.getChildren().addAll(
                description,
                settings,
                slowMotion,
                actions,
                status
        );

        TitledPane executionControls = new TitledPane(
                "PDC EXECUTION CONTROLS",
                controls
        );

        executionControls.setExpanded(false);
        executionControls.setCollapsible(true);
        executionControls.setAnimated(false);
        executionControls.setMaxWidth(Double.MAX_VALUE);

        return executionControls;
    }

    private void addSetting(
            GridPane grid,
            int row,
            String name,
            Node control) {

        Label label = new Label(name);
        label.setStyle("-fx-text-fill: #cbd5e1;");

        grid.add(label, 0, row);
        grid.add(control, 1, row);
    }

    private void startWorkers() {
        try {
            if (WorkerEndpoint.parseList(workersField.getText()).isEmpty())
                throw new IllegalArgumentException("Enter at least one worker endpoint.");
            session.setEndpoints(workersField.getText());
            workersView.startLocalWorkers(threadsSpin.getValue());
            status.setText("Starting local workers. Check Worker Nodes for connectivity.");
        } catch (RuntimeException ex) {
            status.setText("Invalid worker endpoint list: " + ex.getMessage());
        }
    }

    private void runDistributed() {
        runProcessing(true);
    }

    private void runSequential() {
        runProcessing(false);
    }

    private void runProcessing(boolean distributed) {
        runProcessing(distributed, false);
    }

    private void runProcessing(boolean distributed, boolean compare) {

        final List<WorkerEndpoint> endpoints;

        try {

            endpoints = WorkerEndpoint.parseList(
                    workersField.getText()
            );

        } catch (Exception ex) {

            status.setText("Invalid worker endpoint list.");
            return;
        }

        final int records = recordsSpin.getValue();
        final int work = workSpin.getValue();

        final int delay = !compare && slowMotion.isSelected()
                ? delaySpin.getValue() : 0;

        if (!session.tryStartRun()) {
            status.setText("Another processing run is already in progress.");
            return;
        }
        session.setEndpoints(workersField.getText());

        setBusy(true);

        live.reset();
        live.setBusy(true);

        status.setText(
                distributed
                        ? "Distributed processing is running..."
                        : "Sequential processing is running..."
        );

        Thread runner = new Thread(() -> {

            try {

                List<AreaTask> tasks = session.tasksForRun(records, work, delay);

                fire(ThreadEvent.of(
                        "Master",
                        EventType.DATA_GENERATED,
                        0,
                        "",
                        "Master",
                        "Generated " + tasks.size()
                                + " areas with " + records
                                + " records per area."
                ));

                com.smartelectricity.model.RunReport report;
                if (compare) {
                    com.smartelectricity.model.RunReport sequential =
                            new SequentialProcessor(this::fire).run(tasks);
                    session.complete(sequential);
                    fire(ThreadEvent.of("Master", EventType.DATA_GENERATED, 0, "", "Master",
                            "Processing the same readings in parallel for comparison"));
                }
                if (distributed) {

                    MasterNode master =
                            new MasterNode(endpoints, this::fire);

                    report = master.run(tasks);

                } else {

                    SequentialProcessor processor =
                            new SequentialProcessor(this::fire);

                    report = processor.run(tasks);
                }
                session.complete(report);

                Platform.runLater(() ->
                        status.setText(
                                compare ? "Sequential and parallel comparison completed."
                                        : distributed
                                        ? "Distributed processing completed."
                                        : "Sequential processing completed."
                        )
                );

            } catch (Exception ex) {

                Platform.runLater(() ->
                        status.setText(
                                "Execution error: " + ex.getMessage()
                        )
                );

            } finally {

                Platform.runLater(() -> {

                    setBusy(false);
                    live.setBusy(false);

                });
                session.endRun();
            }

        }, "pdc-monitor-runner");

        runner.setDaemon(true);
        runner.start();
    }

    private void fire(ThreadEvent event) {
        session.publish(event);
    }

    private void reset() {

        live.reset();

        status.setText(
                "Monitor reset. Ready for a new run."
        );
    }

    private void setBusy(boolean busy) {

        startWorkersButton.setDisable(busy);
        parallelButton.setDisable(busy);
        sequentialButton.setDisable(busy);
        compareButton.setDisable(busy);
        resetButton.setDisable(busy);
    }
}
