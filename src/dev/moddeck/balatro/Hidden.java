package dev.moddeck.balatro;

import android.content.Context;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Mods the user asked the shop never to show again, stored by Mod.key like favourites. */
final class Hidden {

    private static final String KEY = "hidden_mods";

    private Hidden() {
    }

    static Set<String> keys(Context context) {
        try {
            return new HashSet<String>(Prefs.prefs(context)
                .getStringSet(KEY, Collections.<String>emptySet()));
        } catch (Exception error) {
            Logs.e("hidden", "cannot read the hidden mods", error);
            return new HashSet<String>();
        }
    }

    static boolean has(Context context, String key) {
        return key != null && keys(context).contains(key);
    }

    /** Hides or unhides the mod and returns true when it is now hidden. */
    static boolean toggle(Context context, Mod mod) {
        if (mod == null || mod.key == null) return false;
        Set<String> keys = keys(context);
        boolean now;
        if (keys.remove(mod.key)) {
            now = false;
        } else {
            keys.add(mod.key);
            now = true;
        }
        Prefs.prefs(context).edit().putStringSet(KEY, keys).apply();
        Logs.d("hidden", (now ? "hid " : "unhid ") + mod.key + " · " + mod.name);
        return now;
    }

    static int count(Context context) {
        return keys(context).size();
    }

    static void clear(Context context) {
        Prefs.prefs(context).edit().remove(KEY).apply();
        Logs.d("hidden", "unhid everything");
    }
}
