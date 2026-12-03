package dev.moddeck.balatro;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Mods starred in the shop.
 *
 * Stored by Mod.key (the source-specific id), so a favourite survives catalogue reloads,
 * source switches and app updates without touching the Mods folder.
 */
final class Faves {

    private static final String PREFS = "moddeck";
    private static final String KEY = "favourite_mods";

    private Faves() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** A mutable copy: the set from SharedPreferences must never be edited in place. */
    static Set<String> keys(Context context) {
        try {
            return new HashSet<String>(prefs(context).getStringSet(KEY, Collections.<String>emptySet()));
        } catch (Exception error) {
            Logs.e("faves", "cannot read favourites", error);
            return new HashSet<String>();
        }
    }

    static boolean has(Context context, String key) {
        return key != null && keys(context).contains(key);
    }

    /** Adds or removes the mod and returns its new state. */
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
        prefs(context).edit().putStringSet(KEY, keys).apply();
        Logs.d("faves", (now ? "starred " : "unstarred ") + mod.key + " · " + mod.name);
        return now;
    }

    static int count(Context context) {
        return keys(context).size();
    }

    static void clear(Context context) {
        prefs(context).edit().remove(KEY).apply();
        Logs.d("faves", "cleared every star");
    }
}
