package com.smartelectricity.ui;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

public class AppShell extends Application {

    private BorderPane root;
    private VBox sidebar;
    private VBox navigation;
    private StackPane contentArea;

    private final Map<String, Button> navigationButtons =
            new LinkedHashMap<>();

    private String activePage = "Overview";

    private static final String[][] PAGES = {
            {"Overview", "⌂", "System overview and key metrics"},
            {"PDC Architecture", "◇", "Master-worker network topology"},
            {"Live PDC Monitor", "◉", "Real-time threads and execution"},
            {"Worker Nodes", "▣", "Worker processes and thread pools"},
            {"Task Management", "≡", "Task allocation and processing"},
            {"Electricity Analytics", "▥", "Consumption and overload analysis"},
            {"Performance Lab", "↗", "Sequential and parallel benchmarks"},
            {"Data & Simulation", "⚙", "Dataset and simulation controls"},
            {"Run History", "◷", "Previous executions and reports"}
    };

    private final WorkspaceSession session = new WorkspaceSession();

    private final WorkersView workersView =
            new WorkersView(session);

    private final LiveMonitorView liveMonitorView =
            new LiveMonitorView(session, workersView);

    private final TaskManagementView taskManagementView =
            new TaskManagementView(session);

    private final ElectricityAnalyticsView electricityAnalyticsView =
            new ElectricityAnalyticsView();

    private Node workerPage;
    private Label systemStatus;
    private Label headerStatus;

    @Override
    public void start(Stage stage) {

        root = new BorderPane();
        root.getStyleClass().add("app-root");

        sidebar = buildSidebar();
        root.setLeft(sidebar);

        VBox mainArea = new VBox();
        mainArea.getStyleClass().add("main-area");

        Node header = buildHeader();

        contentArea = new StackPane();
        contentArea.getStyleClass().add("content-area");

        VBox.setVgrow(
                contentArea,
                Priority.ALWAYS
        );

        mainArea.getChildren().addAll(
                header,
                contentArea
        );

        root.setCenter(mainArea);

        workerPage = workersView.createView();
        session.onReport(report -> {
            systemStatus.setText(report.mode() + " run complete");
            headerStatus.setText("LATEST: " + report.mode());
            workersView.refreshStatus();
            if (activePage.equals("Overview") || activePage.equals("Electricity Analytics")
                    || activePage.equals("Performance Lab") || activePage.equals("Run History")) {
                showPage(activePage);
            }
        });
        session.onWorkerStatus(() -> {
            if (activePage.equals("Overview") || activePage.equals("PDC Architecture")) {
                showPage(activePage);
            }
        });

        showPage("Overview");

        Scene scene = new Scene(
                root,
                1500,
                920
        );

        var stylesheet =
                getClass().getResource("/css/theme.css");

        if (stylesheet != null) {
            scene.getStylesheets().add(
                    stylesheet.toExternalForm()
            );
        } else {
            System.err.println(
                    "WARNING: theme.css not found."
            );
        }

        stage.setTitle(
                "Smart Electricity | PDC Monitoring Platform"
        );

        stage.setMinWidth(1100);
        stage.setMinHeight(700);
        stage.setMaximized(true);
        stage.setScene(scene);
        stage.show();
    }

    // =====================================================
    // SIDEBAR
    // =====================================================

    private VBox buildSidebar() {

        VBox side = new VBox();

        side.getStyleClass().add("sidebar");

        side.setPrefWidth(255);
        side.setMinWidth(255);
        side.setMaxWidth(255);

        HBox brand = new HBox(12);

        brand.setAlignment(Pos.CENTER_LEFT);
        brand.getStyleClass().add("brand");

        Label logo = new Label("SE");
        logo.getStyleClass().add("brand-logo");

        VBox brandText = new VBox(3);

        Label name = new Label("SMART ENERGY");
        name.getStyleClass().add("brand-name");

        Label subtitle = new Label("PDC MONITORING");
        subtitle.getStyleClass().add("brand-subtitle");

        brandText.getChildren().addAll(
                name,
                subtitle
        );

        brand.getChildren().addAll(
                logo,
                brandText
        );

        Separator separator = new Separator();
        separator.getStyleClass().add("sidebar-separator");

        Label section = new Label("WORKSPACE");
        section.getStyleClass().add("section-label");

        navigation = new VBox(5);
        navigation.getStyleClass().add("navigation");

        for (String[] page : PAGES) {

            Button button = new Button();

            Label icon = new Label(page[1]);
            icon.getStyleClass().add("nav-icon");

            Label title = new Label(page[0]);
            title.getStyleClass().add("nav-title");

            HBox buttonContent = new HBox(
                    13,
                    icon,
                    title
            );

            buttonContent.setAlignment(
                    Pos.CENTER_LEFT
            );

            button.setGraphic(buttonContent);
            button.setMaxWidth(Double.MAX_VALUE);

            button.setAlignment(
                    Pos.CENTER_LEFT
            );

            button.getStyleClass().add("nav-button");

            button.setOnAction(
                    e -> showPage(page[0])
            );

            navigationButtons.put(
                    page[0],
                    button
            );

            navigation.getChildren().add(button);
        }

        Region spacer = new Region();

        VBox.setVgrow(
                spacer,
                Priority.ALWAYS
        );

        VBox systemCard = new VBox(9);

        systemCard.getStyleClass().add("system-card");

        Label systemTitle =
                new Label("SYSTEM STATUS");

        systemTitle.getStyleClass().add("system-title");

        HBox statusRow = new HBox(8);

        statusRow.setAlignment(
                Pos.CENTER_LEFT
        );

        Label dot = new Label("●");
        dot.getStyleClass().add("status-dot");

        systemStatus =
                new Label("Application Ready");

        systemStatus.getStyleClass().add("system-status");

        statusRow.getChildren().addAll(
                dot,
                systemStatus
        );

        Label version =
                new Label("VERSION 2.0.0");

        version.getStyleClass().add("system-version");

        systemCard.getChildren().addAll(
                systemTitle,
                statusRow,
                version
        );

        Label footer =
                new Label("SMART ELECTRICITY PDC");

        footer.getStyleClass().add("sidebar-footer");

        side.getChildren().addAll(
                brand,
                separator,
                section,
                navigation,
                spacer,
                systemCard,
                footer
        );

        return side;
    }

    // =====================================================
    // TOP HEADER
    // =====================================================

    private Node buildHeader() {

        HBox header = new HBox();

        header.getStyleClass().add("top-header");

        header.setAlignment(
                Pos.CENTER_LEFT
        );

        header.setPadding(
                new Insets(0, 28, 0, 28)
        );

        header.setPrefHeight(76);
        header.setMinHeight(76);

        VBox heading = new VBox(4);

        Label title =
                new Label("PDC MONITORING PLATFORM");

        title.getStyleClass().add("header-title");

        Label subtitle = new Label(
                "Distributed electricity load monitoring system"
        );

        subtitle.getStyleClass().add("header-subtitle");

        heading.getChildren().addAll(
                title,
                subtitle
        );

        Region spacer = new Region();

        HBox.setHgrow(
                spacer,
                Priority.ALWAYS
        );

        TextField search = new TextField();

        search.setPromptText(
                "Search workspace..."
        );

        search.setPrefWidth(220);

        search.getStyleClass().add("search-field");

        HBox status = new HBox(8);

        status.getStyleClass().add("header-status");

        status.setAlignment(
                Pos.CENTER
        );

        Label statusDot = new Label("●");
        statusDot.getStyleClass().add("status-dot");

        headerStatus =
                new Label("SYSTEM READY");

        headerStatus.getStyleClass().add(
                "header-status-text"
        );

        status.getChildren().addAll(
                statusDot,
                headerStatus
        );

        Label date = new Label(
                LocalDate.now().format(
                        DateTimeFormatter.ofPattern(
                                "dd MMM yyyy"
                        )
                )
        );

        date.getStyleClass().add("header-date");

        header.getChildren().addAll(
                heading,
                spacer,
                search,
                status,
                date
        );

        return header;
    }

    // =====================================================
    // NAVIGATION
    // =====================================================

    private void showPage(String pageName) {

        activePage = pageName;

        navigationButtons.forEach(
                (name, button) -> {

                    button.getStyleClass().remove(
                            "nav-button-active"
                    );

                    if (name.equals(pageName)) {
                        button.getStyleClass().add(
                                "nav-button-active"
                        );
                    }
                }
        );

        Node pageContent;

        if (pageName.equals("Overview")) {

            pageContent =
                    OverviewView.createView(session, this::showPage);

        } else if (pageName.equals("PDC Architecture")) {

            pageContent =
                    ArchitectureView.createView(session);

        } else if (pageName.equals("Live PDC Monitor")) {

            pageContent =
                    liveMonitorView.createView();

        } else if (pageName.equals("Worker Nodes")) {
            workersView.syncEndpoints();
            workersView.refreshStatus();
            pageContent = workerPage;

        } else if (pageName.equals("Task Management")) {

            pageContent =
                    taskManagementView.createView();

        } else if (pageName.equals("Electricity Analytics")) {

            pageContent =
                    electricityAnalyticsView.createView(session, () -> showPage("Electricity Analytics"));

        } else {

            pageContent =
                    createPlaceholder(pageName);
        }

        contentArea.getChildren().setAll(
                pageContent
        );
    }

    // =====================================================
    // PLACEHOLDER SCREENS
    // =====================================================


    private Node createPlaceholder(String pageName) {

        switch (pageName) {

            case "Performance Lab":
                return new PerformanceLabView(session).createView();

            case "Data & Simulation":
                return new DataSimulationView(session).createView();

            case "Run History":
                return new RunHistoryView(session, this::showPage).createView();

            default:
                VBox page = new VBox(14);
                page.getStyleClass().add("page-container");
                page.setPadding(new Insets(30));

                Label breadcrumb = new Label(
                        "WORKSPACE / " + pageName.toUpperCase()
                );
                breadcrumb.getStyleClass().add("breadcrumb");

                Label title = new Label(pageName);
                title.getStyleClass().add("page-title");

                Label description = new Label(
                        getDescription(pageName)
                );
                description.getStyleClass().add("page-description");

                Label message = new Label(
                        "This workspace is not yet implemented."
                );
                message.getStyleClass().add("placeholder-description");

                VBox card = new VBox(12, message);
                card.getStyleClass().add("placeholder-card");
                card.setPadding(new Insets(28));

                page.getChildren().addAll(
                        breadcrumb, title, description, card
                );

                return page;
        }
    }


    private String getDescription(String pageName) {

        for (String[] page : PAGES) {

            if (page[0].equals(pageName)) {
                return page[2];
            }
        }

        return "Smart Electricity monitoring workspace";
    }

    public static void main(String[] args) {
        launch(args);
    }
}
