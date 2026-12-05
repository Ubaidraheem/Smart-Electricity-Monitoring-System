package com.smartelectricity.net;

import com.smartelectricity.core.AreaAnalyzer;
import com.smartelectricity.model.*;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The Master Node.
 *
 *  - puts all area tasks in a shared queue (Step 2)
 *  - starts one dispatcher thread per worker; each one repeatedly takes a task
 *    from the queue and sends it to its worker over a socket (Step 3)
 *  - waits on a CountDownLatch until every task has a result (Step 6)
 *  - if a worker dies, its task goes back to the queue; if every worker is
 *    dead, the Master finishes the remaining tasks itself (fault tolerance)
 */
public final class MasterNode {

    private final List<WorkerEndpoint> workers;
    private final Consumer<ThreadEvent> log;

    public MasterNode(List<WorkerEndpoint> workers, Consumer<ThreadEvent> log) {
        this.workers = workers;
        this.log = log;
    }

    public RunReport run(List<AreaTask> tasks) throws InterruptedException {
        long start = System.nanoTime();

        BlockingQueue<AreaTask> queue = new LinkedBlockingQueue<>();
        Map<Integer, AreaResult> results = new ConcurrentHashMap<>();
        CountDownLatch latch = new CountDownLatch(tasks.size());
        AtomicInteger alive = new AtomicInteger(workers.size());
        long records = 0;

        for (AreaTask t : tasks) {
            emit("Master", EventType.TASK_CREATED, t, "", "Task #" + t.taskId() + " created for " + t.areaName()
                    + " (" + t.recordCount() + " records)");
            queue.add(t);
            emit("Master", EventType.TASK_QUEUED, t, "", "Task #" + t.taskId() + " placed in the shared task queue");
            records += t.recordCount();
        }

        List<Thread> dispatchers = new ArrayList<>();
        for (WorkerEndpoint w : workers) {
            Thread d = new Thread(() -> dispatch(w, queue, results, latch, alive), "Master>" + w.port());
            d.setDaemon(true);
            dispatchers.add(d);
            d.start();
        }

        // Synchronization: wait until all results are in (or every worker is gone)
        while (!latch.await(300, TimeUnit.MILLISECONDS)) {
            if (alive.get() == 0) break;
        }

        // Fault tolerance: anything still missing is processed by the Master itself
        for (AreaTask t : tasks) {
            if (!results.containsKey(t.taskId())) {
                emit("Master", EventType.FALLBACK, t, "Master/Local",
                        "No worker available -> Master processes task #" + t.taskId() + " locally");
                ExecutorService local = AreaAnalyzer.newPool("Master/Local", 2);
                try {
                    results.put(t.taskId(), AreaAnalyzer.analyze(t, local, 2, "Master/Local", log));
                } finally {
                    local.shutdownNow();
                }
            }
        }

        List<AreaResult> ordered = new ArrayList<>(results.values());
        ordered.sort(Comparator.comparingInt(AreaResult::taskId));
        long ms = (System.nanoTime() - start) / 1_000_000;
        log.accept(ThreadEvent.of("Master", EventType.ALL_DONE, 0, "", "Master",
                "All " + tasks.size() + " tasks combined into one report in " + ms + " ms"));
        return new RunReport("PARALLEL", ordered, ms, workers.size(), records);
    }

    /** Runs in its own thread: feeds ONE worker from the shared queue. */
    private void dispatch(WorkerEndpoint w, BlockingQueue<AreaTask> queue,
                          Map<Integer, AreaResult> results, CountDownLatch latch, AtomicInteger alive) {
        String lane = "Master>" + w.port();
        try {
            while (latch.getCount() > 0) {
                AreaTask t = queue.poll(200, TimeUnit.MILLISECONDS);
                if (t == null) continue;

                emit(lane, EventType.TASK_ASSIGNED, t, w.id(),
                        "Task #" + t.taskId() + " (" + t.areaName() + ") assigned to " + w.id()
                                + " at " + w.host() + ":" + w.port());
                try {
                    AreaResult r = sendToWorker(w, t);
                    results.put(t.taskId(), r);
                    emit(lane, EventType.RESULT_RECEIVED, t, w.id(),
                            "Result of task #" + t.taskId() + " received from " + w.id() + " (" + r.status() + ")");
                    latch.countDown();
                    emit("Master", EventType.LATCH_COUNTDOWN, t, w.id(),
                            "CountDownLatch.countDown() -> " + latch.getCount() + " task(s) remaining");
                } catch (IOException | ClassNotFoundException e) {
                    emit(lane, EventType.WORKER_FAILED, t, w.id(),
                            w.id() + " failed (" + e.getMessage() + ") -> task #" + t.taskId() + " goes back to the queue");
                    queue.put(t);
                    return;   // this dispatcher stops: its worker is considered dead
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            alive.decrementAndGet();
        }
    }

    private AreaResult sendToWorker(WorkerEndpoint w, AreaTask task) throws IOException, ClassNotFoundException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(w.host(), w.port()), 3000);
            s.setSoTimeout(120_000);
            ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(s.getOutputStream()));
            out.writeObject(task);
            out.flush();
            ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(s.getInputStream()));
            while (true) {
                Object o = in.readObject();
                if (o instanceof ThreadEvent e) {
                    log.accept(e);                 // live progress streamed from the worker
                } else if (o instanceof AreaResult r) {
                    return r;
                }
            }
        }
    }

    private void emit(String source, EventType type, AreaTask t, String worker, String message) {
        log.accept(ThreadEvent.of(source, type, t.taskId(), t.areaName(), worker, message));
    }
}
