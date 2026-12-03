package dev.moddeck.balatro;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds the game's own logs so they can be read inside Mod Deck.
 *
 * Balatro's Android builds keep their working files in Android/data/<package>/files: the
 * Lovely loader writes a log there, SMODS and the game write their own, and saves sit beside
 * them. Mods are skipped (a mod's config.txt is not a log). When direct file access is
 * blocked on Android 11+, the folder the user granted through the system picker is scanned
 * through SAF instead.
 *
 * Blocking: call from a worker thread.
 */
final class GameLogs {

    static final class LogFile {
        final File file;
        final Uri uri;
        final String name;
        final String where;
        final long size;
        final long modified;

        LogFile(File file, Uri uri, String name, String where, long size, long modified) {
            this.file = file;
            this.uri = uri;
            this.name = name;
            this.where = where;
            this.size = size;
            this.modified = modified;
        }

        boolean saf() {
            return file == null;
        }

        String reading() {
            return file != null ? file.getAbsolutePath() : ("granted folder · " + where);
        }

        String meta() {
            StringBuilder text = new StringBuilder();
            if (size > 0) text.append(Downloads.size(size));
            if (modified > 0) {
                if (text.length() > 0) text.append(" · ");
                text.append(Versions.day(modified));
            }
            if (text.length() == 0) text.append(saf() ? "granted folder" : "log");
            return text.toString();
        }
    }

    private static final int MAX_DEPTH = 3;
    private static final int MAX_FOUND = 40;
    private static final Set<String> SKIP = new HashSet<String>();

    static {
        SKIP.add("mods");
        SKIP.add("aset");
        SKIP.add("lib");
        SKIP.add("cache");
        SKIP.add("code_cache");
        SKIP.add("shared_prefs");
        SKIP.add("databases");
        SKIP.add("no_backup");
    }

    private GameLogs() {
    }

    /** Blocking: every log file it can reach, newest first. */
    static List<LogFile> find(Context context) {
        List<LogFile> found = new ArrayList<LogFile>();
        File data = new File(ModsFolder.storageRoot(), "Android/data");
        for (String pkg : ModsFolder.packages()) {
            collect(new File(new File(data, pkg), "files"), "", 0, found);
        }
        try {
            Uri tree = Storage.tree(context);
            if (tree != null) {
                String label = Storage.label(tree);
                collectSaf(context, tree, Storage.document(context, tree), label, 0, found);
            }
        } catch (Exception error) {
            Logs.d("gamelog", "granted folder scan failed · " + error);
        }

        Collections.sort(found, new Comparator<LogFile>() {
            @Override
            public int compare(LogFile left, LogFile right) {
                if (left.modified == right.modified) return left.name.compareToIgnoreCase(right.name);
                return left.modified > right.modified ? -1 : 1;
            }
        });
        Logs.d("gamelog", "found " + found.size() + " game log file(s)");
        return found;
    }

    private static void collect(File dir, String prefix, int depth, List<LogFile> into) {
        if (dir == null || depth > MAX_DEPTH || into.size() >= MAX_FOUND) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            String name = file.getName();
            if (name.startsWith(".")) continue;
            if (file.isDirectory()) {
                if (SKIP.contains(name.toLowerCase(Locale.US))) continue;
                collect(file, prefix.length() == 0 ? name : prefix + "/" + name, depth + 1, into);
                continue;
            }
            if (!interesting(name)) continue;
            if (into.size() >= MAX_FOUND) return;
            into.add(new LogFile(file, null, name, prefix, file.length(), file.lastModified()));
        }
    }

    private static void collectSaf(Context context, Uri tree, Uri parent, String where, int depth,
                                   List<LogFile> into) {
        if (depth > 2 || into.size() >= MAX_FOUND) return;
        for (Storage.Entry entry : Storage.entries(context, tree, parent)) {
            if (entry.name.startsWith(".")) continue;
            if (entry.dir) {
                if (SKIP.contains(entry.name.toLowerCase(Locale.US))) continue;
                collectSaf(context, tree, entry.uri, where + "/" + entry.name, depth + 1, into);
                continue;
            }
            if (!interesting(entry.name)) continue;
            if (into.size() >= MAX_FOUND) return;
            // Do not list a file twice when the path is also directly readable.
            boolean duplicate = false;
            for (LogFile known : into) {
                if (known.name.equals(entry.name) && known.saf()) {
                    duplicate = true;
                    break;
                }
            }
            if (duplicate) continue;
            into.add(new LogFile(null, entry.uri, entry.name, where, 0, 0));
        }
    }

    /** A log or a crash text: *.log, or a *.txt whose name says what it is. */
    private static boolean interesting(String name) {
        String lower = name.toLowerCase(Locale.US);
        if (lower.endsWith(".log")) return true;
        if (!lower.endsWith(".txt")) return false;
        return lower.contains("log") || lower.contains("crash") || lower.contains("error")
            || lower.contains("lovely") || lower.contains("smods") || lower.contains("output");
    }

    /** Blocking: the last maxChars characters of a file, without loading the whole thing. */
    private static String tail(File file, int maxChars) throws IOException {
        RandomAccessFile raf = new RandomAccessFile(file, "r");
        try {
            long length = raf.length();
            long start = Math.max(0, length - maxChars * 2L);
            raf.seek(start);
            int size = (int) Math.min(Integer.MAX_VALUE, length - start);
            byte[] data = new byte[size];
            raf.readFully(data);
            String text = new String(data, "UTF-8");
            if (start > 0) {
                int newline = text.indexOf('\n');
                if (newline > 0) text = text.substring(newline + 1);
                text = "…" + text;
            }
            return text.length() > maxChars ? text.substring(text.length() - maxChars) : text;
        } finally {
            raf.close();
        }
    }

    /** Blocking: the file's text, cut to maxChars. */
    static String read(Context context, LogFile log, int maxChars) {
        if (log == null) return "";
        try {
            // Game logs grow for the whole session: the interesting part is the end, not the start.
            if (log.file != null) return tail(log.file, maxChars);
            InputStream in = Storage.openRead(context, log.uri);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    if (out.size() > maxChars * 3) break;
                }
                String text = new String(out.toByteArray(), "UTF-8");
                return text.length() > maxChars ? "…" + text.substring(text.length() - maxChars) : text;
            } finally {
                in.close();
            }
        } catch (Exception error) {
            Logs.e("gamelog", "cannot read " + log.name, error);
            return "(could not read " + log.name + ": " + error + ")";
        }
    }
}
