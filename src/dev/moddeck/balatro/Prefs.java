package dev.moddeck.balatro;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The switches behind SETUP: how the shop draws, how it sorts, which source it opens on,
 * and whether Mod Deck checks for its own updates. Stored beside the theme and favourites.
 */
final class Prefs {

    static final String FILE = "moddeck";

    static final String SORT_DEFAULT = "default";
    static final String SORT_NAME = "name";
    static final String SORT_INSTALLED = "installed";
    static final String SORT_AUTHOR = "author";

    private static final String KEY_COMPACT = "ui_compact";
    private static final String KEY_THUMBS = "ui_thumbs";
    private static final String KEY_CONFIRM = "confirm_remove";
    private static final String KEY_UPDATE = "auto_update_check";
    private static final String KEY_SORT = "shop_sort";
    private static final String KEY_SOURCE = "shop_source";
    private static final String KEY_SEEN = "seen_version";
    private static final String KEY_PARALLEL = "parallel_installs";

    private Prefs() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static boolean flag(Context context, String key, boolean fallback) {
        return prefs(context).getBoolean(key, fallback);
    }

    private static void setFlag(Context context, String key, boolean value) {
        prefs(context).edit().putBoolean(key, value).apply();
    }

    static boolean compact(Context context) {
        return flag(context, KEY_COMPACT, false);
    }

    static void setCompact(Context context, boolean value) {
        setFlag(context, KEY_COMPACT, value);
        Logs.d("prefs", "compact rows " + value);
    }

    static boolean thumbs(Context context) {
        return flag(context, KEY_THUMBS, true);
    }

    static void setThumbs(Context context, boolean value) {
        setFlag(context, KEY_THUMBS, value);
        Logs.d("prefs", "thumbnails " + value);
    }

    static boolean confirmRemove(Context context) {
        return flag(context, KEY_CONFIRM, true);
    }

    static void setConfirmRemove(Context context, boolean value) {
        setFlag(context, KEY_CONFIRM, value);
        Logs.d("prefs", "confirm remove " + value);
    }

    static boolean autoUpdate(Context context) {
        return flag(context, KEY_UPDATE, true);
    }

    static void setAutoUpdate(Context context, boolean value) {
        setFlag(context, KEY_UPDATE, value);
        Logs.d("prefs", "auto update check " + value);
    }

    /** How many installs run at once: 1 to 3. */
    static int parallel(Context context) {
        int value = prefs(context).getInt(KEY_PARALLEL, 2);
        return value < 1 ? 1 : (value > 3 ? 3 : value);
    }

    static void setParallel(Context context, int value) {
        int clean = value < 1 ? 1 : (value > 3 ? 3 : value);
        prefs(context).edit().putInt(KEY_PARALLEL, clean).apply();
        Logs.d("prefs", "parallel installs " + clean);
    }

    static String sort(Context context) {
        String value = prefs(context).getString(KEY_SORT, SORT_DEFAULT);
        if (SORT_NAME.equals(value) || SORT_INSTALLED.equals(value) || SORT_AUTHOR.equals(value)) return value;
        return SORT_DEFAULT;
    }

    static void setSort(Context context, String value) {
        prefs(context).edit().putString(KEY_SORT, value).apply();
        Logs.d("prefs", "sort " + value);
    }

    static String sortName(String id) {
        if (SORT_NAME.equals(id)) return "A-Z";
        if (SORT_INSTALLED.equals(id)) return "INSTALLED FIRST";
        if (SORT_AUTHOR.equals(id)) return "BY AUTHOR";
        return "SOURCE ORDER";
    }

    static String nextSort(String id) {
        if (SORT_NAME.equals(id)) return SORT_INSTALLED;
        if (SORT_INSTALLED.equals(id)) return SORT_AUTHOR;
        if (SORT_AUTHOR.equals(id)) return SORT_DEFAULT;
        return SORT_NAME;
    }

    static String defaultSource(Context context) {
        String value = prefs(context).getString(KEY_SOURCE, Mod.SOURCE_GAMEBANANA);
        if (Mod.SOURCE_GITHUB.equals(value) || Mod.SOURCE_THUNDERSTORE.equals(value)) return value;
        return Mod.SOURCE_GAMEBANANA;
    }

    static void setDefaultSource(Context context, String source) {
        prefs(context).edit().putString(KEY_SOURCE, source).apply();
        Logs.d("prefs", "default source " + source);
    }

    /** Cycles the source pill in SETUP: GameBanana → GitHub → Thunderstore. */
    static String nextSource(String id) {
        if (Mod.SOURCE_GAMEBANANA.equals(id)) return Mod.SOURCE_GITHUB;
        if (Mod.SOURCE_GITHUB.equals(id)) return Mod.SOURCE_THUNDERSTORE;
        return Mod.SOURCE_GAMEBANANA;
    }

    static String sourceName(String id) {
        if (Mod.SOURCE_GITHUB.equals(id)) return "GITHUB";
        if (Mod.SOURCE_THUNDERSTORE.equals(id)) return "THUNDERSTORE";
        return "GAMEBANANA";
    }

    static String seenVersion(Context context) {
        String value = prefs(context).getString(KEY_SEEN, "");
        return value == null ? "" : value;
    }

    static void setSeenVersion(Context context, String version) {
        prefs(context).edit().putString(KEY_SEEN, version).apply();
    }

    /** Puts every switch back to its default. Favourites, installs and the theme are kept. */
    static void reset(Context context) {
        prefs(context).edit()
            .remove(KEY_COMPACT)
            .remove(KEY_THUMBS)
            .remove(KEY_CONFIRM)
            .remove(KEY_UPDATE)
            .remove(KEY_SORT)
            .remove(KEY_SOURCE)
            .remove(KEY_PARALLEL)
            .apply();
        Logs.d("prefs", "settings reset to defaults");
    }
}
