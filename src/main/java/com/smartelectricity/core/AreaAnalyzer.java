package com.smartelectricity.core;

import com.smartelectricity.model.*;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The multithreaded heart of the project.
 *
 * One area's records are split into chunks. Each chunk is processed by a
 * thread of the supplied pool. Threads merge their partial results into a
 * shared accumulator using a synchronized method, and a CountDownLatch makes
 * the caller wait until every chunk is finished.
 *
 * The same code is used by the workers (parallel) and by the sequential
 * baseline (pool of 1 thread), so the comparison is fair.
 */
public final class AreaAnalyzer {

    private AreaAnalyzer() { }

    /** Creates a pool whose threads are named "prefix/T1", "prefix/T2", ... */
    public static ExecutorService newPool(String prefix, int threads) {
        AtomicInteger n = new AtomicInteger();
        return Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, prefix + "/T" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    public static AreaResult analyze(AreaTask task, ExecutorService pool, int chunks,
                                     String source, Consumer<ThreadEvent> log) throws InterruptedException {
        long start = System.nanoTime();
        int n = task.kwh().length;
        int parts = Math.max(1, Math.min(chunks, Math.max(n, 1)));
        int size = (n + parts - 1) / parts;

        Accumulator acc = new Accumulator();
        CountDownLatch latch = new CountDownLatch(parts);

        for (int p = 0; p < parts; p++) {
            final int part = p + 1;
            final int from = Math.min(n, p * size);
            final int to = Math.min(n, from + size);
            pool.submit(() -> {
                String me = Thread.currentThread().getName();
                try {
                    log.accept(event(me, EventType.THREAD_START, task, source,
                            "chunk " + part + "/" + parts + ": analysing records [" + from + " .. " + to + ")"));
                    if (task.demoDelayMs() > 0) Thread.sleep(task.demoDelayMs());   // slow-motion for the demo
                    Stats partial = processChunk(task, from, to);
                    acc.merge(partial);                                              // synchronized
                    log.accept(event(me, EventType.MERGE, task, source,
                            "chunk " + part + " merged into shared accumulator (synchronized)"));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                } finally {
                    log.accept(event(me, EventType.THREAD_DONE, task, source, "chunk " + part + " finished"));
                    latch.countDown();
                }
            });
        }
        latch.await();   // synchronization point: all chunks done

        double[] hourlyAvg = new double[24];
        int peakHour = 0;
        for (int h = 0; h < 24; h++) {
            hourlyAvg[h] = acc.hourCnt[h] == 0 ? 0 : acc.hourSum[h] / acc.hourCnt[h];
            if (hourlyAvg[h] > hourlyAvg[peakHour]) peakHour = h;
        }

        String status = acc.overload > 0 ? "OVERLOAD"
                : acc.max >= 0.9 * task.capacityKwh() ? "WARNING" : "NORMAL";

        if (acc.overload > 0) {
            log.accept(event(source, EventType.OVERLOAD_DETECTED, task, source,
                    String.format("%s: %,d readings above the %.0f kWh limit (max %.1f)",
                            task.areaName(), acc.overload, task.capacityKwh(), acc.max)));
        }

        long ms = (System.nanoTime() - start) / 1_000_000;
        return new AreaResult(task.taskId(), task.areaName(), task.areaType(), source, n,
                acc.total, n == 0 ? 0 : acc.total / n, Math.max(acc.max, 0), acc.maxTs, peakHour, hourlyAvg,
                task.capacityKwh(), acc.overload, acc.smoothedPeak, status, ms, parts);
    }

    /** Pure computation on records [from, to) - runs inside one pool thread. */
    private static Stats processChunk(AreaTask t, int from, int to) {
        Stats s = new Stats();
        double[] kwh = t.kwh();
        long[] ts = t.timestamps();
        for (int i = from; i < to; i++) {
            double v = kwh[i];
            s.total += v;
            if (v > s.max) { s.max = v; s.maxTs = ts[i]; }
            int hour = (int) ((ts[i] / 3_600_000L) % 24);
            s.hourSum[hour] += v;
            s.hourCnt[hour]++;
            if (v > t.capacityKwh()) s.overload++;
        }
        // Load-curve smoothing (exponential moving average), repeated workFactor times.
        // This is the CPU-heavy part that makes parallelism worthwhile.
        if (to > from) {
            for (int pass = 0; pass < t.workFactor(); pass++) {
                double ema = kwh[from];
                for (int i = from; i < to; i++) {
                    ema = 0.2 * kwh[i] + 0.8 * ema;
                    if (ema > s.smoothedPeak) s.smoothedPeak = ema;
                }
            }
        }
        return s;
    }

    private static ThreadEvent event(String src, EventType type, AreaTask t, String worker, String msg) {
        return ThreadEvent.of(src, type, t.taskId(), t.areaName(), worker, "Task #" + t.taskId() + " " + msg);
    }

    /** Plain partial result of one chunk. */
    private static class Stats {
        double total, max = -1, smoothedPeak;
        long maxTs;
        int overload;
        final double[] hourSum = new double[24];
        final int[] hourCnt = new int[24];
    }

    /** Shared result that all threads merge into. */
    private static final class Accumulator extends Stats {
        synchronized void merge(Stats p) {
            total += p.total;
            overload += p.overload;
            if (p.max > max) { max = p.max; maxTs = p.maxTs; }
            if (p.smoothedPeak > smoothedPeak) smoothedPeak = p.smoothedPeak;
            for (int h = 0; h < 24; h++) { hourSum[h] += p.hourSum[h]; hourCnt[h] += p.hourCnt[h]; }
        }
    }
}
