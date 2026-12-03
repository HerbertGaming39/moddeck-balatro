package dev.moddeck.balatro;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where mods are written.
 *
 * Either a plain folder path (Android 10 and older, or a folder this app can really write),
 * or a folder the user granted through the system picker. The granted-folder mode is the only
 * one that can write into Android/data/… on Android 11+.
 */
final class ModsTarget {

    private final Context context;
    private final File dir;
    private final Uri tree;
    private Uri modsFolder;

    private ModsTarget(Context context, File dir, Uri tree) {
        this.context = context;
        this.dir = dir;
        this.tree = tree;
    }

    private static ModsTarget cached;

    /**
     * Cached on purpose: resolving a path and listing an Android/data folder are slow on
     * Android 11+, and pages ask for the target on every redraw. Call invalidate() when the
     * folder, the grant or the Mods folder contents change.
     */
    static synchronized ModsTarget resolve(Context context) {
        if (cached != null) return cached;
        Uri tree = Storage.tree(context);
        cached = tree != null ? new ModsTarget(context, null, tree) : new ModsTarget(context, ModsFolder.resolve(context), null);
        return cached;
    }

    static synchronized void invalidate() {
        cached = null;
    }

    boolean isTree() {
        return tree != null;
    }

    /** The plain path, or null in granted-folder mode. */
    File path() {
        return dir;
    }

    /** Human readable location, always ending at the Mods folder. */
    String label() {
        if (dir != null) return dir.getAbsolutePath();
        String base = Storage.label(tree);
        if (base.endsWith("/Mods")) return base;
        if (base.endsWith("/ASET")) return base + "/Mods";
        return base + "/ASET/Mods";
    }

    String mode() {
        return isTree() ? "system folder grant" : "direct path";
    }

    /** True when a write has a fair chance of working. */
    boolean ready() {
        if (isTree()) return true;
        if (!ModsFolder.hasAccess() && dir.getPath().contains("/Android/data/")) return false;
        if (dir.isDirectory()) return dir.canWrite();
        File parent = dir.getParentFile();
        return parent != null && parent.isDirectory() && parent.canWrite();
    }

    List<String> mods() {
        if (dir != null) return ModsFolder.installed(dir);
        try {
            return Storage.folders(context, tree, modsFolder());
        } catch (Exception error) {
            Logs.e("mods", "cannot list " + label(), error);
            return new ArrayList<String>();
        }
    }

    int files(String name) {
        if (dir != null) return ModsFolder.fileCount(new File(dir, name));
        try {
            Uri folder = Storage.child(context, tree, modsFolder(), name);
            return folder == null ? 0 : Storage.countFiles(context, tree, folder);
        } catch (Exception error) {
            Logs.e("mods", "cannot count files in " + name, error);
            return 0;
        }
    }

    boolean delete(String name) {
        if (dir != null) return ModsFolder.deleteRecursive(new File(dir, name));
        try {
            Uri folder = Storage.child(context, tree, modsFolder(), name);
            if (folder == null) return false;
            return Storage.delete(context, tree, folder);
        } catch (Exception error) {
            Logs.e("mods", "cannot remove " + name, error);
            return false;
        }
    }

    /** Per-file progress while a mod is written; called from the install worker. */
    interface Progress {
        void file(int done, int total);

        boolean cancelled();
    }

    /** Writes one mod folder; returns how many files landed on disk. */
    int write(String folderName, Map<String, byte[]> entries) throws IOException {
        return write(folderName, entries, null);
    }

    int write(String folderName, Map<String, byte[]> entries, Progress progress) throws IOException {
        int written = 0;
        int total = Math.max(1, entries.size());
        if (dir != null) {
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("Could not create " + dir.getAbsolutePath() + "\n\n" + guidance());
            }
            File target = new File(dir, folderName);
            if (!target.exists() && !target.mkdirs()) {
                throw new IOException("Could not create " + target.getAbsolutePath() + "\n\n" + guidance());
            }
            for (Map.Entry<String, byte[]> item : entries.entrySet()) {
                if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
                File out = new File(target, item.getKey());
                File parent = out.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) continue;
                FileOutputStream stream = new FileOutputStream(out);
                try {
                    stream.write(item.getValue());
                } finally {
                    stream.close();
                }
                written++;
                if (progress != null) progress.file(written, total);
            }
            return written;
        }

        Uri target = Storage.directory(context, tree, modsFolder(), folderName);
        for (Map.Entry<String, byte[]> item : entries.entrySet()) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            String relative = item.getKey();
            String[] parts = relative.split("/");
            Uri parent = target;
            boolean failed = false;
            for (int i = 0; i < parts.length - 1; i++) {
                if (parts[i].length() == 0) continue;
                try {
                    parent = Storage.directory(context, tree, parent, parts[i]);
                } catch (IOException error) {
                    Logs.e("mods", "skip " + relative, error);
                    failed = true;
                    break;
                }
            }
            if (failed) continue;
            String name = parts[parts.length - 1];
            if (name.length() == 0) continue;
            Storage.writeFile(context, tree, parent, name, item.getValue());
            written++;
            if (progress != null) progress.file(written, total);
        }
        return written;
    }

    /** Create + delete a probe file. Used by the diagnostics and by the setup screen. */
    boolean probe() {
        try {
            if (dir != null) {
                if (!dir.isDirectory() && !dir.mkdirs()) return false;
                File probe = new File(dir, ".moddeck-probe");
                boolean ok = probe.createNewFile() || probe.exists();
                probe.delete();
                return ok;
            }
            Uri mods = modsFolder();
            Storage.writeFile(context, tree, mods, ".moddeck-probe", "ok".getBytes("UTF-8"));
            Uri probe = Storage.child(context, tree, mods, ".moddeck-probe");
            if (probe != null) Storage.delete(context, tree, probe);
            return true;
        } catch (Exception error) {
            Logs.e("mods", "write test failed for " + label(), error);
            return false;
        }
    }

    /**
     * Resolves the Mods folder inside the granted tree. The user may have picked the save
     * folder (the parent of ASET), ASET itself, or Mods itself.
     */
    private Uri modsFolder() throws IOException {
        if (modsFolder != null) return modsFolder;
        String base = Storage.label(tree);
        Uri root = Storage.document(context, tree);
        if (base.endsWith("/Mods")) {
            modsFolder = root;
            return modsFolder;
        }
        Uri aset;
        if (base.endsWith("/ASET")) {
            aset = root;
        } else {
            aset = Storage.directory(context, tree, root, "ASET");
        }
        modsFolder = Storage.directory(context, tree, aset, "Mods");
        return modsFolder;
    }

    static String guidance() {
        return "Android 11 and newer do not let an app write into another app's Android/data folder, "
            + "not even with all-files access.\n\n"
            + "In SETUP, tap CHOOSE FOLDER, open Android/data/<game>/files/save and tap "
            + "“Use this folder”. Mod Deck then installs through that grant.";
    }

    /** Same entries map helper for both modes. */
    static Map<String, byte[]> emptyMap() {
        return new LinkedHashMap<String, byte[]>();
    }
}
