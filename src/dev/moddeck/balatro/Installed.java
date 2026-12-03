package dev.moddeck.balatro;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What Mod Deck knows about each mod it installed: the folder it wrote, which version came
 * out of the archive and where that mod came from. That is what makes "switch this mod back
 * to 1.4.2" possible from LIBRARY months later, and it lets the library show a version.
 *
 * Stored as JSON in the shared preferences file, so it survives restarts and app updates
 * without touching the Mods folder.
 */
final class Installed {

    static final class Entry {
        final String key;
        final String name;
        final String folder;
        final String version;
        final String source;
        final String repo;
        final int gbId;
        final long when;
        final String prevVersion;
        final String prevUrl;

        Entry(String key, String name, String folder, String version, String source, String repo,
              int gbId, long when, String prevVersion, String prevUrl) {
            this.key = key;
            this.name = name;
            this.folder = folder;
            this.version = version == null ? "" : version;
            this.source = source == null ? "" : source;
            this.repo = repo == null ? "" : repo;
            this.gbId = gbId;
            this.when = when;
            this.prevVersion = prevVersion == null ? "" : prevVersion;
            this.prevUrl = prevUrl == null ? "" : prevUrl;
        }

        /** The build this install replaced, when there is still a way to download it. */
        Versions.Release previousRelease() {
            if (prevUrl.length() == 0 || prevVersion.length() == 0) return null;
            return new Versions.Release(prevVersion, prevUrl,
                folder + "-" + Versions.clean(prevVersion) + ".zip", "the build you replaced", 0, 0);
        }

        /** True when the version list can be fetched again. */
        boolean trackable() {
            if (Mod.SOURCE_GITHUB.equals(source) || Mod.SOURCE_THUNDERSTORE.equals(source)) {
                return repo.indexOf('/') > 0;
            }
            return gbId > 0;
        }

        /** A Mod good enough to ask the source for its versions. */
        Mod asMod() {
            return new Mod(source, key, name, "", "", version, "", "",
                null, null, gbId, repo.length() == 0 ? null : repo);
        }

        String label() {
            return version.length() == 0 ? "version unknown" : "v" + Versions.clean(version);
        }
    }

    private static final String KEY = "installed_meta";

    private Installed() {
    }

    private static JSONObject load(Context context) {
        try {
            String raw = Prefs.prefs(context).getString(KEY, "");
            if (raw == null || raw.trim().length() == 0) return new JSONObject();
            return new JSONObject(raw);
        } catch (Exception error) {
            Logs.e("installed", "cannot read the installed versions", error);
            return new JSONObject();
        }
    }

    private static void save(Context context, JSONObject data) {
        try {
            Prefs.prefs(context).edit().putString(KEY, data.toString()).apply();
        } catch (Exception error) {
            Logs.e("installed", "cannot save the installed versions", error);
        }
    }

    /** The record whose folder matches (the folder in Mods), or null. */
    static Entry find(Context context, String folder) {
        if (folder == null) return null;
        JSONObject data = load(context);
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject row = data.optJSONObject(key);
            if (row == null) continue;
            if (folder.equalsIgnoreCase(row.optString("f", ""))) return entry(key, row);
        }
        return null;
    }

    static List<Entry> all(Context context) {
        List<Entry> found = new ArrayList<Entry>();
        JSONObject data = load(context);
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject row = data.optJSONObject(key);
            if (row != null) found.add(entry(key, row));
        }
        return found;
    }

    static int count(Context context) {
        return load(context).length();
    }

    /** Records a catalogue install: which version was unpacked, and the URL that produced it. */
    static void record(Context context, Mod mod, Versions.Release release, String folder, String url) {
        if (mod == null || folder == null) return;
        try {
            JSONObject data = load(context);
            JSONObject row = new JSONObject();
            row.put("n", mod.name);
            row.put("f", folder);
            row.put("v", release != null ? Versions.clean(release.label) : Versions.clean(mod.version));
            row.put("s", mod.source);
            if (mod.repo != null) row.put("r", mod.repo);
            row.put("g", mod.gbId);
            row.put("t", System.currentTimeMillis());
            if (url != null && url.length() > 0) row.put("u", url);
            JSONObject before = data.optJSONObject(mod.key);
            if (before != null) {
                row.put("pv", before.optString("v", ""));
                row.put("pu", before.optString("u", ""));
            }
            data.put(mod.key, row);
            save(context, data);
            Logs.d("installed", "recorded " + mod.name + " " + (release == null ? mod.version : release.label)
                + " → Mods/" + folder);
        } catch (Exception error) {
            Logs.e("installed", "cannot record " + mod.name, error);
        }
    }

    /** A zip picked from the phone has no catalogue entry; remember its name against the folder. */
    static void recordArchive(Context context, String label, String folder) {
        if (folder == null) return;
        try {
            JSONObject data = load(context);
            JSONObject row = new JSONObject();
            row.put("n", label == null ? folder : label);
            row.put("f", folder);
            row.put("v", "");
            row.put("s", "file");
            row.put("t", System.currentTimeMillis());
            data.put("file:" + folder.toLowerCase(java.util.Locale.US), row);
            save(context, data);
        } catch (Exception error) {
            Logs.e("installed", "cannot record the picked file", error);
        }
    }

    /** Called when a mod folder is removed or replaced, so stale versions do not linger. */
    static void forget(Context context, String folder) {
        if (folder == null) return;
        JSONObject data = load(context);
        List<String> drop = new ArrayList<String>();
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject row = data.optJSONObject(key);
            if (row != null && folder.equalsIgnoreCase(row.optString("f", ""))) drop.add(key);
        }
        if (drop.isEmpty()) return;
        for (String key : drop) data.remove(key);
        save(context, data);
        Logs.d("installed", "forgot the versions of Mods/" + folder);
    }

    static void clear(Context context) {
        Prefs.prefs(context).edit().remove(KEY).apply();
        Logs.d("installed", "cleared every recorded version");
    }

    private static Entry entry(String key, JSONObject row) {
        return new Entry(key, row.optString("n", ""), row.optString("f", ""), row.optString("v", ""),
            row.optString("s", ""), row.optString("r", ""), row.optInt("g", 0), row.optLong("t", 0),
            row.optString("pv", ""), row.optString("pu", ""));
    }
}
