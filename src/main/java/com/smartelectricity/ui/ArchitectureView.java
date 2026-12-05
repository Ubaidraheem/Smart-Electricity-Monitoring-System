
package com.smartelectricity.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.*;
import com.smartelectricity.net.WorkerEndpoint;

import java.util.ArrayList;
import java.util.List;

public class ArchitectureView {

    private static final String BG = "#0B1120";
    private static final String CARD = "#111C2D";
    private static final String BORDER = "#26364D";
    private static final String WHITE = "#E2E8F0";
    private static final String MUTED = "#8494AA";
    private static final String BLUE = "#60A5FA";
    private static final String GREEN = "#34D399";
    private static final String PURPLE = "#A78BFA";

    public static Node createView(WorkspaceSession session) {

        VBox page = new VBox(22);
        page.setPadding(new Insets(30));
        page.setStyle("-fx-background-color: " + BG + ";");

        // -------------------------------------------------
        // PAGE HEADER
        // -------------------------------------------------

        Label breadcrumb = text(
                "WORKSPACE  /  PDC ARCHITECTURE",
                10, MUTED, true
        );

        Label heading = text(
                "Distributed Architecture",
                27, WHITE, true
        );

        Label subtitle = text(
                "Explore how electricity processing tasks move through the distributed system.",
                12, MUTED, false
        );

        VBox header = new VBox(7,
                breadcrumb, heading, subtitle
        );
        Label current = text("CURRENT WORKFLOW: " +
                (session.dataset().isEmpty() ? "prepare simulation data" :
                        session.latestReport() == null ? "dataset ready for distribution" :
                                session.latestReport().mode() + " report completed"),
                11, BLUE, true);

        // -------------------------------------------------
        // ARCHITECTURE SUMMARY
        // -------------------------------------------------

        HBox summary = new HBox(14);

        int configuredWorkers;
        try { configuredWorkers = WorkerEndpoint.parseList(session.endpoints()).size(); }
        catch (RuntimeException ex) { configuredWorkers = 0; }
        summary.getChildren().addAll(
                summaryCard("MASTER NODE", "01", "Central coordinator", BLUE),
                summaryCard("WORKER NODES", String.valueOf(configuredWorkers),
                        session.onlineWorkers() + " currently online", GREEN),
                summaryCard("AVAILABLE THREADS", String.valueOf(session.availableThreads()),
                        "Across online workers", PURPLE),
                summaryCard("COMMUNICATION", "TCP", "Java socket protocol", "#FBBF24")
        );

        for (Node n : summary.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
        }

        // -------------------------------------------------
        // MASTER NODE
        // -------------------------------------------------

        VBox master = nodeCard(
                "MASTER NODE",
                "Coordinator",
                "Central task distribution and result aggregation",
                BLUE,
                new String[]{
                        "Creates AreaTask objects",
                        "Maintains shared BlockingQueue",
                        "Runs one dispatcher per worker",
                        "Receives AreaResult objects",
                        "Waits using CountDownLatch",
                        "Combines results into RunReport"
                }
        );

        master.setMaxWidth(560);
        master.setAlignment(Pos.CENTER_LEFT);

        HBox masterHolder = new HBox(master);
        masterHolder.setAlignment(Pos.CENTER);

        // -------------------------------------------------
        // COMMUNICATION LABEL
        // -------------------------------------------------

        VBox downConnector = new VBox(5);
        downConnector.setAlignment(Pos.CENTER);

        Label downArrow = text("↓", 28, BLUE, true);
        Label downLabel = text(
                "TASK DISTRIBUTION  ·  TCP SOCKETS",
                10, BLUE, true
        );

        downConnector.getChildren().addAll(
                downArrow, downLabel
        );

        // -------------------------------------------------
        // WORKER NODES
        // -------------------------------------------------

        HBox workers = new HBox(14);
        workers.setAlignment(Pos.TOP_CENTER);

        String[] workerIds = {"W5001", "W5002", "W5003"};

        for (String id : workerIds) {
            VBox worker = workerCard(id);
            HBox.setHgrow(worker, Priority.ALWAYS);
            workers.getChildren().add(worker);
        }

        // -------------------------------------------------
        // RETURN COMMUNICATION
        // -------------------------------------------------

        VBox upConnector = new VBox(5);
        upConnector.setAlignment(Pos.CENTER);

        Label upArrow = text("↑", 28, GREEN, true);

        Label upLabel = text(
                "RESULT RETURN  ·  AreaResult",
                10, GREEN, true
        );

        upConnector.getChildren().addAll(
                upArrow, upLabel
        );

        // -------------------------------------------------
        // AGGREGATION
        // -------------------------------------------------

        VBox aggregation = aggregationCard();

        aggregation.setMaxWidth(650);

        HBox aggregationHolder = new HBox(aggregation);
        aggregationHolder.setAlignment(Pos.CENTER);

        // -------------------------------------------------
        // ARCHITECTURE INFORMATION
        // -------------------------------------------------

        HBox information = new HBox(14);

        information.getChildren().addAll(
                informationCard(
                        "DISTRIBUTED PROCESSING",
                        "The Master creates independent area tasks and sends them to available worker nodes. Each worker receives work through its own TCP socket connection.",
                        BLUE
                ),
                informationCard(
                        "MULTITHREADING",
                        "Each worker owns an ExecutorService thread pool. AreaAnalyzer divides an assigned task into chunks that can be processed concurrently.",
                        GREEN
                ),
                informationCard(
                        "SYNCHRONIZATION",
                        "The Master uses a CountDownLatch to wait for task results. A ConcurrentHashMap stores results safely as they arrive.",
                        PURPLE
                )
        );

        for (Node n : information.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
        }

        // -------------------------------------------------
        // IMPLEMENTATION DETAILS
        // -------------------------------------------------

        VBox implementation = implementationCard();

        Label note = text(
                "Topology diagram illustrates the PDC design; summary counts reflect the current workspace.",
                10, MUTED, false
        );

        page.getChildren().addAll(
                header,
                current,
                summary,
                sectionTitle("SYSTEM TOPOLOGY",
                        "Master-worker communication and processing hierarchy"),
                masterHolder,
                downConnector,
                workers,
                upConnector,
                aggregationHolder,
                sectionTitle("HOW THE SYSTEM WORKS",
                        "Core distributed computing concepts"),
                information,
                implementation,
                note
        );

        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle(
                "-fx-background: " + BG + ";" +
                        "-fx-background-color: " + BG + ";"
        );

        return scroll;
    }

    // =====================================================
    // SUMMARY CARDS
    // =====================================================

    private static VBox summaryCard(
            String title,
            String value,
            String detail,
            String accent
    ) {

        VBox box = baseCard();

        Label heading = text(title, 10, MUTED, true);
        Label number = text(value, 25, accent, true);
        Label description = text(detail, 10, MUTED, false);

        box.getChildren().addAll(
                heading, number, description
        );

        box.setMinHeight(112);

        return box;
    }

    // =====================================================
    // MASTER / WORKER CARD
    // =====================================================

    private static VBox nodeCard(
            String name,
            String role,
            String description,
            String accent,
            String[] responsibilities
    ) {

        VBox box = baseCard();
        box.setSpacing(12);
        box.setPadding(new Insets(22));

        HBox heading = new HBox(10);
        heading.setAlignment(Pos.CENTER_LEFT);

        Label icon = text("▣", 23, accent, true);
        VBox names = new VBox(4);

        names.getChildren().addAll(
                text(name, 14, WHITE, true),
                text(role, 10, accent, true)
        );

        heading.getChildren().addAll(icon, names);

        Label detail = text(
                description, 11, MUTED, false
        );

        SeparatorLine line = new SeparatorLine();

        VBox list = new VBox(9);

        for (String responsibility : responsibilities) {
            HBox row = new HBox(9);

            Label bullet = text("•", 13, accent, true);
            Label item = text(
                    responsibility, 10, WHITE, false
            );

            row.getChildren().addAll(bullet, item);
            row.setAlignment(Pos.CENTER_LEFT);

            list.getChildren().add(row);
        }

        box.getChildren().addAll(
                heading, detail, line, list
        );

        return box;
    }

    // =====================================================
    // WORKER CARD
    // =====================================================

    private static VBox workerCard(String workerId) {

        VBox box = baseCard();
        box.setPadding(new Insets(18));
        box.setSpacing(12);
        box.setMinWidth(180);

        HBox heading = new HBox();
        heading.setAlignment(Pos.CENTER_LEFT);

        Label icon = text("▣", 22, GREEN, true);
        Label name = text(workerId, 15, WHITE, true);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label status = text("CONFIG", 9, GREEN, true);

        heading.getChildren().addAll(
                icon, name, spacer, status
        );

        Label endpoint = text(
                "localhost:" + workerId.substring(1),
                10, MUTED, false
        );

        Label poolTitle = text(
                "ANALYSIS THREAD POOL",
                9, MUTED, true
        );

        VBox threads = new VBox(7);

        for (int i = 1; i <= 4; i++) {

            HBox thread = new HBox(8);
            thread.setAlignment(Pos.CENTER_LEFT);

            Label threadName = text(
                    "T" + i, 10, GREEN, true
            );

            Region spacer2 = new Region();
            HBox.setHgrow(spacer2, Priority.ALWAYS);

            Label threadStatus = text(
                    "AVAILABLE", 8, MUTED, false
            );

            thread.getChildren().addAll(
                    threadName, spacer2, threadStatus
            );

            thread.setPadding(new Insets(7, 9, 7, 9));
            thread.setStyle(
                    "-fx-background-color: #142D29;" +
                            "-fx-background-radius: 6;"
            );

            threads.getChildren().add(thread);
        }

        Label processInfo = text(
                "ExecutorService · Fixed Thread Pool",
                9, MUTED, false
        );

        box.getChildren().addAll(
                heading,
                endpoint,
                poolTitle,
                threads,
                processInfo
        );

        return box;
    }

    // =====================================================
    // RESULT AGGREGATION
    // =====================================================

    private static VBox aggregationCard() {

        VBox box = baseCard();
        box.setPadding(new Insets(20));
        box.setSpacing(11);

        Label heading = text(
                "RESULT AGGREGATION",
                13, WHITE, true
        );

        Label subtitle = text(
                "Master receives and combines worker results",
                10, MUTED, false
        );

        HBox mechanisms = new HBox(10);

        mechanisms.getChildren().addAll(
                mechanism("ConcurrentHashMap", "Stores completed results"),
                mechanism("CountDownLatch", "Coordinates task completion"),
                mechanism("RunReport", "Produces final report")
        );

        for (Node n : mechanisms.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
        }

        box.getChildren().addAll(
                heading, subtitle, mechanisms
        );

        return box;
    }

    private static VBox mechanism(
            String name,
            String description
    ) {

        VBox box = new VBox(7);
        box.setPadding(new Insets(12));
        box.setStyle(
                "-fx-background-color: #1B2540;" +
                        "-fx-background-radius: 8;"
        );

        box.getChildren().addAll(
                text(name, 10, PURPLE, true),
                text(description, 9, MUTED, false)
        );

        return box;
    }

    // =====================================================
    // INFORMATION CARDS
    // =====================================================

    private static VBox informationCard(
            String title,
            String description,
            String accent
    ) {

        VBox box = baseCard();
        box.setSpacing(10);
        box.setMinHeight(145);

        box.getChildren().addAll(
                text("●", 13, accent, true),
                text(title, 12, WHITE, true),
                text(description, 10, MUTED, false)
        );

        return box;
    }

    // =====================================================
    // IMPLEMENTATION REFERENCE
    // =====================================================

    private static VBox implementationCard() {

        VBox box = baseCard();

        Label heading = text(
                "BACKEND IMPLEMENTATION REFERENCE",
                12, WHITE, true
        );

        String[][] classes = {
                {"MasterNode", "Task distribution and result collection"},
                {"WorkerNode", "Independent TCP worker server"},
                {"WorkerEndpoint", "Worker address and port"},
                {"AreaAnalyzer", "Parallel chunk processing"},
                {"AreaTask", "Serializable electricity work unit"},
                {"AreaResult", "Processed area result"},
                {"ThreadEvent", "Execution monitoring events"}
        };

        VBox rows = new VBox(0);

        for (String[] item : classes) {

            HBox row = new HBox(15);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(10, 4, 10, 4));

            Label className = text(
                    item[0], 11, BLUE, true
            );

            Label description = text(
                    item[1], 10, MUTED, false
            );

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            row.getChildren().addAll(
                    className, spacer, description
            );

            rows.getChildren().add(row);
        }

        box.getChildren().addAll(heading, rows);

        return box;
    }

    // =====================================================
    // SECTION HEADING
    // =====================================================

    private static VBox sectionTitle(
            String title,
            String subtitle
    ) {

        return new VBox(5,
                text(title, 13, WHITE, true),
                text(subtitle, 10, MUTED, false)
        );
    }

    // =====================================================
    // BASE CARD
    // =====================================================

    private static VBox baseCard() {

        VBox box = new VBox(10);

        box.setPadding(new Insets(17));

        box.setStyle(
                "-fx-background-color: " + CARD + ";" +
                        "-fx-background-radius: 11;" +
                        "-fx-border-color: " + BORDER + ";" +
                        "-fx-border-radius: 11;"
        );

        return box;
    }

    // =====================================================
    // TEXT
    // =====================================================

    private static Label text(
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
    // SIMPLE DIVIDER
    // =====================================================

    private static class SeparatorLine extends Region {

        SeparatorLine() {
            setPrefHeight(1);
            setMaxHeight(1);
            setStyle("-fx-background-color: " + BORDER + ";");
        }
    }
}
