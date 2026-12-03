package dev.moddeck.balatro;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Unpacks a mod archive into the Mods folder (plain path or granted system folder). */
final class Installer {

    /** Called from the install worker; percent is 0–100 across unzip and write. */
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

    private static final int UNZIP_SHARE = 30;

    private Installer() {
    }

    static Result install(ModsTarget target, byte[] archive, String hint) throws IOException {
        return install(target, archive, hint, null);
    }

    static Result install(ModsTarget target, byte[] archive, String hint, Sink sink) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
        Set<String> roots = new LinkedHashSet<String>();
        boolean singleRoot = true;

        if (sink != null) sink.progress(1, "unpacking");
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive));
        try {
            ZipEntry entry;
            byte[] buffer = new byte[16384];
            int seen = 0;
            while ((entry = zip.getNextEntry()) != null) {
                if (sink != null && sink.cancelled()) throw new IOException("Cancelled");
                String name = entry.getName().replace('\\', '/');
                if (entry.isDirectory() || name.endsWith("/")) continue;
                if (name.startsWith("__MACOSX/") || name.endsWith(".DS_Store") || name.contains("/.git/")) continue;
                if (name.contains("..")) continue;

                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int read;
                while ((read = zip.read(buffer)) != -1) out.write(buffer, 0, read);
                entries.put(name, out.toByteArray());

                int slash = name.indexOf('/');
                if (slash < 0) {
                    singleRoot = false;
                } else {
                    roots.add(name.substring(0, slash));
                }
                if (roots.size() > 1) singleRoot = false;
                if (sink != null) {
                    seen++;
                    if (seen % 8 == 0) {
                        sink.progress(1 + Math.min(UNZIP_SHARE - 2, seen / 4), "unpacking " + seen + " files");
                    }
                }
            }
        } finally {
            zip.close();
        }

        if (entries.isEmpty()) throw new IOException("That archive is empty");

        String root = singleRoot && roots.size() == 1 ? roots.iterator().next() : null;
        String folderName = sanitize(root != null ? root : hint);

        Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
        for (Map.Entry<String, byte[]> item : entries.entrySet()) {
            String path = item.getKey();
            if (root != null && path.startsWith(root + "/")) path = path.substring(root.length() + 1);
            if (path.length() == 0) continue;
            files.put(path, item.getValue());
        }
        if (files.isEmpty()) throw new IOException("That archive has no files to install");

        if (sink != null) sink.progress(UNZIP_SHARE, "writing " + files.size() + " files");
        ModsTarget.Progress writer = null;
        if (sink != null) {
            writer = new ModsTarget.Progress() {
                @Override
                public void file(int done, int total) {
                    int percent = UNZIP_SHARE + (int) ((long) (100 - UNZIP_SHARE) * done / Math.max(1, total));
                    sink.progress(percent, "writing " + done + "/" + total + " files");
                }

                @Override
                public boolean cancelled() {
                    return sink.cancelled();
                }
            };
        }

        int written = target.write(folderName, files, writer);
        if (written == 0) {
            throw new IOException("Nothing could be written into " + target.label() + "\n\n"
                + ModsTarget.guidance());
        }
        if (sink != null) sink.progress(100, "installed into Mods/" + folderName);
        return new Result(folderName, written);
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
