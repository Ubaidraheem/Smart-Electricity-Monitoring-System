package com.smartelectricity.ui;

import com.smartelectricity.model.ThreadEvent;
import javafx.animation.AnimationTimer;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.*;
import java.util.function.Function;

/**
 * The second screen: "PDC Internals".
 * Shows, while a run is in progress:
 *   1. the 9 workflow steps from the proposal, lighting up as events arrive
 *   2. a live timeline: one lane per Master dispatcher / worker thread
 *   3. the task table (which worker got which area, and its status)
 *   4. the raw event log (including CountDownLatch and synchronized merges)
 *
 * All methods must be called on the JavaFX application thread.
 */
public final class LiveView {

    private static final String[] STEPS = {
            "Data Gen", "Divide", "Distribute", "Parallel Run",
            "Multithreading", "Synchronize", "Overload", "Dashboard", "Perf Eval"};

    // ---- state ----
    private final Map<String, List<Span>> lanes = new TreeMap<>(LiveView::compareLanes);
    private final ObservableList<ThreadEvent> events = FXCollections.observableArrayList();
    private final ObservableList<TaskRow> rows = FXCollections.observableArrayList();
    private final Map<Integer, TaskRow> rowById = new HashMap<>();
    private final int[] stepCounts = new int[STEPS.length];
    private int activeStep = -1;
    private long t0 = -1, tLast;
    private boolean busy, dirty = true;
    private int activeThreads, peakThreads, doneTasks;

    // ---- widgets ----
    private final BorderPane root = new BorderPane();
    private final Label[] stepLabels = new Label[STEPS.length];
    private final Label latchLabel = new Label();
    private final Label threadsLabel = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final Canvas canvas = new Canvas(900, 220);
    private final TableView<ThreadEvent> eventTable = new TableView<>(events);

    public LiveView() {
        // pipeline bar
        HBox steps = new HBox(6);
        steps.setPadding(new Insets(8));
        for (int i = 0; i < STEPS.length; i++) {
            Label l = new Label();
            l.setPadding(new Insets(4, 8, 4, 8));
            stepLabels[i] = l;
            HBox.setHgrow(l, Priority.ALWAYS);
            l.setMaxWidth(Double.MAX_VALUE);
            steps.getChildren().add(l);
        }
        // counters row
        latchLabel.setFont(Font.font(null, FontWeight.BOLD, 13));
        threadsLabel.setFont(Font.font(null, FontWeight.BOLD, 13));
        progress.setPrefWidth(260);
        HBox counters = new HBox(24, latchLabel, progress, threadsLabel);
        counters.setPadding(new Insets(0, 8, 8, 8));
        root.setTop(new VBox(steps, counters));

        // timeline
        StackPane holder = new StackPane(canvas);
        holder.setAlignment(javafx.geometry.Pos.TOP_LEFT);
        holder.widthProperty().addListener((o, a, w) -> { canvas.setWidth(w.doubleValue()); dirty = true; });
        ScrollPane timelineScroll = new ScrollPane(holder);
        timelineScroll.setFitToWidth(true);
        TitledPane timelinePane = new TitledPane("Live thread timeline (one lane per Master dispatcher / worker thread, colour = task)", timelineScroll);
        timelinePane.setCollapsible(false);
        timelinePane.setMaxHeight(Double.MAX_VALUE);

        // task table
        TableView<TaskRow> taskTable = new TableView<>(rows);
        taskTable.getColumns().add(propCol("Task", 50, r -> r.id));
        taskTable.getColumns().add(propCol("Area", 150, r -> r.area));
        taskTable.getColumns().add(propCol("Assigned to", 90, r -> r.worker));
        taskTable.getColumns().add(propCol("Status", 130, r -> r.status));
        TitledPane taskPane = new TitledPane("Task assignment (Master -> Workers)", taskTable);
        taskPane.setCollapsible(false);
        taskPane.setMaxHeight(Double.MAX_VALUE);

        // event log
        eventTable.getColumns().add(col("+ms", 70, e -> String.valueOf(e.timeMs() - Math.max(t0, 0))));
        eventTable.getColumns().add(col("Source", 110, ThreadEvent::source));
        eventTable.getColumns().add(col("Event", 165, e -> e.type().name()));
        eventTable.getColumns().add(col("Details", 620, ThreadEvent::message));
        TitledPane logPane = new TitledPane("Event log (what every thread is doing)", eventTable);
        logPane.setCollapsible(false);
        logPane.setMaxHeight(Double.MAX_VALUE);

        SplitPane bottom = new SplitPane(taskPane, logPane);
        bottom.setDividerPositions(0.36);
        SplitPane center = new SplitPane(timelinePane, bottom);
        center.setOrientation(javafx.geometry.Orientation.VERTICAL);
        center.setDividerPositions(0.42);
        root.setCenter(center);

        new AnimationTimer() {
            @Override public void handle(long now) {
                if (busy || dirty) { draw(); dirty = false; }
            }
        }.start();

        reset();
    }

    public Node node() { return root; }

    public void setBusy(boolean b) { busy = b; dirty = true; }

    /** Clears everything for a fresh run. */
    public void reset() {
        lanes.clear();
        events.clear();
        rows.clear();
        rowById.clear();
        Arrays.fill(stepCounts, 0);
        activeStep = -1;
        t0 = -1;
        tLast = 0;
        activeThreads = peakThreads = doneTasks = 0;
        refreshHeader();
        dirty = true;
    }

    /** Feed one event into the view. */
    public void accept(ThreadEvent e) {
        if (t0 < 0) t0 = e.timeMs();
        tLast = Math.max(tLast, e.timeMs());
        events.add(e);
        if (events.size() > 3000) events.remove(0);
        eventTable.scrollTo(events.size() - 1);

        int step = e.type().step() - 1;
        stepCounts[step]++;
        activeStep = step;

        switch (e.type()) {
            case TASK_CREATED -> row(e).status.set("CREATED");
            case TASK_QUEUED -> row(e).status.set("QUEUED");
            case TASK_ASSIGNED -> {
                TaskRow r = row(e);
                r.worker.set(e.worker());
                r.status.set("SENT to " + e.worker());
                open(e.source(), e);
            }
            case WORKER_RECEIVED -> row(e).status.set("PROCESSING (threads running)");
            case SEQ_START -> row(e).status.set("PROCESSING (1 thread)");
            case THREAD_START -> { open(e.source(), e); activeThreads++; peakThreads = Math.max(peakThreads, activeThreads); }
            case THREAD_DONE -> { close(e.source(), e); activeThreads = Math.max(0, activeThreads - 1); }
            case RESULT_RECEIVED -> { row(e).status.set("DONE"); close(e.source(), e); }
            case LATCH_COUNTDOWN, SEQ_DONE -> {
                doneTasks++;
                if (e.type() == com.smartelectricity.model.EventType.SEQ_DONE) { row(e).status.set("DONE"); row(e).worker.set("Seq"); }
            }
            case WORKER_FAILED -> { row(e).status.set("RE-QUEUED (worker failed)"); close(e.source(), e); }
            case FALLBACK -> { row(e).status.set("LOCAL FALLBACK"); row(e).worker.set("Master"); }
            default -> { }
        }
        refreshHeader();
        dirty = true;
    }

    // ------------------------------------------------------------------ helpers

    private TaskRow row(ThreadEvent e) {
        return rowById.computeIfAbsent(e.taskId(), id -> {
            TaskRow r = new TaskRow(id, e.area());
            rows.add(r);
            return r;
        });
    }

    private void open(String lane, ThreadEvent e) {
        lanes.computeIfAbsent(lane, k -> new ArrayList<>()).add(new Span(e.taskId(), e.timeMs()));
    }

    private void close(String lane, ThreadEvent e) {
        List<Span> list = lanes.get(lane);
        if (list == null) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            Span s = list.get(i);
            if (s.taskId == e.taskId() && s.end < 0) { s.end = e.timeMs(); return; }
        }
    }

    private void refreshHeader() {
        for (int i = 0; i < STEPS.length; i++) {
            Label l = stepLabels[i];
            l.setText((i + 1) + ". " + STEPS[i] + "  [" + stepCounts[i] + "]");
            String style = "-fx-background-radius: 6; -fx-font-size: 11px; ";
            if (i == activeStep) style += "-fx-background-color: #ffb74d; -fx-font-weight: bold;";
            else if (stepCounts[i] > 0) style += "-fx-background-color: #a5d6a7;";
            else style += "-fx-background-color: #e0e0e0; -fx-text-fill: #777;";
            l.setStyle(style);
        }
        int total = rows.size();
        latchLabel.setText("CountDownLatch: " + (total - doneTasks) + " of " + total + " tasks remaining");
        threadsLabel.setText("Active threads now: " + activeThreads + "   (peak: " + peakThreads + ")");
        progress.setProgress(total == 0 ? 0 : (double) doneTasks / total);
    }

    private void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double laneH = 24, top = 26, left = 150;
        double h = Math.max(200, top + lanes.size() * laneH + 12);
        if (canvas.getHeight() != h) canvas.setHeight(h);
        double w = canvas.getWidth();

        g.setFill(Color.web("#fbfbfb"));
        g.fillRect(0, 0, w, h);
        if (t0 < 0) {
            g.setFill(Color.GRAY);
            g.fillText("Run a task from the Dashboard tab - thread activity appears here live.", 20, 40);
            return;
        }
        long end = busy ? System.currentTimeMillis() : tLast;
        double range = Math.max(1000, end - t0);
        double right = w - 12;

        // time axis
        g.setFill(Color.GRAY);
        g.setStroke(Color.web("#dddddd"));
        for (int i = 0; i <= 5; i++) {
            double x = left + (right - left) * i / 5.0;
            g.strokeLine(x, top - 4, x, h);
            g.fillText(String.format("%.1fs", range * i / 5000.0), i == 5 ? x - 34 : x + 2, 14);
        }

        int i = 0;
        for (Map.Entry<String, List<Span>> en : lanes.entrySet()) {
            double y = top + i * laneH;
            g.setFill(i % 2 == 0 ? Color.web("#f0f3f7", 0.8) : Color.web("#ffffff", 0.0));
            g.fillRect(0, y, w, laneH);
            g.setFill(Color.BLACK);
            g.fillText(en.getKey(), 8, y + 16);
            for (Span s : en.getValue()) {
                double x1 = left + (s.start - t0) / range * (right - left);
                double x2 = left + ((s.end < 0 ? end : s.end) - t0) / range * (right - left);
                double bw = Math.max(3, x2 - x1);
                Color c = Color.hsb((s.taskId * 47) % 360, 0.55, 0.9);
                g.setFill(c);
                g.fillRoundRect(x1, y + 3, bw, laneH - 6, 6, 6);
                if (s.end < 0) {            // still running
                    g.setStroke(Color.web("#e65100"));
                    g.setLineWidth(2);
                    g.strokeRoundRect(x1, y + 3, bw, laneH - 6, 6, 6);
                    g.setLineWidth(1);
                }
                if (bw > 26) {
                    g.setFill(Color.BLACK);
                    g.fillText("#" + s.taskId, x1 + 4, y + 16);
                }
            }
            i++;
        }
    }

    /** Master lanes first, then workers, then sequential. */
    private static int compareLanes(String a, String b) {
        int ra = rank(a), rb = rank(b);
        return ra != rb ? Integer.compare(ra, rb) : a.compareTo(b);
    }

    private static int rank(String lane) {
        if (lane.startsWith("Master>")) return 0;
        if (lane.startsWith("W")) return 1;
        if (lane.startsWith("Master/Local")) return 2;
        if (lane.startsWith("Seq")) return 3;
        return 4;
    }

    private static final class Span {
        final int taskId;
        final long start;
        long end = -1;
        Span(int taskId, long start) { this.taskId = taskId; this.start = start; }
    }

    private static final class TaskRow {
        final StringProperty id;
        final StringProperty area;
        final StringProperty worker = new SimpleStringProperty("-");
        final StringProperty status = new SimpleStringProperty("");
        TaskRow(int id, String area) {
            this.id = new SimpleStringProperty("#" + id);
            this.area = new SimpleStringProperty(area);
        }
    }

    private static <T> TableColumn<T, String> col(String title, double width, Function<T, String> f) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(cd -> new SimpleStringProperty(f.apply(cd.getValue())));
        return c;
    }

    private static <T> TableColumn<T, String> propCol(String title, double width, Function<T, StringProperty> f) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setCellValueFactory(cd -> f.apply(cd.getValue()));
        return c;
    }
}
