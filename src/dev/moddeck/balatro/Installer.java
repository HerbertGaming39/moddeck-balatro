package dev.moddeck.balatro;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Unpacks a mod archive into the Mods folder (plain path or granted system folder).
 *
 * The archive is read from a file one entry at a time and each entry streams straight into
 * the Mods folder, so a large mod is never held in memory (the old version read the whole
 * zip and then every unpacked file into byte arrays before writing anything).
 */
final class Installer {

    /** Called from the install worker; percent is 0–100 across reading and writing. */
    interface Sink {
        void progress(int percent, String detail);

        boolean cancelled();
    }

    static final class Result {
        final String folder;
        final int files;

        Result(String folder, int files) {
            this.folder = folder;
            this.files = files;
        }
    }

    private static final int READ_SHARE = 15;
    private static final int BUFFER = 32768;

    private Installer() {
    }

    static Result install(ModsTarget target, File archive, String hint, Sink sink) throws IOException {
        ZipFile zip = new ZipFile(archive);
        try {
            List<ZipEntry> entries = new ArrayList<ZipEntry>();
            Set<String> roots = new LinkedHashSet<String>();
            boolean singleRoot = true;

            if (sink != null) sink.progress(1, "reading the archive");
            Enumeration<? extends ZipEntry> all = zip.entries();
            while (all.hasMoreElements()) {
                ZipEntry entry = all.nextElement();
                String name = usable(entry);
                if (name == null) continue;
                entries.add(entry);
                int slash = name.indexOf('/');
                if (slash < 0) {
                    singleRoot = false;
                } else {
                    roots.add(name.substring(0, slash));
                    if (roots.size() > 1) singleRoot = false;
                }
            }
            if (entries.isEmpty()) throw new IOException("That archive is empty");

            String root = singleRoot && roots.size() == 1 ? roots.iterator().next() : null;
            String folderName = sanitize(root != null ? root : hint);

            int written = 0;
            int total = entries.size();
            byte[] buffer = new byte[BUFFER];
            for (ZipEntry entry : entries) {
                if (sink != null && sink.cancelled()) throw new IOException("Cancelled");
                String path = entry.getName().replace('\\', '/');
                if (root != null && path.startsWith(root + "/")) path = path.substring(root.length() + 1);
                if (path.length() == 0) continue;

                InputStream in = zip.getInputStream(entry);
                try {
                    OutputStream out = target.openWrite(folderName, path);
                    try {
                        int taken;
                        while ((taken = in.read(buffer)) != -1) {
                            out.write(buffer, 0, taken);
                            if (sink != null && sink.cancelled()) throw new IOException("Cancelled");
                        }
                        out.flush();
                    } finally {
                        out.close();
                    }
                } finally {
                    in.close();
                }

                written++;
                if (sink != null) {
                    int percent = READ_SHARE
                        + (int) ((long) (100 - READ_SHARE) * written / Math.max(1, total));
                    sink.progress(Math.min(99, percent), "writing " + written + "/" + total + " files");
                }
            }

            if (written == 0) {
                throw new IOException("Nothing could be written into " + target.label() + "\n\n"
                    + ModsTarget.guidance());
            }
            if (sink != null) sink.progress(100, "installed into Mods/" + folderName);
            return new Result(folderName, written);
        } finally {
            zip.close();
        }
    }

    /** The archive entry's normalised path, or null when it is a folder or junk we skip. */
    private static String usable(ZipEntry entry) {
        if (entry.isDirectory()) return null;
        String name = entry.getName();
        if (name == null) return null;
        name = name.replace('\\', '/');
        if (name.length() == 0 || name.endsWith("/") || name.charAt(0) == '/') return null;
        if (name.contains("..")) return null;
        if (name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) return null;
        if (name.startsWith(".git/") || name.contains("/.git/")) return null;
        return name;
    }

    private static String sanitize(String name) {
        String clean = name == null ? "mod" : name;
        clean = clean.replaceAll("(?i)\\.zip$", "");
        clean = clean.replaceAll("[\\\\/:*?\"<>|]", "-");
        clean = clean.trim();
        if (clean.length() == 0) clean = "mod";
        if (clean.length() > 64) clean = clean.substring(0, 64);
        return clean;
    }
}
