package dev.moddeck.balatro;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Rolling on-device log plus uncaught-exception capture.
 * Everything the app does (launch, navigation, every HTTP call, installs, errors) lands in
 * files/logs/moddeck.log; crashes are copied to files/logs/crash-*.txt before the process dies.
 */
final class Logs {

    private static final int MAX_BYTES = 192 * 1024;
    private static final int MAX_CRASH_FILES = 8;
    private static final Object LOCK = new Object();
    private static final SimpleDateFormat STAMP = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
    private static final SimpleDateFormat FILE_STAMP = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);

    private static File folder;
    private static File active;

    private Logs() {
    }

    static void init(Context context) {
        File base = new File(context.getFilesDir(), "logs");
        if (!base.isDirectory()) base.mkdirs();
        folder = base;
        active = new File(base, "moddeck.log");
        Thread.setDefaultUncaughtExceptionHandler(new Crash(context));
        d("app", "logger ready · " + active.getAbsolutePath());
    }

    static File folder() {
        return folder;
    }

    static File file() {
        return active;
    }

    static void d(String tag, String message) {
        write("D", tag, message);
    }

    static void e(String tag, String message, Throwable error) {
        write("E", tag, message + (error == null ? "" : " · " + error.getClass().getSimpleName()
            + (error.getMessage() == null ? "" : ": " + error.getMessage())));
        if (error != null) write("E", tag, stack(error));
    }

    static String stack(Throwable error) {
        if (error == null) return "";
        StringWriter buffer = new StringWriter();
        error.printStackTrace(new PrintWriter(buffer));
        return buffer.toString();
    }

    private static void write(String level, String tag, String message) {
        if (active == null) return;
        synchronized (LOCK) {
            try {
                if (active.length() > MAX_BYTES) {
                    File old = new File(folder, "moddeck.1.log");
                    if (old.exists()) old.delete();
                    active.renameTo(old);
                    active = new File(folder, "moddeck.log");
                }
                String line = STAMP.format(new Date()) + " " + level + "/" + tag + " " + message + "\n";
                FileOutputStream stream = new FileOutputStream(active, true);
                try {
                    stream.write(line.getBytes("UTF-8"));
                } finally {
                    stream.close();
                }
            } catch (Exception ignored) {
                // logging must never break the app
            }
        }
    }

    static String tail(int maxChars) {
        File source = active != null && active.exists() ? active : null;
        File previous = folder == null ? null : new File(folder, "moddeck.1.log");
        if (source == null && previous != null && previous.exists()) source = previous;
        if (source == null) return "(no log yet)";
        try {
            FileInputStream stream = new FileInputStream(source);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) != -1) out.write(buffer, 0, read);
                String text = new String(out.toByteArray(), "UTF-8");
                if (text.length() > maxChars) {
                    text = "…" + text.substring(text.length() - maxChars);
                }
                return text.trim().length() == 0 ? "(empty log)" : text;
            } finally {
                stream.close();
            }
        } catch (Exception error) {
            return "(could not read the log: " + error + ")";
        }
    }

    static void clear() {
        synchronized (LOCK) {
            if (active != null) active.delete();
            if (folder != null) {
                File old = new File(folder, "moddeck.1.log");
                if (old.exists()) old.delete();
            }
        }
        d("app", "log cleared by user");
    }

    /** Crash files, oldest first. */
    static File[] crashes() {
        List<File> found = new ArrayList<File>();
        File[] files = folder == null ? null : folder.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.getName().startsWith("crash-") && file.getName().endsWith(".txt")) found.add(file);
            }
        }
        File[] result = found.toArray(new File[0]);
        Arrays.sort(result, new Comparator<File>() {
            @Override
            public int compare(File left, File right) {
                return left.getName().compareTo(right.getName());
            }
        });
        return result;
    }

    static void writeCrash(Context context, Throwable error) {
        synchronized (LOCK) {
            try {
                if (folder == null) folder = new File(context.getFilesDir(), "logs");
                if (!folder.isDirectory()) folder.mkdirs();
                File target = new File(folder, "crash-" + FILE_STAMP.format(new Date()) + ".txt");
                StringBuilder body = new StringBuilder();
                body.append("Mod Deck crash report\n");
                body.append("When: ").append(new Date().toString()).append("\n\n");
                body.append("App: ").append(Device.appVersion(context)).append("\n");
                body.append("Device: ").append(Device.summary(context)).append("\n\n");
                body.append("Exception:\n").append(stack(error)).append("\n\n");
                body.append("Device details:\n").append(Device.full(context)).append("\n\n");
                body.append("Recent log:\n").append(Logs.tail(24000)).append("\n");
                FileOutputStream stream = new FileOutputStream(target);
                try {
                    stream.write(body.toString().getBytes("UTF-8"));
                } finally {
                    stream.close();
                }
                // keep the folder small
                File[] files = crashes();
                if (files.length > MAX_CRASH_FILES) {
                    for (int i = 0; i < files.length - MAX_CRASH_FILES; i++) files[i].delete();
                }
            } catch (Exception ignored) {
                // nothing else we can do while the process is dying
            }
        }
    }

    static String read(File file, int maxChars) {
        if (file == null || !file.exists()) return "";
        try {
            FileInputStream stream = new FileInputStream(file);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = stream.read(buffer)) != -1) out.write(buffer, 0, read);
                String text = new String(out.toByteArray(), "UTF-8");
                return text.length() > maxChars ? text.substring(0, maxChars) + "\n…(cut)" : text;
            } finally {
                stream.close();
            }
        } catch (Exception error) {
            return "(could not read " + file.getName() + ": " + error + ")";
        }
    }

    private static final class Crash implements Thread.UncaughtExceptionHandler {

        private final Thread.UncaughtExceptionHandler previous;
        private final Context context;

        Crash(Context context) {
            this.previous = Thread.getDefaultUncaughtExceptionHandler();
            this.context = context.getApplicationContext();
        }

        @Override
        public void uncaughtException(Thread thread, Throwable error) {
            try {
                write("E", "crash", "uncaught on " + thread.getName());
                write("E", "crash", stack(error));
                writeCrash(context, error);
            } catch (Throwable ignored) {
                // fall through to the platform handler regardless
            }
            if (previous != null) previous.uncaughtException(thread, error);
        }
    }
}
