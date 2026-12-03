package dev.moddeck.balatro;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One worker pool and the main thread for the whole app. */
final class Work {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Work() {
    }

    static void io(Runnable task) {
        POOL.execute(task);
    }

    static void ui(Runnable task) {
        UI.post(task);
    }

    static void ui(Runnable task, long delayMs) {
        UI.postDelayed(task, delayMs);
    }

    static void cancel(Runnable task) {
        UI.removeCallbacks(task);
    }
}
