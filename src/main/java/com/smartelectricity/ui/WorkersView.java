
package com.smartelectricity.ui;

import com.smartelectricity.net.WorkerNode;
import com.smartelectricity.net.WorkerEndpoint;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class WorkersView {

    private static final String BG = "#0B1120";
    private static final String CARD = "#111C2D";
    private static final String BORDER = "#26364D";
    private static final String WHITE = "#E2E8F0";
    private static final String MUTED = "#8494AA";
    private static final String BLUE = "#60A5FA";
    private static final String GREEN = "#34D399";
    private static final String RED = "#F87171";

    private int threadsPerWorker = 4;
    private final WorkspaceSession session;

    private final ObservableList<WorkerRow> workers =
            FXCollections.observableArrayList();

    private final Map<Integer, WorkerNode> managedNodes =
            new ConcurrentHashMap<>();
    private final Map<Integer, Integer> managedThreads =
            new ConcurrentHashMap<>();

    private TableView<WorkerRow> workerTable;

    private Label onlineValue;
    private Label managedValue;
    private Label threadValue;
    private Label statusLabel;

    private volatile boolean startingWorkers = false;

    // =====================================================
    // CONSTRUCTOR
    // =====================================================

    public WorkersView(WorkspaceSession session) {
        this.session = session;

        workers.addAll(
                new WorkerRow("W5001", "localhost", 5001, 4),
                new WorkerRow("W5002", "localhost", 5002, 4),
                new WorkerRow("W5003", "localhost", 5003, 4)
        );
    }

    public void syncEndpoints() {
        try {
            List<WorkerEndpoint> endpoints = WorkerEndpoint.parseList(session.endpoints());
            workers.setAll(endpoints.stream()
                    .map(endpoint -> new WorkerRow(endpoint.id(), endpoint.host(),
                            endpoint.port(), managedThreads.getOrDefault(endpoint.port(), threadsPerWorker)))
                    .toList());
        } catch (RuntimeException ex) {
            if (statusLabel != null) statusLabel.setText("Invalid worker endpoints: " + ex.getMessage());
        }
    }

    // =====================================================
    // MAIN VIEW
    // =====================================================

    public Node createView() {
        syncEndpoints();

        VBox page = new VBox(22);
        page.setPadding(new Insets(30));
        page.setStyle("-fx-background-color: " + BG + ";");

        // HEADER

        Label breadcrumb = text(
                "WORKSPACE  /  WORKER NODES",
                10, MUTED, true
        );

        Label heading = text(
                "Worker Management",
                27, WHITE, true
        );

        Label subtitle = text(
                "Monitor distributed worker endpoints, connection availability and processing resources.",
                12, MUTED, false
        );

        VBox header = new VBox(7,
                breadcrumb,
                heading,
                subtitle
        );

        // SUMMARY CARDS

        HBox summary = new HBox(14);

        VBox onlineCard = metricCard(
                "ONLINE WORKERS",
                "0",
                "Connected worker endpoints",
                GREEN
        );

        VBox managedCard = metricCard(
                "MANAGED NODES",
                "0",
                "Started by this application",
                BLUE
        );

        VBox threadCard = metricCard(
                "AVAILABLE THREADS",
                "0",
                "Configured worker capacity",
                "#A78BFA"
        );

        onlineValue = (Label) onlineCard.getProperties().get("value");
        managedValue = (Label) managedCard.getProperties().get("value");
        threadValue = (Label) threadCard.getProperties().get("value");

        summary.getChildren().addAll(
                onlineCard,
                managedCard,
                threadCard
        );

        for (Node node : summary.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }

        // WORKER TABLE

        workerTable = new TableView<>();

        workerTable.setItems(workers);

        workerTable.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN
        );

        workerTable.getColumns().addAll(
                column("WORKER ID", "workerId", 110),
                column("HOST", "host", 140),
                column("PORT", "port", 80),
                column("THREAD POOL", "threads", 110),
                column("CONNECTION STATUS", "status", 150),
                column("MANAGEMENT", "management", 150)
        );

        workerTable.setPlaceholder(
                text("No worker nodes configured.", 11, MUTED, false)
        );

        workerTable.setPrefHeight(290);
        workerTable.setMinHeight(250);

        VBox tableCard = card(
                "CONFIGURED WORKER NODES",
                "Three worker endpoints configured on localhost. Each node uses a fixed four-thread analysis pool.",
                workerTable
        );

        // CONTROLS

        Button startButton = actionButton(
                "START LOCAL WORKERS",
                GREEN
        );

        Button stopButton = actionButton(
                "STOP MANAGED WORKERS",
                RED
        );

        Button refreshButton = actionButton(
                "REFRESH STATUS",
                BLUE
        );

        startButton.setOnAction(e -> startLocalWorkers(threadsPerWorker));

        stopButton.setOnAction(e -> stopManagedWorkers());

        refreshButton.setOnAction(e -> refreshStatus());

        HBox controls = new HBox(
                10,
                startButton,
                stopButton,
                refreshButton
        );

        controls.setAlignment(Pos.CENTER_LEFT);

        // ARCHITECTURE INFORMATION

        VBox architecture = informationCard(
                "WORKER ARCHITECTURE",
                new String[]{
                        "Each worker runs an independent WorkerNode server.",
                        "Workers communicate with the Master using TCP sockets.",
                        "Each worker maintains an ExecutorService thread pool.",
                        "AreaAnalyzer divides assigned tasks into processing chunks.",
                        "Completed AreaResult objects are returned to the Master."
                },
                BLUE
        );

        // COMMUNICATION INFORMATION

        VBox communication = informationCard(
                "COMMUNICATION PROTOCOL",
                new String[]{
                        "Master sends serialized AreaTask objects.",
                        "Worker receives the task through ObjectInputStream.",
                        "Worker threads process the assigned electricity data.",
                        "ThreadEvent objects report live execution progress.",
                        "AreaResult is transmitted back to the Master."
                },
                GREEN
        );

        HBox information = new HBox(
                14,
                architecture,
                communication
        );

        HBox.setHgrow(architecture, Priority.ALWAYS);
        HBox.setHgrow(communication, Priority.ALWAYS);

        // SYSTEM STATUS

        statusLabel = text(
                "Worker management initialized.",
                11,
                MUTED,
                false
        );

        VBox statusCard = card(
                "SYSTEM MESSAGE",
                "Worker lifecycle and connectivity feedback",
                statusLabel
        );

        // ASSEMBLE PAGE

        page.getChildren().addAll(
                header,
                summary,
                controls,
                tableCard,
                information,
                statusCard
        );

        ScrollPane scroll = new ScrollPane(page);

        scroll.setFitToWidth(true);

        scroll.setHbarPolicy(
                ScrollPane.ScrollBarPolicy.NEVER
        );

        scroll.setStyle(
                "-fx-background: " + BG + ";" +
                        "-fx-background-color: " + BG + ";"
        );

        refreshStatus();

        return scroll;
    }

    // =====================================================
    // START LOCAL WORKERS
    // =====================================================

    public void startLocalWorkers(int threads) {

        threadsPerWorker = threads;
        syncEndpoints();

        if (startingWorkers) {
            return;
        }

        startingWorkers = true;

        statusLabel.setText(
                "Starting local worker nodes..."
        );

        Thread starter = new Thread(() -> {

            int started = 0;
            int alreadyRunning = 0;
            int failed = 0;

            for (WorkerRow worker : List.copyOf(workers)) {

                int port = worker.port;

                if (!new WorkerEndpoint(worker.host, port).isLocal()) continue;

                // Check if worker is already responding.

                if (ping(worker.host, port)) {
                    alreadyRunning++;
                    continue;
                }

                WorkerNode node = new WorkerNode(
                        port,
                        threadsPerWorker
                );

                Thread thread = new Thread(
                        node,
                        "worker-" + port
                );

                thread.setDaemon(true);

                managedNodes.put(port, node);
                managedThreads.put(port, threadsPerWorker);

                thread.start();

                boolean ready = false;

                // Wait for the server socket to become available.

                for (int attempt = 0; attempt < 25; attempt++) {

                    try {
                        Thread.sleep(100);

                    } catch (InterruptedException ex) {

                        Thread.currentThread().interrupt();
                        break;
                    }

                    if (ping(worker.host, port)) {
                        ready = true;
                        break;
                    }
                }

                if (ready) {
                    started++;

                } else {

                    node.stop();
                    managedNodes.remove(port);
                    managedThreads.remove(port);
                    failed++;
                }
            }

            final int startedCount = started;
            final int existingCount = alreadyRunning;
            final int failedCount = failed;

            startingWorkers = false;

            Platform.runLater(() -> {

                statusLabel.setText(
                        startedCount + " worker(s) started. " +
                                existingCount + " already online. " +
                                failedCount + " failed to start."
                );

                refreshStatus();
            });

        }, "worker-starter");

        starter.setDaemon(true);
        starter.start();
    }

    // =====================================================
    // STOP MANAGED WORKERS
    // =====================================================

    private void stopManagedWorkers() {

        int stopped = managedNodes.size();

        for (WorkerNode node : managedNodes.values()) {
            node.stop();
        }

        managedNodes.clear();
        managedThreads.clear();

        statusLabel.setText(
                stopped + " application-managed worker(s) stopped. " +
                        "Externally running workers are unaffected."
        );

        refreshStatus();
    }

    // =====================================================
    // REFRESH WORKER STATUS
    // =====================================================

    public void refreshStatus() {

        statusLabel.setText(
                "Checking worker connectivity..."
        );

        Thread checker = new Thread(() -> {

            Map<Integer, String> statuses =
                    new ConcurrentHashMap<>();

            Map<Integer, String> managementStates =
                    new ConcurrentHashMap<>();

            int online = 0;
            int managed = 0;
            int threadCapacity = 0;

            for (WorkerRow worker : workers) {

                boolean connected = ping(
                        worker.host,
                        worker.port
                );

                boolean isManaged =
                        managedNodes.containsKey(worker.port);

                statuses.put(
                        worker.port,
                        connected ? "ONLINE" : "OFFLINE"
                );

                managementStates.put(
                        worker.port,
                        isManaged
                                ? "APPLICATION MANAGED"
                                : connected
                                ? "EXTERNAL"
                                : "NOT RUNNING"
                );

                if (connected) {
                    online++;
                    threadCapacity += worker.threads;
                }

                if (connected && isManaged) {
                    managed++;
                }
            }

            final int onlineCount = online;
            final int managedCount = managed;
            final int availableThreadCount = threadCapacity;

            Platform.runLater(() -> {

                for (WorkerRow worker : workers) {

                    worker.status = statuses.get(worker.port);

                    worker.management =
                            managementStates.get(worker.port);
                }

                workerTable.refresh();

                onlineValue.setText(
                        String.valueOf(onlineCount)
                );

                managedValue.setText(
                        String.valueOf(managedCount)
                );

                threadValue.setText(
                        String.valueOf(
                                availableThreadCount
                        )
                );

                session.setWorkerStatus(onlineCount, availableThreadCount);

                statusLabel.setText(
                        onlineCount + " of " +
                                workers.size() +
                                " worker endpoints are responding."
                );
            });

        }, "worker-health-check");

        checker.setDaemon(true);
        checker.start();
    }

    // =====================================================
    // TCP HEALTH CHECK
    // =====================================================

    private boolean ping(String host, int port) {

        try (Socket socket = new Socket()) {

            socket.connect(
                    new InetSocketAddress(host, port),
                    700
            );

            socket.setSoTimeout(1000);

            ObjectOutputStream out =
                    new ObjectOutputStream(
                            new BufferedOutputStream(
                                    socket.getOutputStream()
                            )
                    );

            out.flush();

            out.writeObject("PING");
            out.flush();

            ObjectInputStream in =
                    new ObjectInputStream(
                            new BufferedInputStream(
                                    socket.getInputStream()
                            )
                    );

            return "PONG".equals(in.readObject());

        } catch (Exception e) {

            return false;
        }
    }

    // =====================================================
    // SUMMARY CARDS
    // =====================================================

    private VBox metricCard(
            String title,
            String value,
            String description,
            String accent
    ) {

        VBox box = new VBox(11);

        box.setPadding(new Insets(20));

        box.setMinHeight(125);

        box.setStyle(cardStyle());

        Label heading = text(
                title, 10, MUTED, true
        );

        Label number = text(
                value, 27, accent, true
        );

        Label detail = text(
                description, 10, MUTED, false
        );

        box.getChildren().addAll(
                heading,
                number,
                detail
        );

        box.getProperties().put(
                "value",
                number
        );

        return box;
    }

    // =====================================================
    // INFORMATION CARDS
    // =====================================================

    private VBox informationCard(
            String title,
            String[] items,
            String accent
    ) {

        VBox box = new VBox(13);

        box.setPadding(new Insets(20));

        box.setStyle(cardStyle());

        box.getChildren().add(
                text(title, 12, WHITE, true)
        );

        for (String item : items) {

            HBox row = new HBox(9);

            Label bullet = text(
                    "●", 9, accent, true
            );

            Label detail = text(
                    item, 10, MUTED, false
            );

            row.getChildren().addAll(
                    bullet,
                    detail
            );

            box.getChildren().add(row);
        }

        return box;
    }

    // =====================================================
    // REUSABLE CARD
    // =====================================================

    private VBox card(
            String title,
            String subtitle,
            Node content
    ) {

        VBox box = new VBox(13);

        box.setPadding(new Insets(20));

        box.setStyle(cardStyle());

        box.getChildren().addAll(
                text(title, 12, WHITE, true),
                text(subtitle, 10, MUTED, false),
                content
        );

        return box;
    }

    // =====================================================
    // CARD STYLING
    // =====================================================

    private String cardStyle() {

        return "-fx-background-color: " + CARD + ";" +
                "-fx-background-radius: 11;" +
                "-fx-border-color: " + BORDER + ";" +
                "-fx-border-radius: 11;";
    }

    // =====================================================
    // TABLE COLUMNS
    // =====================================================

    private TableColumn<WorkerRow, String> column(
            String title,
            String property,
            double width
    ) {

        TableColumn<WorkerRow, String> col =
                new TableColumn<>(title);

        col.setCellValueFactory(
                new javafx.scene.control.cell.PropertyValueFactory<>(
                        property
                )
        );

        col.setPrefWidth(width);

        return col;
    }

    // =====================================================
    // BUTTON STYLING
    // =====================================================

    private Button actionButton(
            String title,
            String accent
    ) {

        Button button = new Button(title);

        button.setStyle(
                "-fx-background-color: " + CARD + ";" +
                        "-fx-text-fill: " + accent + ";" +
                        "-fx-border-color: " + accent + ";" +
                        "-fx-border-radius: 6;" +
                        "-fx-background-radius: 6;" +
                        "-fx-font-size: 10px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-padding: 11 17 11 17;"
        );

        return button;
    }

    // =====================================================
    // TEXT STYLING
    // =====================================================

    private Label text(
            String value,
            double size,
            String color,
            boolean bold
    ) {

        Label label = new Label(value);

        label.setWrapText(true);

        label.setStyle(
                "-fx-font-family: 'Segoe UI';" +
                        "-fx-font-size: " + size + "px;" +
                        "-fx-text-fill: " + color + ";" +
                        "-fx-font-weight: " +
                        (bold ? "bold" : "normal") + ";"
        );

        return label;
    }

    // =====================================================
    // WORKER DATA MODEL
    // =====================================================

    public static class WorkerRow {

        private final String workerId;
        private final String host;
        private final int port;
        private final int threads;

        private String status = "CHECKING";

        private String management = "NOT RUNNING";

        public WorkerRow(
                String workerId,
                String host,
                int port,
                int threads
        ) {

            this.workerId = workerId;
            this.host = host;
            this.port = port;
            this.threads = threads;
        }

        public String getWorkerId() {
            return workerId;
        }

        public String getHost() {
            return host;
        }

        public String getPort() {
            return String.valueOf(port);
        }

        public String getThreads() {
            return String.valueOf(threads);
        }

        public String getStatus() {
            return status;
        }

        public String getManagement() {
            return management;
        }
    }
}
