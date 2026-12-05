package com.smartelectricity.model;

import java.io.Serializable;

/**
 * A unit of work: all consumption records of ONE area.
 * Records are stored as parallel arrays (timestamp + kWh) so that sending
 * hundreds of thousands of them over a socket stays fast.
 */
public record AreaTask(int taskId, String areaName, String areaType, double capacityKwh,
                       long[] timestamps, double[] kwh,
                       int workFactor, int demoDelayMs) implements Serializable {

    public int recordCount() { return kwh.length; }
}
