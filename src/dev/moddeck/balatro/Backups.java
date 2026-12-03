package dev.moddeck.balatro;

import android.content.Context;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Whole-Mods-folder backups.
 *
 * A backup is one zip in the app's own external files folder (no permission needed, and it
 * survives the game being reinstalled). Restoring writes every top-level folder back into
 * the Mods folder separately, so a pack of twelve mods comes back as twelve mods rather
 * than one mod named after the zip.
 *
 * Blocking: call from a worker thread.
 */
final class Backups {

    interface Listener {
        void say(String detail);

        boolean cancelled();
    }

    static final class Backup {
        final File file;
        final long size;
        final long when;

        Backup(File file) {
            this.file = file;
            this.size = file.length();
            this.when = file.lastModified();
        }

        String name() {
            return file.getName();
        }

        String meta() {
            return Downloads.size(size) + " · " + Versions.day(when);
        }
    }

    private Backups() {
    }

    static File folder(Context context) {
        File base = null;
        try {
            base = context.getExternalFilesDir("Backups");
        } catch (Exception error) {
            Logs.e("backups", "no external files folder", error);
        }
        if (base == null) base = new File(context.getFilesDir(), "Backups");
        if (!base.isDirectory() && !base.mkdirs()) {
            Logs.d("backups", "cannot create " + base.getAbsolutePath());
        }
        return base;
    }

    static List<Backup> list(Context context) {
        List<Backup> found = new ArrayList<Backup>();
        File[] files = folder(context).listFiles();
        if (files == null) return found;
        for (File file : files) {
            if (file.isFile() && file.getName().toLowerCase(Locale.US).endsWith(".zip")) {
                found.add(new Backup(file));
            }
        }
        Collections.sort(found, new Comparator<Backup>() {
            @Override
            public int compare(Backup left, Backup right) {
                return left.when == right.when ? 0 : (left.when > right.when ? -1 : 1);
            }
        });
        return found;
    }

    /** Zips every entry of Mods; returns the new file. */
    static Backup create(Context context, ModsTarget target, Listener listener) throws IOException {
        if (!target.ready()) {
            throw new IOException("The Mods folder is not writable, so there is nothing to read.\n\n"
                + target.label());
        }
        List<String> entries = target.contents();
        if (entries.isEmpty()) throw new IOException("The Mods folder is empty — nothing to back up");

        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File file = new File(folder(context), "Mods-" + stamp + ".zip");
        Set<String> used = new HashSet<String>();
        int files = 0;
        ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)));
        try {
            byte[] buffer = new byte[32768];
            for (String entry : entries) {
                if (listener != null && listener.cancelled()) throw new IOException("Cancelled");
                List<String> paths;
                try {
                    paths = target.paths(entry);
                } catch (IOException error) {
                    Logs.e("backups", "skipping " + entry, error);
                    continue;
                }
                for (String relative : paths) {
                    if (listener != null && listener.cancelled()) throw new IOException("Cancelled");
                    String name = relative.length() == 0 ? entry : entry + "/" + relative;
                    if (!used.add(name)) continue;
                    out.putNextEntry(new ZipEntry(name));
                    InputStream in = target.read(entry, relative);
                    try {
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                            if (listener != null && listener.cancelled()) throw new IOException("Cancelled");
                        }
                    } finally {
                        in.close();
                    }
                    out.closeEntry();
                    files++;
                    if (listener != null) listener.say(files + " files · " + entry);
                }
            }
            out.finish();
        } finally {
            out.close();
        }
        if (files == 0) {
            file.delete();
            throw new IOException("No mod files could be read");
        }
        Logs.d("backups", "backed up " + entries.size() + " entries / " + files + " files to " + file.getName()
            + " (" + file.length() + " bytes)");
        Backup backup = new Backup(file);
        return backup;
    }

    /** Writes every top-level folder of the zip back into Mods; returns the file count. */
    static int restore(Context context, ModsTarget target, File zipFile, Listener listener) throws IOException {
        if (!target.ready()) {
            throw new IOException("The Mods folder is not writable.\n\n" + target.label());
        }
        if (zipFile == null || !zipFile.isFile()) throw new IOException("That backup is gone");
        ZipFile zip = new ZipFile(zipFile);
        int files = 0;
        try {
            byte[] buffer = new byte[32768];
            Enumeration<? extends ZipEntry> all = zip.entries();
            while (all.hasMoreElements()) {
                if (listener != null && listener.cancelled()) throw new IOException("Cancelled");
                ZipEntry entry = all.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName() == null ? "" : entry.getName().replace('\\', '/');
                if (name.length() == 0 || name.startsWith("__MACOSX/") || name.contains("..")) continue;
                int slash = name.indexOf('/');
                String root;
                String relative;
                if (slash < 0) {
                    root = name;
                    relative = "";
                } else {
                    root = name.substring(0, slash);
                    relative = name.substring(slash + 1);
                }
                if (root.length() == 0) continue;

                InputStream in = zip.getInputStream(entry);
                try {
                    OutputStream out = target.openWrite(root, relative);
                    try {
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                            if (listener != null && listener.cancelled()) throw new IOException("Cancelled");
                        }
                        out.flush();
                    } finally {
                        out.close();
                    }
                } finally {
                    in.close();
                }
                files++;
                if (listener != null) listener.say(files + " files · " + root);
            }
        } finally {
            zip.close();
        }
        ModsTarget.invalidate();
        Logs.d("backups", "restored " + files + " files from " + zipFile.getName());
        return files;
    }

    static void delete(File file) {
        if (file != null && file.isFile() && file.delete()) {
            Logs.d("backups", "deleted " + file.getName());
        }
    }

    /** Reads a backup's text-free summary: how many top-level folders it holds. */
    static int folders(File file) {
        if (file == null || !file.isFile()) return 0;
        Set<String> roots = new HashSet<String>();
        try {
            ZipFile zip = new ZipFile(file);
            try {
                Enumeration<? extends ZipEntry> all = zip.entries();
                while (all.hasMoreElements()) {
                    String name = all.nextElement().getName();
                    if (name == null) continue;
                    int slash = name.indexOf('/');
                    if (slash > 0) roots.add(name.substring(0, slash));
                }
            } finally {
                zip.close();
            }
        } catch (Exception error) {
            Logs.e("backups", "cannot read " + file.getName(), error);
        }
        return roots.size();
    }

    /** Small helper used by the share button. */
    static byte[] bytes(File file, int max) throws IOException {
        InputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            int total = 0;
            while ((read = in.read(buffer)) != -1 && total < max) {
                out.write(buffer, 0, read);
                total += read;
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
