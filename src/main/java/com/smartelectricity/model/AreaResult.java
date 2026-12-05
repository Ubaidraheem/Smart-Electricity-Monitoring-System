package com.smartelectricity.model;

import java.io.Serializable;

/** What a worker sends back to the Master after analysing one area. */
public record AreaResult(int taskId, String areaName, String areaType, String processedBy,
                         int records, double totalKwh, double avgKwh, double maxKwh,
                         long maxTimestamp, int peakHour, double[] hourlyAvg,
                         double capacityKwh, int overloadCount, double smoothedPeak,
                         String status, long processingMs, int chunks) implements Serializable {
}
