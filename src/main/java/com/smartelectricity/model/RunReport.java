package com.smartelectricity.model;

import java.util.List;

/** Summary of one complete run (sequential or distributed). */
public record RunReport(String mode, List<AreaResult> results, long elapsedMs,
                        int workers, long totalRecords) {
}
