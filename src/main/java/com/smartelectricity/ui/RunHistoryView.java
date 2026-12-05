
package com.smartelectricity.ui;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class RunHistoryView {
    private final WorkspaceSession session;
    private final Consumer<String> navigate;

    public RunHistoryView(WorkspaceSession session, Consumer<String> navigate) {
        this.session = session;
        this.navigate = navigate;
    }

    private static final String DB = "jdbc:sqlite:smart_electricity.db";
    private static final String CARD =
            "-fx-background-color:#111C2D;-fx-background-radius:12;" +
                    "-fx-border-color:#26364D;-fx-border-radius:12;";

    private final Label totalRuns = new Label("0");
    private final Label sequentialRuns = new Label("0");
    private final Label parallelRuns = new Label("0");
    private final Label details = new Label(
            "Select an execution to inspect its details."
    );

    private final TableView<RunEntry> table = new TableView<>();

    public Node createView() {

        VBox page = new VBox(18);
        page.setPadding(new Insets(28));
        page.setStyle("-fx-background-color:#0B1120;");

        Label title = label("Run History", 27, "#F1F5F9", true);

        Label description = label(
                "Review previously completed sequential and distributed electricity processing runs.",
                12, "#8494AA", false
        );

        HBox metrics = new HBox(
                12,
                metric("TOTAL EXECUTIONS", totalRuns),
                metric("SEQUENTIAL RUNS", sequentialRuns),
                metric("PARALLEL RUNS", parallelRuns)
        );

        metrics.getChildren().forEach(
                n -> HBox.setHgrow(n, Priority.ALWAYS)
        );

        buildTable();

        Button inspect = new Button("VIEW SELECTED RUN IN ANALYTICS");
        inspect.setDisable(true);
        inspect.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;" +
                "-fx-font-weight:bold;-fx-padding:11 18;");
        inspect.setOnAction(e -> {
            RunEntry selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) {
                session.selectRun(selected.id());
                navigate.accept("Electricity Analytics");
            }
        });

        table.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldValue, selected) -> {
                    if (selected != null) {
                        inspect.setDisable(false);
                        details.setText(
                                "RUN #" + selected.id() +
                                        " | Mode: " + selected.mode() +
                                        " | Started: " + selected.date() +
                                        " | Duration: " + selected.time() + " ms" +
                                        " | Workers: " + selected.workers() +
                                        " | Records: " +
                                        String.format("%,d", selected.records())
                        );
                    }
                    else inspect.setDisable(true);
                });

        Button refresh = new Button("REFRESH HISTORY");
        refresh.setStyle(
                "-fx-background-color:#2563EB;-fx-text-fill:white;" +
                        "-fx-font-weight:bold;-fx-padding:11 18;"
        );

        refresh.setOnAction(e -> loadHistory());

        details.setWrapText(true);
        details.setStyle(
                "-fx-text-fill:#93C5FD;-fx-font-size:11px;"
        );

        VBox detailCard = card("EXECUTION DETAILS", details);
        VBox historyCard = card("ALL EXECUTIONS", table);

        page.getChildren().addAll(
                title, description, metrics,
                new HBox(10, refresh, inspect), detailCard, historyCard
        );

        loadHistory();

        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setStyle(
                "-fx-background:#0B1120;-fx-background-color:#0B1120;"
        );

        return scroll;
    }

    private void buildTable() {

        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY
        );

        table.setPrefHeight(450);

        table.getColumns().addAll(
                column("ID", r -> String.valueOf(r.id())),
                column("DATE / TIME", RunEntry::date),
                column("MODE", RunEntry::mode),
                column("TIME (ms)", r -> String.valueOf(r.time())),
                column("WORKERS", r -> String.valueOf(r.workers())),
                column("TOTAL RECORDS",
                        r -> String.format("%,d", r.records()))
        );

        table.setPlaceholder(label(
                "No saved executions found.",
                11, "#8494AA", false
        ));
    }

    private void loadHistory() {

        List<RunEntry> entries = new ArrayList<>();

        int seq = 0;
        int par = 0;

        try (Connection connection =
                     DriverManager.getConnection(DB);
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(
                     "SELECT id, mode, started_at, elapsed_ms, workers, total_records " +
                             "FROM runs ORDER BY id DESC"
             )) {

            while (rs.next()) {

                String mode = rs.getString("mode");

                if ("SEQUENTIAL".equalsIgnoreCase(mode)) seq++;
                if ("PARALLEL".equalsIgnoreCase(mode)) par++;

                entries.add(new RunEntry(
                        rs.getLong("id"),
                        rs.getString("started_at"),
                        mode,
                        rs.getLong("elapsed_ms"),
                        rs.getInt("workers"),
                        rs.getLong("total_records")
                ));
            }

            table.setItems(
                    FXCollections.observableArrayList(entries)
            );

            totalRuns.setText(String.valueOf(entries.size()));
            sequentialRuns.setText(String.valueOf(seq));
            parallelRuns.setText(String.valueOf(par));

            details.setText(entries.isEmpty()
                    ? "No execution history is available yet. Run a workload first."
                    : "Loaded " + entries.size() + " saved executions. Select a row for details."
            );

        } catch (SQLException ex) {

            details.setText(
                    "Database error: " + ex.getMessage()
            );
        }
    }

    private TableColumn<RunEntry, String> column(
            String heading,
            java.util.function.Function<RunEntry, String> getter
    ) {
        TableColumn<RunEntry, String> col =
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
                "-fx-text-fill:#F1F5F9;" +
                        "-fx-font-size:22px;" +
                        "-fx-font-weight:bold;"
        );

        return box;
    }

    private VBox card(String heading, Node content) {

        VBox box = new VBox(
                12, label(heading, 10, "#E2E8F0", true), content
        );

        box.setPadding(new Insets(17));
        box.setStyle(CARD);

        return box;
    }

    private Label label(
            String text, int size, String color, boolean bold
    ) {
        Label l = new Label(text);
        l.setWrapText(true);

        l.setStyle(
                "-fx-text-fill:" + color +
                        ";-fx-font-size:" + size + "px;" +
                        (bold ? "-fx-font-weight:bold;" : "")
        );

        return l;
    }

    private record RunEntry(
            long id,
            String date,
            String mode,
            long time,
            int workers,
            long records
    ) {}
}
