package com.smartelectricity.core;

import com.smartelectricity.model.AreaTask;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Step 1 of the workflow: simulated electricity consumption for several areas. */
public final class DataGenerator {

    private record Spec(String name, String type, double baseKwh, double capacityFactor) { }

    // capacityFactor decides how tight the limit is -> some areas overload, some warn, some stay normal
    private static final List<Spec> SPECS = List.of(
            new Spec("Residential-North", "Residential", 40, 1.08),
            new Spec("Commercial-Central", "Commercial", 100, 1.28),
            new Spec("Industrial-West", "Industrial", 220, 1.12),
            new Spec("Residential-South", "Residential", 45, 1.45),
            new Spec("Commercial-East", "Commercial", 110, 1.30),
            new Spec("Industrial-Port", "Industrial", 260, 1.50),
            new Spec("Residential-East", "Residential", 50, 1.15),
            new Spec("Industrial-North", "Industrial", 240, 1.40));

    private DataGenerator() { }

    public static List<AreaTask> generate(int recordsPerArea, int workFactor, int demoDelayMs) {
        long start = Instant.parse("2026-11-01T00:00:00Z").toEpochMilli();
        List<AreaTask> tasks = new ArrayList<>();
        for (int a = 0; a < SPECS.size(); a++) {
            Spec s = SPECS.get(a);
            Random rnd = new Random(42L + a);
            long[] ts = new long[recordsPerArea];
            double[] kwh = new double[recordsPerArea];
            for (int i = 0; i < recordsPerArea; i++) {
                ts[i] = start + i * 60_000L;                       // one reading per minute
                int hour = (int) ((ts[i] / 3_600_000L) % 24);
                double v = s.baseKwh() * profile(s.type(), hour) * (1 + 0.05 * rnd.nextGaussian());
                kwh[i] = Math.max(0, v);
            }
            tasks.add(new AreaTask(a + 1, s.name(), s.type(), s.baseKwh() * s.capacityFactor(),
                    ts, kwh, workFactor, demoDelayMs));
        }
        return tasks;
    }

    /** Daily demand shape per area type (1.0 = peak). */
    private static double profile(String type, int h) {
        return switch (type) {
            case "Residential" -> (h >= 18 && h <= 22) ? 1.0 : (h >= 6 && h <= 9) ? 0.65 : (h >= 10 && h <= 17) ? 0.45 : 0.3;
            case "Commercial" -> (h >= 9 && h <= 17) ? 1.0 : ((h >= 7 && h <= 8) || (h >= 18 && h <= 20)) ? 0.6 : 0.3;
            default -> (h >= 6 && h <= 22) ? 1.0 : 0.8;   // Industrial
        };
    }
}
