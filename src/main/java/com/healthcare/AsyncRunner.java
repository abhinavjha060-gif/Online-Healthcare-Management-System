package com.healthcare;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.concurrent.Task;
import javafx.scene.Node;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public final class AsyncRunner {
    private static final int THREADS = 4;
    private static final AtomicInteger THREAD_NUMBER = new AtomicInteger(1);

    private static final ExecutorService POOL = Executors.newFixedThreadPool(THREADS, runnable -> {
        Thread t = new Thread(runnable, "healthcare-async-" + THREAD_NUMBER.getAndIncrement());
        t.setDaemon(true);
        return t;
    });

    private static final ReadOnlyBooleanWrapper BUSY = new ReadOnlyBooleanWrapper(false);
    private static int running = 0;

    private AsyncRunner() { }

    @FunctionalInterface
    public interface Job {
        //the work a background job has to do
        void run() throws Exception;
    }

    //runs work on a background thread and calls back on the UI thread with the result
    public static <T> Task<T> run(Callable<T> work, Consumer<T> onSuccess,
                                  Consumer<Throwable> onError, Node... disable) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };

        boolean[] wasDisabled = new boolean[disable.length];
        Runnable begin = () -> {
            for (int i = 0; i < disable.length; i++) {
                wasDisabled[i] = disable[i].isDisable();
                disable[i].setDisable(true);
            }
            running++;
            BUSY.set(true);
        };
        Runnable end = () -> {
            for (int i = 0; i < disable.length; i++) {
                disable[i].setDisable(wasDisabled[i]);
            }
            running--;
            BUSY.set(running > 0);
        };

        task.setOnSucceeded(e -> {
            end.run();
            if (onSuccess != null) {
                onSuccess.accept(task.getValue());
            }
        });
        task.setOnFailed(e -> {
            end.run();
            Throwable error = task.getException();
            if (onError != null) {
                onError.accept(error);
            } else if (error != null) {
                System.err.println("[Async] " + error.getClass().getSimpleName() + ": " + error.getMessage());
            }
        });
        task.setOnCancelled(e -> end.run());

        if (Platform.isFxApplicationThread()) {
            begin.run();
            POOL.execute(task);
        } else {
            Platform.runLater(() -> {
                begin.run();
                POOL.execute(task);
            });
        }
        return task;
    }

    //runs a job with no result on a background thread
    public static Task<Void> runJob(Job job, Runnable onSuccess,
                                 Consumer<Throwable> onError, Node... disable) {
        return run(() -> {
            job.run();
            return null;
        }, ignored -> {
            if (onSuccess != null) {
                onSuccess.run();
            }
        }, onError, disable);
    }

    public static ReadOnlyBooleanProperty busyProperty() {
        return BUSY.getReadOnlyProperty();
    }

    //stops the background thread pool when the app closes
    public static void shutdown() {
        POOL.shutdownNow();
    }
}
