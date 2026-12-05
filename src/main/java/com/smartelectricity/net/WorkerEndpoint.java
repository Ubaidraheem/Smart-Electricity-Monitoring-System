package com.smartelectricity.net;

import java.util.ArrayList;
import java.util.List;

/** Address of one worker node, e.g. localhost:5001. */
public record WorkerEndpoint(String host, int port) {

    public String id() { return "W" + port; }

    public boolean isLocal() { return host.equals("localhost") || host.equals("127.0.0.1"); }

    /** Parses "localhost:5001, 192.168.1.5:5002" */
    public static List<WorkerEndpoint> parseList(String text) {
        List<WorkerEndpoint> list = new ArrayList<>();
        for (String part : text.split(",")) {
            part = part.trim();
            if (part.isEmpty()) continue;
            String[] hp = part.split(":");
            list.add(new WorkerEndpoint(hp[0].trim(), Integer.parseInt(hp[1].trim())));
        }
        return list;
    }
}
