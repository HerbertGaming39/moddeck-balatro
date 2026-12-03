package dev.moddeck.balatro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Locates the Mods folder of the installed modded Balatro build.
 *
 * Lovely Mobile Maker builds keep mods in Android/data/<package>/files/save/ASET/Mods
 * (that is the ASET/Mods folder players are told to use); older community builds use
 * files/save/game/Mods or files/mods. All of them are offered, existing ones first.
 */
final class ModsFolder {

    private static final String PREFS = "moddeck";
    private static final String KEY_PATH = "mods_path";

    private ModsFolder() {
    }

    static File storageRoot() {
        return Environment.getExternalStorageDirectory();
    }

    static boolean hasAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                return Environment.isExternalStorageManager();
            } catch (Exception error) {
                return false;
            }
        }
        return true; // legacy storage permission is requested at runtime instead
    }

    static List<String> packages() {
        List<String> all = new ArrayList<String>();
        for (String pkg : Game.MODDED_PACKAGES) all.add(pkg);
        for (String pkg : Game.VANILLA_PACKAGES) {
            if (!all.contains(pkg)) all.add(pkg);
        }
        return all;
    }

    /** Plausible mods folders: ones that already exist come first. */
    static List<File> candidates() {
        File data = new File(storageRoot(), "Android/data");
        List<File> existing = new ArrayList<File>();
        List<File> missing = new ArrayList<File>();
        for (String pkg : packages()) {
            File base = new File(data, pkg);
            String[] options = {
                "files/save/ASET/Mods",
                "files/save/game/Mods",
                "files/mods",
                "files/Mods",
                "files/save/mods",
                "files/save/Mods",
            };
            for (String option : options) {
                File candidate = new File(base, option);
                if (candidate.isDirectory()) {
                    if (!existing.contains(candidate)) existing.add(candidate);
                } else if (!missing.contains(candidate)) {
                    missing.add(candidate);
                }
            }
        }
        List<File> all = new ArrayList<File>(existing);
        all.addAll(missing);
        return all;
    }

    static File resolve(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_PATH, null);
        if (saved != null && saved.length() > 0) return new File(saved);
        for (File candidate : candidates()) {
            if (candidate.isDirectory()) return candidate;
        }
        return candidates().get(0);
    }

    static void setPath(Context context, String path) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PATH, path).apply();
        Logs.d("mods", "path set to " + path);
    }

    static void clearPath(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PATH).apply();
        Logs.d("mods", "path reset to auto-detect");
    }

    static List<String> installed(File dir) {
        List<String> names = new ArrayList<String>();
        if (dir == null) return names;
        File[] files = dir.listFiles();
        if (files == null) return names;
        for (File file : files) {
            if (file.isDirectory() && !file.getName().startsWith(".")) names.add(file.getName());
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    static int fileCount(File folder) {
        if (folder == null || !folder.isDirectory()) return 0;
        File[] files = folder.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (File file : files) {
            if (file.isDirectory()) {
                count += fileCount(file);
            } else {
                count++;
            }
        }
        return count;
    }

    static boolean deleteRecursive(File file) {
        if (file == null || !file.exists()) return false;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursive(child);
            }
        }
        return file.delete();
    }
}
