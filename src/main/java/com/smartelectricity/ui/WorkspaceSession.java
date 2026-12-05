package com.smartelectricity.ui;

import com.smartelectricity.core.DataGenerator;
import com.smartelectricity.db.ResultRepository;
import com.smartelectricity.model.AreaTask;
import com.smartelectricity.model.RunReport;
import com.smartelectricity.model.ThreadEvent;
import javafx.application.Platform;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Shared workflow state for every page in the application shell. */
public final class WorkspaceSession {
    private final ResultRepository repository = new ResultRepository();
    private final List<Consumer<ThreadEvent>> eventListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<RunReport>> reportListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> workerListeners = new CopyOnWriteArrayList<>();
    private List<AreaTask> dataset = List.of();
    private int recordsPerArea;
    private int workFactor;
    private String endpoints = "localhost:5001,localhost:5002,localhost:5003";
    private RunReport latestReport;
    private long selectedRunId;
    private RunReport lastSequential;
    private RunReport lastParallel;
    private int onlineWorkers;
    private int availableThreads;
    private final AtomicBoolean running = new AtomicBoolean();

    public ResultRepository repository() { return repository; }

    public synchronized String endpoints() { return endpoints; }

    public synchronized void setEndpoints(String value) { endpoints = value; }

    public synchronized List<AreaTask> dataset() { return dataset; }

    public synchronized int recordsPerArea() { return recordsPerArea; }

    public synchronized int workFactor() { return workFactor; }

    public synchronized RunReport latestReport() { return latestReport; }

    public synchronized long selectedRunId() { return selectedRunId; }

    public synchronized void selectRun(long runId) { selectedRunId = runId; }

    public ResultRepository.AnalyticsSnapshot selectedSnapshot() {
        long id = selectedRunId();
        return id == 0 ? repository.latestSnapshot() : repository.snapshot(id);
    }

    public synchronized double speedup() {
        return lastSequential == null || lastParallel == null ? 0
                : (double) lastSequential.elapsedMs() / Math.max(1, lastParallel.elapsedMs());
    }

    public synchronized int onlineWorkers() { return onlineWorkers; }

    public synchronized int availableThreads() { return availableThreads; }

    public synchronized void setWorkerStatus(int online, int threads) {
        if (onlineWorkers == online && availableThreads == threads) return;
        onlineWorkers = online;
        availableThreads = threads;
        onFx(() -> workerListeners.forEach(Runnable::run));
    }

    public boolean tryStartRun() { return running.compareAndSet(false, true); }

    public boolean isRunning() { return running.get(); }

    public void endRun() { running.set(false); }

    public synchronized List<AreaTask> generate(int records, int work) {
        dataset = List.copyOf(DataGenerator.generate(records, work, 0));
        recordsPerArea = records;
        workFactor = work;
        lastSequential = null;
        lastParallel = null;
        latestReport = null;
        selectedRunId = 0;
        return dataset;
    }

    /** Reuse the generated readings, changing only the demonstration delay. */
    public synchronized List<AreaTask> tasksForRun(int records, int work, int delay) {
        if (dataset.isEmpty() || recordsPerArea != records || workFactor != work) {
            generate(records, work);
        }
        List<AreaTask> tasks = new ArrayList<>(dataset.size());
        for (AreaTask task : dataset) {
            tasks.add(new AreaTask(task.taskId(), task.areaName(), task.areaType(),
                    task.capacityKwh(), task.timestamps(), task.kwh(), work, delay));
        }
        return tasks;
    }

    public void onEvent(Consumer<ThreadEvent> listener) { eventListeners.add(listener); }

    public void onReport(Consumer<RunReport> listener) { reportListeners.add(listener); }

    public void onWorkerStatus(Runnable listener) { workerListeners.add(listener); }

    public void publish(ThreadEvent event) {
        onFx(() -> eventListeners.forEach(listener -> listener.accept(event)));
    }

    /** Persist before announcing completion, so every page reads the same report. */
    public void complete(RunReport report) {
        repository.save(report);
        synchronized (this) {
            latestReport = report;
            selectedRunId = 0;
            if ("SEQUENTIAL".equalsIgnoreCase(report.mode())) lastSequential = report;
            if ("PARALLEL".equalsIgnoreCase(report.mode())) lastParallel = report;
        }
        onFx(() -> reportListeners.forEach(listener -> listener.accept(report)));
    }

    private static void onFx(Runnable action) {
        if (Platform.isFxApplicationThread()) action.run();
        else Platform.runLater(action);
    }
}
