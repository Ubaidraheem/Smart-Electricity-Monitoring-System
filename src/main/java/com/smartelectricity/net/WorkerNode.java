
package com.smartelectricity.net;

import com.smartelectricity.core.AreaAnalyzer;
import com.smartelectricity.model.*;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class WorkerNode implements Runnable {

    private final int port;
    private final int threads;
    private final String id;

    private volatile ServerSocket server;

    public WorkerNode(int port, int threads) {
        this.port = port;
        this.threads = threads;
        this.id = "W" + port;
    }

    public static void main(String[] args) {

        int port = args.length > 0
                ? Integer.parseInt(args[0]) : 5001;

        int threads = args.length > 1
                ? Integer.parseInt(args[1])
                : Runtime.getRuntime().availableProcessors();

        new WorkerNode(port, threads).run();
    }

    @Override
    public void run() {

        ExecutorService analysisPool =
                AreaAnalyzer.newPool(id, threads);

        ExecutorService connections =
                Executors.newCachedThreadPool(r -> {
                    Thread t = new Thread(r, id + "/conn");
                    t.setDaemon(true);
                    return t;
                });

        try (ServerSocket ss = new ServerSocket(port)) {

            server = ss;

            System.out.println(
                    id + " listening on port " + port
                            + " with " + threads + " analysis threads"
            );

            while (!ss.isClosed()) {

                Socket socket = ss.accept();

                connections.submit(
                        () -> handle(socket, analysisPool));
            }

        } catch (IOException e) {

            if (server == null || !server.isClosed()) {
                System.err.println(
                        id + " stopped: " + e.getMessage());
            }

        } finally {

            analysisPool.shutdownNow();
            connections.shutdownNow();
        }
    }

    public void stop() {

        try {
            if (server != null) {
                server.close();
            }
        } catch (IOException ignored) {
        }
    }

    private void handle(
            Socket socket,
            ExecutorService pool
    ) {

        try (socket) {

            ObjectInputStream in =
                    new ObjectInputStream(
                            new BufferedInputStream(
                                    socket.getInputStream()));

            Object request = in.readObject();

            ObjectOutputStream out =
                    new ObjectOutputStream(
                            new BufferedOutputStream(
                                    socket.getOutputStream()));

            out.flush();

            // HEALTH CHECK

            if ("PING".equals(request)) {

                out.writeObject("PONG");
                out.flush();

                return;
            }

            if (!(request instanceof AreaTask task)) {
                throw new IOException("Invalid worker request");
            }

            Consumer<ThreadEvent> emit = e -> {
                System.out.println(e);
                send(out, e);
            };

            emit.accept(ThreadEvent.of(
                    id,
                    EventType.WORKER_RECEIVED,
                    task.taskId(),
                    task.areaName(),
                    id,
                    "Task #" + task.taskId()
                            + " received (" + task.recordCount()
                            + " records) -> splitting into "
                            + threads + " chunks"
            ));

            AreaResult result =
                    AreaAnalyzer.analyze(
                            task, pool, threads, id, emit);

            emit.accept(ThreadEvent.of(
                    id,
                    EventType.RESULT_SENT,
                    task.taskId(),
                    task.areaName(),
                    id,
                    "Task #" + task.taskId()
                            + " result sent back to Master ("
                            + result.status() + ")"
            ));

            send(out, result);

        } catch (Exception e) {

            System.err.println(
                    id + " failed to handle a task: " + e);
        }
    }

    private static void send(
            ObjectOutputStream out,
            Object object
    ) {

        synchronized (out) {

            try {

                out.writeObject(object);
                out.reset();
                out.flush();

            } catch (IOException ignored) {
            }
        }
    }
}
