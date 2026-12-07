package com.mingyue.jing;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 活丢后台，结果回主线程。 */
public class Task {

    static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    static final Handler UI = new Handler(Looper.getMainLooper());

    public interface Work<T> {
        T run() throws Exception;
    }

    public interface Done<T> {
        void ok(T v);
    }

    public interface Fail {
        void fail(String msg);
    }

    public static <T> void go(final Work<T> work, final Done<T> done, final Fail fail) {
        POOL.execute(new Runnable() {
            public void run() {
                try {
                    final T v = work.run();
                    UI.post(new Runnable() {
                        public void run() {
                            if (done != null) done.ok(v);
                        }
                    });
                } catch (final Exception e) {
                    UI.post(new Runnable() {
                        public void run() {
                            String m = e.getMessage();
                            if (m == null || m.length() == 0) m = e.getClass().getSimpleName();
                            if (fail != null) fail.fail(m);
                        }
                    });
                }
            }
        });
    }

    public static void post(Runnable r) {
        UI.post(r);
    }
}
