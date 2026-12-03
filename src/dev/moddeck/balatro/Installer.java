package dev.moddeck.balatro;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Unpacks a mod archive into the Mods folder. */
final class Installer {

    static final class Result {
        final String folder;
        final int files;

        Result(String folder, int files) {
            this.folder = folder;
            this.files = files;
        }
    }

    private Installer() {
    }

    static Result install(File modsDir, byte[] archive, String hint) throws IOException {
        if (!modsDir.exists() && !modsDir.mkdirs()) {
            throw new IOException("Could not create " + modsDir.getAbsolutePath());
        }

        Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
        Set<String> roots = new LinkedHashSet<String>();
        boolean singleRoot = true;

        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive));
        try {
            ZipEntry entry;
            byte[] buffer = new byte[16384];
            while ((entry = zip.getNextEntry()) != null) {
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
            }
        } finally {
            zip.close();
        }

        if (entries.isEmpty()) throw new IOException("That archive is empty");

        String root = singleRoot && roots.size() == 1 ? roots.iterator().next() : null;
        String folderName = sanitize(root != null ? root : hint);
        File target = new File(modsDir, folderName);
        if (!target.exists() && !target.mkdirs()) {
            throw new IOException("Could not create " + target.getAbsolutePath());
        }

        int written = 0;
        for (Map.Entry<String, byte[]> item : entries.entrySet()) {
            String path = item.getKey();
            if (root != null && path.startsWith(root + "/")) path = path.substring(root.length() + 1);
            if (path.length() == 0) continue;

            File out = new File(target, path);
            File parent = out.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) continue;
            FileOutputStream stream = new FileOutputStream(out);
            try {
                stream.write(item.getValue());
            } finally {
                stream.close();
            }
            written++;
        }

        if (written == 0) throw new IOException("Nothing could be written into " + target.getAbsolutePath());
        return new Result(folderName, written);
    }

    private static String sanitize(String name) {
        String clean = name == null ? "mod" : name;
        clean = clean.replaceAll("(?i)\\.zip$", "");
        clean = clean.replaceAll("[\\\\\\\\/:*?\\\"<>|]", "-");
        clean = clean.trim();
        if (clean.length() == 0) clean = "mod";
        if (clean.length() > 64) clean = clean.substring(0, 64);
        return clean;
    }
}
