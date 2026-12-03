package dev.moddeck.balatro;

import android.content.Context;

import org.json.JSONObject;

import java.util.Iterator;

/** One short note per mod, stored on the phone ("works with 1.0.1 only"). */
final class Notes {

    private static final String KEY = "mod_notes";

    private Notes() {
    }

    private static JSONObject load(Context context) {
        try {
            String raw = Prefs.prefs(context).getString(KEY, "");
            return raw == null || raw.trim().length() == 0 ? new JSONObject() : new JSONObject(raw);
        } catch (Exception error) {
            Logs.e("notes", "cannot read the notes", error);
            return new JSONObject();
        }
    }

    static String get(Context context, String modKey) {
        if (modKey == null) return "";
        return load(context).optString(modKey, "");
    }

    static void set(Context context, String modKey, String text) {
        if (modKey == null) return;
        JSONObject data = load(context);
        try {
            String clean = text == null ? "" : text.trim();
            if (clean.length() == 0) data.remove(modKey);
            else data.put(modKey, clean);
            Prefs.prefs(context).edit().putString(KEY, data.toString()).apply();
            Logs.d("notes", "note for " + modKey + " " + (clean.length() == 0 ? "cleared" : "saved"));
        } catch (Exception error) {
            Logs.e("notes", "cannot save the note", error);
        }
    }

    static int count(Context context) {
        return load(context).length();
    }

    static void clear(Context context) {
        Prefs.prefs(context).edit().remove(KEY).apply();
        Logs.d("notes", "cleared every note");
    }

    /** Keys that carry a note, for the library to look up quickly. */
    static java.util.Set<String> keys(Context context) {
        java.util.Set<String> found = new java.util.HashSet<String>();
        Iterator<String> keys = load(context).keys();
        while (keys.hasNext()) found.add(keys.next());
        return found;
    }
}
