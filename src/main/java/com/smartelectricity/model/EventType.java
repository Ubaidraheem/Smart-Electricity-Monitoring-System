package com.smartelectricity.model;

/**
 * Every observable step of the PDC pipeline. The number is the step (1..9)
 * from the proposal's "Project Workflow" that the event belongs to; the
 * "PDC Internals" screen uses it to light up the pipeline bar.
 */
public enum EventType {
    DATA_GENERATED(1),
    TASK_CREATED(2), TASK_QUEUED(2),
    TASK_ASSIGNED(3), WORKER_FAILED(3), FALLBACK(3),
    SEQ_START(4), WORKER_RECEIVED(4),
    THREAD_START(5), THREAD_DONE(5),
    MERGE(6), RESULT_SENT(6), RESULT_RECEIVED(6), LATCH_COUNTDOWN(6), SEQ_DONE(6), ALL_DONE(6),
    OVERLOAD_DETECTED(7),
    DASHBOARD_UPDATE(8),
    PERF_COMPARE(9);

    private final int step;

    EventType(int step) { this.step = step; }

    public int step() { return step; }
}
