package dev.moddeck.balatro;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Locates the Mods folder of the installed modded Balatro build. */
final class ModsFolder {

    static final String[] PACKAGES = {
        "com.unofficial.balatro",
        "com.playstack.balatro.android.mod",
        "com.playstack.balatro.android",
        "com.playstack.balatro",
    };

    private static final String PREFS = "moddeck";
    private static final String KEY_PATH = "mods_path";

    private ModsFolder() {
    }

    static File storageRoot() {
        return Environment.getExternalStorageDirectory();
    }

    static boolean hasAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return true; // legacy storage permission is requested at runtime instead
    }

    /** Plausible mods folders: ones that already exist come first. */
    static List<File> candidates() {
        File data = new File(storageRoot(), "Android/data");
        List<File> existing = new ArrayList<File>();
        List<File> missing = new ArrayList<File>();
        for (String pkg : PACKAGES) {
            File base = new File(data, pkg);
            File[] options = {
                new File(base, "files/save/ASET/Mods"),
                new File(base, "files/save/game/Mods"),
                new File(base, "files/mods"),
                new File(base, "files/save/mods"),
                new File(base, "files/Mods"),
                new File(base, "files/save/Mods"),
            };
            for (File option : options) {
                if (option.isDirectory()) {
                    if (!existing.contains(option)) existing.add(option);
                } else if (!missing.contains(option)) {
                    missing.add(option);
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
    }

    static void clearPath(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PATH).apply();
    }

    static List<String> installed(File dir) {
        List<String> names = new ArrayList<String>();
        File[] files = dir == null ? null : dir.listFiles();
        if (files == null) return names;
        for (File file : files) {
            if (file.isDirectory() && !file.getName().startsWith(".")) names.add(file.getName());
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** The modded Balatro package that is actually installed, or null. */
    static String installedPackage(Context context) {
        PackageManager manager = context.getPackageManager();
        for (String pkg : PACKAGES) {
            try {
                manager.getPackageInfo(pkg, 0);
                return pkg;
            } catch (PackageManager.NameNotFoundException ignored) {
                // try the next candidate
            }
        }
        return null;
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
