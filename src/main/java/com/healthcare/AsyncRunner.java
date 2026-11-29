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

/**
 * Runs database work off the JavaFX Application Thread.
 * <ul>
 *   <li>a daemon pool of 4 threads (it never keeps the JVM alive)</li>
 *   <li>each job is a JavaFX {@link Task}; its callbacks run on the FX thread, so the
 *       screens only touch the UI inside {@code onSuccess} / {@code onError}</li>
 *   <li>the given nodes (buttons) are disabled while the job runs and restored afterwards</li>
 *   <li>{@link #busyProperty()} is true while any job runs - BaseView shows a spinner for it</li>
 * </ul>
 * Why Task and not Platform.runLater: runLater only hops back to the UI thread, it does not
 * run anything in the background; Task gives a background call plus succeeded/failed
 * callbacks on the UI thread, cancellation and progress.
 */
public final class AsyncRunner {

    private static final int THREADS = 4;
    private static final AtomicInteger THREAD_NUMBER = new AtomicInteger(1);

    private static final ExecutorService POOL = Executors.newFixedThreadPool(THREADS, runnable -> {
        Thread t = new Thread(runnable, "healthcare-async-" + THREAD_NUMBER.getAndIncrement());
        t.setDaemon(true);
        return t;
    });

    /** Only read and written on the FX thread. */
    private static final ReadOnlyBooleanWrapper BUSY = new ReadOnlyBooleanWrapper(false);
    private static int running = 0;

    private AsyncRunner() { }

    /** A background job with no result. */
    @FunctionalInterface
    public interface Job {
        void run() throws Exception;
    }

    /**
     * @param work      runs on a pool thread - database / service calls only, never UI code
     * @param onSuccess runs on the FX thread with the result (may be null)
     * @param onError   runs on the FX thread when the work threw (may be null = print only)
     * @param disable   nodes disabled while the work runs
     */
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

    /** Convenience for jobs without a result (a separate name avoids ambiguous lambdas). */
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

    /** Called from Main.stop(): lets running jobs finish their statement, accepts nothing new. */
    public static void shutdown() {
        POOL.shutdownNow();
    }
}
