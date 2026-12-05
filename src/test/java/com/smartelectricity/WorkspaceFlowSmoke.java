package com.smartelectricity;

import com.smartelectricity.core.SequentialProcessor;
import com.smartelectricity.model.AreaResult;
import com.smartelectricity.model.AreaTask;
import com.smartelectricity.model.RunReport;
import com.smartelectricity.net.MasterNode;
import com.smartelectricity.net.WorkerEndpoint;
import com.smartelectricity.net.WorkerNode;
import com.smartelectricity.ui.WorkspaceSession;
import com.smartelectricity.ui.AppShell;
import com.smartelectricity.ui.TaskManagementView;
import com.smartelectricity.ui.LiveMonitorView;
import com.smartelectricity.ui.WorkersView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.stage.Stage;

import java.net.ServerSocket;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Standalone integration check; run from a temporary working directory. */
public final class WorkspaceFlowSmoke {
    public static void main(String[] args) throws Exception {
        Platform.startup(() -> { });
        try {
            WorkspaceSession session = new WorkspaceSession();
            List<AreaTask> generated = session.generate(200, 3);
            List<AreaTask> tasks = session.tasksForRun(200, 3, 0);
            require(generated.size() == 8 && generated.get(0).kwh() == tasks.get(0).kwh(),
                    "The processing pages did not reuse the simulation readings");

            AtomicInteger events = new AtomicInteger();
            AtomicInteger reports = new AtomicInteger();
            CountDownLatch delivered = new CountDownLatch(2);
            session.onEvent(event -> events.incrementAndGet());
            session.onReport(report -> {
                reports.incrementAndGet();
                delivered.countDown();
            });

            int port;
            try (ServerSocket available = new ServerSocket(0)) { port = available.getLocalPort(); }
            WorkerNode worker = new WorkerNode(port, 2);
            Thread workerThread = new Thread(worker, "smoke-worker");
            workerThread.setDaemon(true);
            workerThread.start();
            Thread.sleep(300);

            RunReport sequential = new SequentialProcessor(session::publish).run(tasks);
            session.complete(sequential);
            RunReport parallel = new MasterNode(List.of(new WorkerEndpoint("localhost", port)),
                    session::publish).run(tasks);
            session.complete(parallel);
            require(delivered.await(10, TimeUnit.SECONDS), "Report subscribers were not notified");
            require(reports.get() == 2 && events.get() > 0, "The shared event stream is empty");
            require(session.repository().latestSnapshot().areas().size() == 8,
                    "Analytics did not receive the persisted area results");
            require(session.speedup() > 0, "Performance comparison was not updated");
            for (int i = 0; i < 8; i++) {
                AreaResult a = sequential.results().get(i);
                AreaResult b = parallel.results().get(i);
                require(Math.abs(a.totalKwh() - b.totalKwh()) < 0.000001
                        && a.overloadCount() == b.overloadCount(),
                        "Sequential and parallel results differ for " + a.areaName());
            }
            session.setEndpoints("localhost:" + port);
            CountDownLatch buttonReports = new CountDownLatch(3);
            session.onReport(report -> buttonReports.countDown());
            java.util.concurrent.atomic.AtomicReference<Throwable> actionFailure =
                    new java.util.concurrent.atomic.AtomicReference<>();
            Platform.runLater(() -> {
                try {
                    TaskManagementView taskPage = new TaskManagementView(session);
                    taskPage.createView();
                    click(taskPage, "runButton");
                } catch (Throwable ex) { actionFailure.set(ex); }
            });
            require(waitForCount(buttonReports, 2, 15), "Task Management did not complete its run");
            Platform.runLater(() -> {
                try {
                    WorkersView workerPage = new WorkersView(session);
                    workerPage.createView();
                    LiveMonitorView livePage = new LiveMonitorView(session, workerPage);
                    livePage.createView();
                    click(livePage, "compareButton");
                } catch (Throwable ex) { actionFailure.set(ex); }
            });
            require(buttonReports.await(15, TimeUnit.SECONDS), "Live Monitor comparison did not complete");
            if (actionFailure.get() != null) throw new AssertionError("Page action failed", actionFailure.get());
            require(session.dataset().get(0).kwh() == generated.get(0).kwh(),
                    "The page actions replaced the prepared simulation dataset");
            long latestId = session.repository().latestSnapshot().runId();
            session.selectRun(latestId - 1);
            require(session.selectedSnapshot().runId() == latestId - 1,
                    "Run History could not open its selected analytics report");
            session.selectRun(0);
            worker.stop();
            CountDownLatch pagesChecked = new CountDownLatch(1);
            AtomicInteger pages = new AtomicInteger();
            java.util.concurrent.atomic.AtomicReference<Throwable> uiFailure =
                    new java.util.concurrent.atomic.AtomicReference<>();
            Platform.runLater(() -> {
                try {
                    Stage stage = new Stage();
                    new AppShell().start(stage);
                    for (Node node : stage.getScene().getRoot().lookupAll(".nav-button")) {
                        ((Button) node).fire();
                        pages.incrementAndGet();
                    }
                    stage.close();
                } catch (Throwable ex) {
                    uiFailure.set(ex);
                } finally {
                    pagesChecked.countDown();
                }
            });
            require(pagesChecked.await(15, TimeUnit.SECONDS), "Application pages did not load");
            if (uiFailure.get() != null) throw new AssertionError("Application page failed", uiFailure.get());
            require(pages.get() == 9, "Expected to open all nine modules");
            System.out.println("Workspace flow verified: shared dataset, TCP worker, page actions, events, saved reports, analytics, comparison, nine modules.");
        } finally {
            Platform.exit();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void click(Object page, String field) throws Exception {
        var control = page.getClass().getDeclaredField(field);
        control.setAccessible(true);
        ((Button) control.get(page)).fire();
    }

    private static boolean waitForCount(CountDownLatch latch, long target, int seconds)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < deadline) {
            if (latch.getCount() <= target) return true;
            Thread.sleep(50);
        }
        return false;
    }
}
