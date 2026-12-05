package com.smartelectricity.model;

import java.io.Serializable;

/**
 * One line of the "what is the system doing right now" log.
 * Workers stream these to the Master over the socket while they work,
 * so the UI can show thread activity live.
 */
public record ThreadEvent(long timeMs, String source, EventType type,
                          int taskId, String area, String worker, String message)
        implements Serializable {

    public static ThreadEvent of(String source, EventType type, int taskId,
                                 String area, String worker, String message) {
        return new ThreadEvent(System.currentTimeMillis(), source, type, taskId, area, worker, message);
    }

    @Override
    public String toString() {
        return String.format("[%tT.%<tL] %-14s %-17s %s", timeMs, source, type, message);
    }
}
