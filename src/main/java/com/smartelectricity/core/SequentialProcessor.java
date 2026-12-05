package com.smartelectricity.core;

import com.smartelectricity.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** Baseline for Step 9: one thread, no network, areas processed one after another. */
public final class SequentialProcessor {

    private final Consumer<ThreadEvent> log;

    public SequentialProcessor(Consumer<ThreadEvent> log) { this.log = log; }

    public RunReport run(List<AreaTask> tasks) throws InterruptedException {
        long start = System.nanoTime();
        long records = 0;
        for (AreaTask t : tasks) {
            log.accept(ThreadEvent.of("Seq", EventType.TASK_CREATED, t.taskId(), t.areaName(), "",
                    "Task #" + t.taskId() + " created for " + t.areaName() + " (" + t.recordCount() + " records)"));
        }
        ExecutorService pool = AreaAnalyzer.newPool("Seq", 1);
        List<AreaResult> results = new ArrayList<>();
        try {
            for (AreaTask t : tasks) {
                log.accept(ThreadEvent.of("Seq", EventType.SEQ_START, t.taskId(), t.areaName(), "Seq",
                        "Task #" + t.taskId() + " started (single thread, no distribution)"));
                results.add(AreaAnalyzer.analyze(t, pool, 1, "Seq", log));
                log.accept(ThreadEvent.of("Seq", EventType.SEQ_DONE, t.taskId(), t.areaName(), "Seq",
                        "Task #" + t.taskId() + " done"));
                records += t.recordCount();
            }
        } finally {
            pool.shutdownNow();
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        log.accept(ThreadEvent.of("Seq", EventType.ALL_DONE, 0, "", "Seq", "Sequential run finished in " + ms + " ms"));
        return new RunReport("SEQUENTIAL", results, ms, 1, records);
    }
}
