package dev.moddeck.balatro;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Modpacks: named sets of mod folders you can switch between.
 *
 * Balatro loads whatever sits inside Mods/, so a switch moves the folders that are there into the
 * pack you are leaving and moves the chosen pack's folders back into Mods. The packs themselves
 * live in Mod Deck's own files folder: that one is always writable, needs no folder grant, and
 * makes a switch work the same whether Mods is a plain path or a granted system folder.
 */
final class Packs {

    static final String DEFAULT = "Default";

    private static final String PREFS = "moddeck";
    private static final String KEY_ACTIVE = "pack_active";
    private static final String KEY_PARKED = "mods_parked";
    private static final String FOLDER = "ModPacks";
    /** Where MODS OFF parks the mods. A dot name keeps it out of the pack list. */
    static final String PARKED = ".parked";

    /** Called from the worker that moves files; used to show what is happening. */
    interface Progress {
        void say(String label);

        boolean cancelled();
    }

    static final class Pack {
        final String name;
        final int mods;
        final boolean active;

        Pack(String name, int mods, boolean active) {
            this.name = name;
            this.mods = mods;
            this.active = active;
        }
    }

    private Packs() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Where the pack folders are kept: the app's own storage, always writable. */
    static File root(Context context) {
        File base = null;
        try {
            base = context.getExternalFilesDir(null);
        } catch (Exception error) {
            Logs.e("packs", "no external files folder", error);
        }
        if (base == null) base = context.getFilesDir();
        File dir = new File(base, FOLDER);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            Logs.d("packs", "cannot create " + dir.getAbsolutePath());
        }
        return dir;
    }

    static String active(Context context) {
        String name = prefs(context).getString(KEY_ACTIVE, DEFAULT);
        return name == null || name.trim().length() == 0 ? DEFAULT : name;
    }

    static void setActive(Context context, String name) {
        prefs(context).edit().putString(KEY_ACTIVE, name).apply();
        Logs.d("packs", "active pack " + name);
    }

    /** The active pack first (its mods are what is in Mods right now), then the stored ones. */
    static List<Pack> list(Context context, ModsTarget target) {
        String active = active(context);
        List<Pack> packs = new ArrayList<Pack>();
        packs.add(new Pack(active, target.mods().size(), true));
        for (String name : stored(context)) {
            if (name.equalsIgnoreCase(active)) continue;
            packs.add(new Pack(name, countMods(new File(root(context), name)), false));
        }
        return packs;
    }

    /** Folder names of the packs that are parked in the app's storage. */
    static List<String> stored(Context context) {
        List<String> names = new ArrayList<String>();
        File[] files = root(context).listFiles();
        if (files == null) return names;
        for (File file : files) {
            if (!file.isDirectory() || file.getName().startsWith(".")) continue;
            names.add(file.getName());
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    static int countMods(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (File file : files) {
            if (!file.getName().startsWith(".")) count++;
        }
        return count;
    }

    /** A free pack name as close as possible to what the user typed. */
    static String unique(Context context, String wanted) {
        String base = sanitize(wanted);
        String active = active(context);
        String name = base;
        int suffix = 2;
        while (name.equalsIgnoreCase(active) || new File(root(context), name).exists()) {
            name = base + " " + suffix++;
        }
        return name;
    }

    static String sanitize(String name) {
        String clean = name == null ? "" : name.trim();
        clean = clean.replaceAll("[\\\\/:*?\"<>|]", "-");
        clean = clean.replaceAll("\\s+", " ");
        if (clean.length() > 40) clean = clean.substring(0, 40).trim();
        return clean.length() == 0 ? "Pack" : clean;
    }

    // -------------------------------------------------------------- create

    /**
     * Makes a pack and switches to it. With keep, the new pack starts as a copy of what is
     * installed now; without it, the new pack starts empty and today's mods stay in the old one.
     */
    static void create(Context context, ModsTarget target, String name, boolean keep, Progress progress)
        throws IOException {
        require(target);
        File dir = new File(root(context), name);
        if (dir.exists() && !dir.isDirectory()) throw new IOException(dir.getName() + " is a file, not a pack");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Could not create " + dir.getAbsolutePath());
        if (keep) {
            for (String entry : target.contents()) {
                if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
                if (progress != null) progress.say("copying " + entry);
                export(target, entry, new File(dir, entry), progress);
            }
        }
        Logs.d("packs", "created " + name + (keep ? " from the installed mods" : " empty"));
        switchTo(context, target, name, progress);
    }

    // -------------------------------------------------------------- switch

    static void switchTo(Context context, ModsTarget target, String name, Progress progress) throws IOException {
        String from = active(context);
        if (from.equalsIgnoreCase(name)) {
            Logs.d("packs", name + " is already the active pack");
            return;
        }
        require(target);
        if (modsParked(context)) {
            throw new IOException("MODS OFF is on, so Mods is empty.\n\nTurn mods back on in LIBRARY first.");
        }
        File packs = root(context);
        File fromDir = new File(packs, from);
        File toDir = new File(packs, name);
        if (fromDir.exists() && !fromDir.isDirectory()) {
            throw new IOException("The folder for " + from + " is damaged, so its mods cannot be stored");
        }
        if (!fromDir.isDirectory() && !fromDir.mkdirs()) {
            throw new IOException("Could not create " + fromDir.getAbsolutePath());
        }
        if (toDir.exists() && !toDir.isDirectory()) throw new IOException(toDir.getName() + " is a file, not a pack");

        List<String> leaving = target.contents();
        List<String> entering = contents(toDir);

        for (String entry : leaving) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            if (progress != null) progress.say("storing " + entry + " in " + from);
            File dest = new File(fromDir, entry);
            if (dest.exists()) ModsFolder.deleteRecursive(dest);
            takeOut(target, entry, dest, progress);
        }
        // Store first, then call the switching complete before loading: if loading is interrupted,
        // Mods already belongs to the new pack and nothing is filed under the wrong name.
        setActive(context, name);
        for (String entry : entering) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            if (progress != null) progress.say("loading " + entry);
            putIn(target, new File(toDir, entry), entry, progress);
            ModsFolder.deleteRecursive(new File(toDir, entry));
        }
        if (toDir.isDirectory() && !ModsFolder.deleteRecursive(toDir)) {
            Logs.d("packs", "could not remove the emptied " + toDir.getName() + " folder");
        }
        Logs.d("packs", "switched " + from + " \u2192 " + name
            + " (" + leaving.size() + " out, " + entering.size() + " in)");
    }

    // ------------------------------------------------------- rename / delete

    /** Renames the active pack; its mods are in Mods, so only the parked folder moves. */
    static String rename(Context context, String newName) throws IOException {
        String from = active(context);
        String clean = sanitize(newName);
        if (clean.equals(from)) return from;
        // A case-only change is not a collision with the pack itself.
        String to = clean.equalsIgnoreCase(from) ? clean : unique(context, clean);
        File dir = new File(root(context), from);
        if (dir.isDirectory() && !dir.renameTo(new File(root(context), to))) {
            throw new IOException("Could not rename the pack folder for " + from);
        }
        setActive(context, to);
        Logs.d("packs", "renamed " + from + " \u2192 " + to);
        return to;
    }

    static void delete(Context context, String name) throws IOException {
        if (name.equalsIgnoreCase(active(context))) {
            throw new IOException("Switch to another pack before deleting " + name);
        }
        File dir = new File(root(context), name);
        if (!ModsFolder.deleteRecursive(dir)) throw new IOException("Could not delete " + dir.getAbsolutePath());
        Logs.d("packs", "deleted " + name);
    }

    // ------------------------------------------------------------ safe mode

    static boolean modsParked(Context context) {
        return prefs(context).getBoolean(KEY_PARKED, false);
    }

    static int parkedCount(Context context) {
        return countMods(new File(root(context), PARKED));
    }

    /** MODS OFF: moves every entry of Mods into the app's own storage. */
    static void park(Context context, ModsTarget target, Progress progress) throws IOException {
        require(target);
        File dir = new File(root(context), PARKED);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("Could not create " + dir.getAbsolutePath());
        }
        List<String> entries = target.contents();
        if (entries.isEmpty()) throw new IOException("The Mods folder is already empty");
        for (String entry : entries) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            if (progress != null) progress.say("parking " + entry);
            File dest = new File(dir, entry);
            if (dest.exists()) ModsFolder.deleteRecursive(dest);
            takeOut(target, entry, dest, progress);
        }
        prefs(context).edit().putBoolean(KEY_PARKED, true).apply();
        Logs.d("safe", "parked " + entries.size() + " entries out of Mods");
    }

    /** MODS ON: puts the parked mods back into Mods. */
    static void unpark(Context context, ModsTarget target, Progress progress) throws IOException {
        require(target);
        File dir = new File(root(context), PARKED);
        List<String> entries = contents(dir);
        if (entries.isEmpty()) {
            prefs(context).edit().putBoolean(KEY_PARKED, false).apply();
            return;
        }
        for (String entry : entries) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            if (progress != null) progress.say("restoring " + entry);
            File source = new File(dir, entry);
            putIn(target, source, entry, progress);
            ModsFolder.deleteRecursive(source);
        }
        ModsFolder.deleteRecursive(dir);
        prefs(context).edit().putBoolean(KEY_PARKED, false).apply();
        Logs.d("safe", "put " + entries.size() + " entries back into Mods");
    }

    // --------------------------------------------------------------- files

    private static void require(ModsTarget target) throws IOException {
        if (!target.ready()) {
            throw new IOException("The Mods folder is not writable, so switching would lose mods.\n\n"
                + "Fix the folder in SETUP first.\n\n" + target.label());
        }
    }

    private static List<String> contents(File dir) {
        List<String> names = new ArrayList<String>();
        File[] files = dir.listFiles();
        if (files == null) return names;
        for (File file : files) {
            if (!file.getName().startsWith(".")) names.add(file.getName());
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /** Moves one entry out of Mods into a pack folder, renaming when the volumes allow it. */
    private static void takeOut(ModsTarget target, String entry, File dest, Progress progress) throws IOException {
        File mods = target.path();
        if (mods != null && new File(mods, entry).renameTo(dest)) return;
        export(target, entry, dest, progress);
        if (!target.delete(entry)) throw new IOException("Copied " + entry + " but could not remove it from Mods");
    }

    private static void export(ModsTarget target, String entry, File dest, Progress progress) throws IOException {
        List<String> paths = target.paths(entry);
        if (paths.isEmpty()) {
            Logs.d("packs", entry + " has no files, skipping it");
            return;
        }
        int index = 0;
        for (String relative : paths) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            index++;
            if (progress != null) progress.say(entry + " \u00b7 " + index + "/" + paths.size() + " files");
            File file = relative.length() == 0 ? dest : new File(dest, relative);
            copy(target.read(entry, relative), file, progress);
        }
    }

    private static void putIn(ModsTarget target, File source, String entry, Progress progress) throws IOException {
        if (source.isFile()) {
            InputStream in = new FileInputStream(source);
            try {
                OutputStream out = target.openWrite(entry, "");
                try {
                    pipe(in, out, progress);
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
            return;
        }
        List<String> paths = files(source, "");
        if (paths.isEmpty()) return;
        int index = 0;
        for (String relative : paths) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            index++;
            if (progress != null) progress.say(entry + " \u00b7 " + index + "/" + paths.size() + " files");
            InputStream in = new FileInputStream(new File(source, relative));
            try {
                OutputStream out = target.openWrite(entry, relative);
                try {
                    pipe(in, out, progress);
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
        }
    }

    private static List<String> files(File file, String prefix) {
        List<String> found = new ArrayList<String>();
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) return found;
            for (File child : children) {
                if (child.getName().startsWith(".")) continue;
                found.addAll(files(child, prefix.length() == 0 ? child.getName() : prefix + "/" + child.getName()));
            }
        } else if (file.isFile()) {
            found.add(prefix);
        }
        return found;
    }

    private static void copy(InputStream in, File dest, Progress progress) throws IOException {
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            in.close();
            throw new IOException("Could not create " + parent.getAbsolutePath());
        }
        try {
            OutputStream out = new FileOutputStream(dest);
            try {
                pipe(in, out, progress);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }

    private static void pipe(InputStream in, OutputStream out, Progress progress) throws IOException {
        byte[] buffer = new byte[65536];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (progress != null && progress.cancelled()) throw new IOException("Cancelled");
            out.write(buffer, 0, read);
        }
        out.flush();
    }
}
