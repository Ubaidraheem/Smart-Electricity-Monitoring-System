package com.smartelectricity;

import com.smartelectricity.core.DataGenerator;
import com.smartelectricity.core.SequentialProcessor;
import com.smartelectricity.model.*;
import com.smartelectricity.net.MasterNode;
import com.smartelectricity.net.WorkerEndpoint;
import com.smartelectricity.net.WorkerNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Headless demo (no JavaFX needed) - good for checking that the PDC core works.
 *   java -cp target/classes com.smartelectricity.ConsoleDemo [recordsPerArea] [workFactor] [threadsPerWorker] [verbose]
 */
public final class ConsoleDemo {

    public static void main(String[] args) throws Exception {
        int records = args.length > 0 ? Integer.parseInt(args[0]) : 50_000;
        int workFactor = args.length > 1 ? Integer.parseInt(args[1]) : 1000;
        int threads = args.length > 2 ? Integer.parseInt(args[2]) : 4;
        boolean verbose = args.length > 3 && args[3].equals("verbose");

        List<WorkerEndpoint> endpoints = List.of(
                new WorkerEndpoint("localhost", 5101),
                new WorkerEndpoint("localhost", 5102),
                new WorkerEndpoint("localhost", 5103));
        for (WorkerEndpoint e : endpoints) {
            Thread t = new Thread(new WorkerNode(e.port(), threads), "worker-" + e.port());
            t.setDaemon(true);
            t.start();
        }
        Thread.sleep(500);

        List<ThreadEvent> events = new ArrayList<>();
        Consumer<ThreadEvent> log = e -> {
            synchronized (events) { events.add(e); }
            if (verbose) System.out.println(e);
        };

        System.out.println("Generating data: 8 areas x " + records + " records ...");
        List<AreaTask> tasks = DataGenerator.generate(records, workFactor, 0);

        RunReport seq = new SequentialProcessor(log).run(tasks);
        RunReport par = new MasterNode(endpoints, log).run(tasks);

        System.out.printf("%n%-20s %-12s %12s %10s %6s %10s %-9s %-8s%n",
                "Area", "Type", "Total kWh", "Max kWh", "Peak h", "Overloads", "Status", "Worker");
        for (AreaResult r : par.results()) {
            System.out.printf("%-20s %-12s %12.0f %10.1f %6d %10d %-9s %-8s%n", r.areaName(), r.areaType(),
                    r.totalKwh(), r.maxKwh(), r.peakHour(), r.overloadCount(), r.status(), r.processedBy());
        }
        boolean same = true;
        for (int i = 0; i < seq.results().size(); i++) {
            AreaResult a = seq.results().get(i), b = par.results().get(i);
            if (Math.abs(a.totalKwh() - b.totalKwh()) > 1e-6 || a.overloadCount() != b.overloadCount()
                    || a.peakHour() != b.peakHour()) same = false;
        }
        System.out.println("\nSequential and parallel results identical: " + same);
        System.out.printf("Sequential: %d ms | Parallel (%d workers x %d threads): %d ms | Speedup: %.2fx%n",
                seq.elapsedMs(), par.workers(), threads, par.elapsedMs(), (double) seq.elapsedMs() / par.elapsedMs());
        System.out.println("Events captured for the live view: " + events.size());
    }
}
