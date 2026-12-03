package dev.moddeck.balatro;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The download queue.
 *
 * Installs used to run one modal spinner on the UI thread, so a slow zip looked like a frozen
 * app. Now every install is a task: two run at once, the rest wait in line, each reports real
 * byte and file progress, and the app stays responsive while they work.
 */
final class Downloads {

    static final int QUEUED = 0;
    static final int RESOLVING = 1;
    static final int DOWNLOADING = 2;
    static final int INSTALLING = 3;
    static final int DONE = 4;
    static final int FAILED = 5;
    static final int CANCELLED = 6;

    interface Listener {
        void downloadsChanged();
    }

    static final class Task {
        final int id;
        final Mod mod;
        final Update.Info update;
        /** A pinned version, or null to take whatever the source calls newest. */
        final Versions.Release release;
        /** A zip picked from the phone's storage, or null for a catalogue install. */
        final File archive;
        final String title;
        final String subtitle;

        volatile int state = QUEUED;
        volatile int percent;
        volatile long bytes;
        volatile long total;
        volatile String detail = "waiting its turn";
        volatile String message = "";
        volatile boolean cancelRequested;
        volatile File apkFile;
        volatile long startedAt;
        volatile long speed;

        Task(int id, Mod mod, Update.Info update) {
            this.id = id;
            this.mod = mod;
            this.update = update;
            this.release = null;
            this.archive = null;
            this.title = update != null ? "UPDATE " + update.version : mod.name;
            this.subtitle = update != null ? "in-app update" : skinSource(mod);
        }

        Task(int id, Mod mod, Versions.Release release) {
            this.id = id;
            this.mod = mod;
            this.update = null;
            this.release = release;
            this.archive = null;
            this.title = mod.name;
            this.subtitle = release != null ? release.label : skinSource(mod);
        }

        Task(int id, File archive, String label) {
            this.id = id;
            this.mod = null;
            this.update = null;
            this.release = null;
            this.archive = archive;
            this.title = label;
            this.subtitle = "from this phone";
        }

        private static String skinSource(Mod mod) {
            if (Mod.SOURCE_GITHUB.equals(mod.source)) return "GitHub";
            if (Mod.SOURCE_THUNDERSTORE.equals(mod.source)) return "Thunderstore";
            return "GameBanana";
        }

        boolean finished() {
            return state >= DONE;
        }

        boolean active() {
            return state == RESOLVING || state == DOWNLOADING || state == INSTALLING;
        }

        /** Seconds left on the current download, or -1 when it cannot be estimated. */
        long etaSeconds() {
            if (speed <= 0 || total <= 0 || bytes >= total) return -1;
            long left = (total - bytes) / speed;
            return left < 0 ? 0 : left;
        }

        String stateLabel() {
            switch (state) {
                case QUEUED:
                    return "QUEUED";
                case RESOLVING:
                    return "LOOKING UP";
                case DOWNLOADING:
                    return percent > 0 ? "DOWNLOADING " + percent + "%" : "DOWNLOADING";
                case INSTALLING:
                    return "INSTALLING " + percent + "%";
                case DONE:
                    return update != null ? "READY TO INSTALL" : "INSTALLED";
                case FAILED:
                    return "FAILED";
                default:
                    return "CANCELLED";
            }
        }
    }

    private static final int PARALLEL = 2;

    private static final List<Task> tasks = new ArrayList<Task>();
    private static final ArrayDeque<Task> queue = new ArrayDeque<Task>();
    private static final List<Listener> listeners = new ArrayList<Listener>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(PARALLEL);

    private static Context app;
    private static int active;
    private static int nextId = 1;

    private Downloads() {
    }

    static void init(Context context) {
        if (app == null) app = context.getApplicationContext();
    }

    static synchronized void listen(Listener listener) {
        if (listener != null && !listeners.contains(listener)) listeners.add(listener);
    }

    static synchronized void forget(Listener listener) {
        listeners.remove(listener);
    }

    // ------------------------------------------------------------- queue

    static Task enqueueMod(Mod mod) {
        return enqueueMod(mod, null);
    }

    /** Queues one specific version instead of whatever the source calls newest. */
    static Task enqueueMod(Mod mod, Versions.Release release) {
        Task task;
        synchronized (Downloads.class) {
            task = new Task(nextId++, mod, release);
            tasks.add(0, task);
            queue.addLast(task);
        }
        Logs.d("downloads", "queued " + mod.name
            + (release == null ? "" : " " + release.label) + " (" + mod.source + ")");
        pump();
        changed();
        return task;
    }

    /** Installs a zip the user picked from storage, through the same queue as the shop. */
    static Task enqueueArchive(File archive, String label) {
        Task task;
        synchronized (Downloads.class) {
            task = new Task(nextId++, archive, label == null || label.length() == 0 ? "picked.zip" : label);
            tasks.add(0, task);
            queue.addLast(task);
        }
        Logs.d("downloads", "queued local file " + label + " (" + archive.length() + " bytes)");
        pump();
        changed();
        return task;
    }

    static Task enqueueUpdate(Update.Info info) {
        Task task;
        synchronized (Downloads.class) {
            task = new Task(nextId++, null, info);
            tasks.add(0, task);
            queue.addLast(task);
        }
        Logs.d("downloads", "queued update " + info.version);
        pump();
        changed();
        return task;
    }

    static void cancel(Task task) {
        if (task == null) return;
        task.cancelRequested = true;
        Logs.d("downloads", "cancel task " + task.id + " " + task.title);
        synchronized (Downloads.class) {
            if (queue.remove(task)) {
                task.state = CANCELLED;
                task.detail = "cancelled";
            }
        }
        changed();
    }

    static void clearFinished() {
        synchronized (Downloads.class) {
            for (int i = tasks.size() - 1; i >= 0; i--) {
                if (tasks.get(i).finished()) tasks.remove(i);
            }
        }
        changed();
    }

    static synchronized List<Task> tasks() {
        return new ArrayList<Task>(tasks);
    }

    static synchronized int activeCount() {
        int count = 0;
        for (Task task : tasks) {
            if (task.active() || task.state == QUEUED) count++;
        }
        return count;
    }

    static synchronized int progressOfActive() {
        for (Task task : tasks) {
            if (task.active()) return task.percent;
        }
        return 0;
    }

    /** One, two or three workers, as chosen in SETUP. */
    private static int parallel() {
        return app == null ? PARALLEL : Prefs.parallel(app);
    }

    private static void pump() {
        while (true) {
            final Task task;
            synchronized (Downloads.class) {
                if (active >= parallel() || queue.isEmpty()) return;
                task = queue.pollFirst();
                active++;
            }
            POOL.execute(new Runnable() {
                @Override
                public void run() {
                    execute(task);
                }
            });
        }
    }

    // ------------------------------------------------------------- worker

    private static void execute(Task task) {
        long started = System.currentTimeMillis();
        try {
            if (task.update != null) runUpdate(task);
            else runMod(task);
            if (task.cancelRequested) {
                task.state = CANCELLED;
                task.detail = "cancelled";
            } else {
                task.state = DONE;
                task.percent = 100;
            }
        } catch (Exception error) {
            String reason = error.getMessage() == null ? error.toString() : error.getMessage();
            if (task.cancelRequested || "Cancelled".equals(reason)) {
                task.state = CANCELLED;
                task.detail = "cancelled";
                Logs.d("downloads", "task " + task.id + " cancelled");
            } else {
                task.state = FAILED;
                task.detail = reason;
                Logs.e("downloads", task.title + " failed", error);
            }
        } finally {
            Logs.d("downloads", "task " + task.id + " " + task.stateLabel() + " after "
                + (System.currentTimeMillis() - started) + "ms");
            synchronized (Downloads.class) {
                active--;
            }
            pump();
            changed();
        }
    }

    private static void runMod(Task task) throws Exception {
        if (task.archive != null) {
            installArchive(task);
            return;
        }
        Mod mod = task.mod;
        task.state = RESOLVING;
        task.detail = "looking up the download";
        changed();

        Sources.Download source;
        if (task.release != null) {
            String hint = mod.repo != null && mod.repo.indexOf('/') >= 0
                ? mod.repo.substring(mod.repo.indexOf('/') + 1) : mod.name;
            source = new Sources.Download(task.release.url, task.release.filename, hint, null);
            Logs.d("downloads", "pinned " + task.release.label + " for " + mod.name);
        } else if (Mod.SOURCE_GAMEBANANA.equals(mod.source)) {
            source = Sources.gameBananaDownload(mod.gbId);
        } else if (Mod.SOURCE_THUNDERSTORE.equals(mod.source)) {
            source = Sources.thunderstoreDownload(mod.repo, mod.version);
        } else {
            source = Sources.githubDownload(mod.repo);
        }
        if (source == null) throw new IOException("No download found for " + mod.name);
        Logs.d("downloads", "download " + source.url);

        task.state = DOWNLOADING;
        String version = task.release != null ? task.release.label
            : (mod.version == null || mod.version.length() == 0 ? "" : "v" + mod.version);
        task.detail = (version.length() > 0 ? version + " · " : "")
            + (source.filename == null ? "downloading" : source.filename);
        task.percent = 0;
        changed();
        // The archive goes to a temp file rather than memory: a 200 MB mod used to be held
        // twice (compressed and unpacked) and could run the app out of memory.
        File archive = new File(app.getCacheDir(), "mod-" + task.id + ".zip");
        try {
            Http.downloadTo(source.url, archive,
                "application/zip, application/octet-stream, */*", httpSink(task));
            if (!archive.isFile() || archive.length() < 64) throw new IOException("The download was empty");

            task.state = INSTALLING;
            task.percent = 0;
            task.detail = "unpacking";
            changed();
            Installer.Result result = Installer.install(ModsTarget.resolve(app), archive, source.folderHint,
                installSink(task));
            task.message = mod.name + " → Mods/" + result.folder;
            task.detail = result.files + (result.files == 1 ? " file written" : " files written");
            // The resolved URL is kept even for a "latest" install, so ROLLBACK has a way back.
            Installed.record(app, mod, task.release, result.folder, source.url);
            ModsTarget.invalidate();
            Logs.d("downloads", "installed " + mod.name + " → Mods/" + result.folder + " (" + result.files + " files)");
        } finally {
            archive.delete();
        }
    }

    /** Unpacks a zip that is already on the phone; no download, no lookup. */
    private static void installArchive(Task task) throws Exception {
        File archive = task.archive;
        if (!archive.isFile()) throw new IOException("That file is gone — pick it again");
        task.state = INSTALLING;
        task.percent = 0;
        task.detail = "unpacking " + archive.getName();
        changed();
        Installer.Result result = Installer.install(ModsTarget.resolve(app), archive, task.title,
            installSink(task));
        task.message = task.title + " → Mods/" + result.folder;
        task.detail = result.files + (result.files == 1 ? " file written" : " files written");
        Installed.recordArchive(app, task.title, result.folder);
        ModsTarget.invalidate();
        archive.delete();
        Logs.d("downloads", "installed local file " + task.title + " → Mods/" + result.folder
            + " (" + result.files + " files)");
    }

    private static void runUpdate(Task task) throws Exception {
        Update.Info info = task.update;
        File file = new File(ApkProvider.folder(app), "ModDeck-" + info.version + ".apk");
        task.state = DOWNLOADING;
        task.percent = 0;
        task.detail = file.getName();
        changed();
        Http.downloadTo(info.url, file,
            "application/vnd.android.package-archive, application/octet-stream, */*", httpSink(task));
        if (!file.isFile() || file.length() < 4096) throw new IOException("The update download was empty");
        task.apkFile = file;
        task.message = "Mod Deck " + info.version + " downloaded";
        task.detail = "tap INSTALL to apply it";
        Logs.d("downloads", "update " + info.version + " saved to " + file.getAbsolutePath()
            + " (" + file.length() + " bytes)");
    }

    // ------------------------------------------------------------ progress

    private static Http.Sink httpSink(final Task task) {
        return new Http.Sink() {
            @Override
            public void progress(long read, long total) {
                task.bytes = read;
                task.total = total;
                if (task.startedAt == 0) task.startedAt = System.currentTimeMillis();
                long elapsed = System.currentTimeMillis() - task.startedAt;
                if (elapsed > 700 && read > 0) task.speed = read * 1000L / elapsed;
                task.percent = total > 0 ? (int) Math.min(99, read * 100 / total) : 0;
                changed();
            }

            @Override
            public boolean cancelled() {
                return task.cancelRequested;
            }
        };
    }

    private static Installer.Sink installSink(final Task task) {
        return new Installer.Sink() {
            @Override
            public void progress(int percent, String detail) {
                task.percent = percent;
                task.detail = detail;
                changed();
            }

            @Override
            public boolean cancelled() {
                return task.cancelRequested;
            }
        };
    }

    private static void changed() {
        final List<Listener> copy;
        synchronized (Downloads.class) {
            if (listeners.isEmpty()) return;
            copy = new ArrayList<Listener>(listeners);
        }
        Work.ui(new Runnable() {
            @Override
            public void run() {
                for (Listener listener : copy) listener.downloadsChanged();
            }
        });
    }

    /** "42s", "3m 12s", "1h 4m" — for the time-left line in the queue. */
    static String time(long seconds) {
        if (seconds < 0) return "";
        if (seconds < 60) return seconds + "s";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + "m " + (seconds % 60) + "s";
        return (minutes / 60) + "h " + (minutes % 60) + "m";
    }

    static String size(long bytes) {
        if (bytes <= 0) return "0 B";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return (bytes / 1024) + " KB";
        return (bytes / (1024 * 1024)) + "." + ((bytes / 1024) % 1024 * 10 / 1024) + " MB";
    }
}
