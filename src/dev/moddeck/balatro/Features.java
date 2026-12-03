package dev.moddeck.balatro;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Every optional 2.0 feature and its switch.
 *
 * The app checks Features.on(...) before drawing a feature, so turning one off hides it
 * everywhere without breaking the rest: no page depends on another feature being on.
 */
final class Features {

    static final class Feature {
        final String id;
        final String group;
        final String name;
        final String detail;
        final boolean fallback;

        Feature(String id, String group, String name, String detail, boolean fallback) {
            this.id = id;
            this.group = group;
            this.name = name;
            this.detail = detail;
            this.fallback = fallback;
        }
    }

    // SHOP
    static final String VERSIONS = "versions";
    static final String SORTING = "sorting";
    static final String COMPACT = "compact";
    static final String THUMBS = "thumbs";
    static final String SHUFFLE = "shuffle";
    static final String RANDOM = "random_draw";
    static final String HIDDEN = "hidden";
    static final String RECENT = "recent";
    static final String SHARE = "share";
    // LIBRARY
    static final String INSTALLED_META = "installed_meta";
    static final String ROLLBACK = "rollback";
    static final String UPDATE_SCAN = "update_scan";
    static final String SAFE_MODE = "safe_mode";
    static final String NOTES = "notes";
    static final String HEALTH = "health";
    static final String BACKUP = "backup";
    // DOWNLOADS
    static final String ETA = "eta";
    static final String PARALLEL = "parallel";
    // LOGS
    static final String CRASH = "crash_explainer";
    static final String GAME_LOGS = "game_logs";
    // LOOK AND APP
    static final String THEMES = "themes";
    static final String AUTO_UPDATE = "auto_update";
    static final String WHATS_NEW = "whats_new";

    static final Feature[] ALL = {
        new Feature(VERSIONS, "SHOP", "VERSION SWITCHING",
            "Every mod gets a version list: install an older or newer build instead of always taking the newest file.", true),
        new Feature(SORTING, "SHOP", "SORT BUTTON",
            "The SORT pill in the shop header cycles source order, A-Z, installed first and by author.", true),
        new Feature(COMPACT, "SHOP", "COMPACT CARDS",
            "Tighter rows without the stats line, so more mods fit on one screen.", false),
        new Feature(THUMBS, "SHOP", "COVER ART",
            "Load mod thumbnails. Off saves data and memory; the coloured stripe stays.", true),
        new Feature(SHUFFLE, "SHOP", "SHUFFLE",
            "A SHUFFLE button that opens a random mod from the current list.", true),
        new Feature(RANDOM, "SHOP", "RANDOM DRAW",
            "A RANDOM page that deals a chosen number of mods, with popularity min/max limits.", true),
        new Feature(HIDDEN, "SHOP", "HIDE MODS",
            "Hide a mod you never want (from its details), and a HIDDEN chip to bring it back.", true),
        new Feature(RECENT, "SHOP", "RECENT CHIP",
            "A RECENT filter that shows what you installed in the last two weeks.", true),
        new Feature(SHARE, "SHOP", "SHARE A MOD",
            "Share a mod's page link, or copy its folder and version, from the details sheet.", true),
        new Feature(INSTALLED_META, "LIBRARY", "INSTALLED VERSIONS",
            "Remember which version of each mod was unpacked, and show it next to the folder.", true),
        new Feature(ROLLBACK, "LIBRARY", "ROLLBACK",
            "Keep the version you replaced, so one tap puts the previous build back.", true),
        new Feature(UPDATE_SCAN, "LIBRARY", "CHECK UPDATES",
            "Scan every tracked mod for a newer published version and install the ones you pick.", true),
        new Feature(SAFE_MODE, "LIBRARY", "MODS OFF / ON",
            "Park every mod in app storage and back again: the fastest way to prove a mod caused a crash.", true),
        new Feature(NOTES, "LIBRARY", "MOD NOTES",
            "A short note per mod (\"works with 1.0.1 only\"), kept on the library row.", true),
        new Feature(HEALTH, "LIBRARY", "DIAGNOSE",
            "One button that checks the folder, the game build, a real write test, the network and the mod count.", true),
        new Feature(BACKUP, "LIBRARY", "BACKUP & RESTORE",
            "Zip the whole Mods folder into app storage and put it back later, mod folder by mod folder.", true),
        new Feature(ETA, "DOWNLOADS", "SPEED AND TIME LEFT",
            "Show transfer speed and an estimate of the time remaining on running downloads.", true),
        new Feature(PARALLEL, "DOWNLOADS", "SIMULTANEOUS INSTALLS",
            "Choose whether one, two or three installs run at the same time.", true),
        new Feature(CRASH, "LOGS", "CRASH EXPLAINER",
            "Turn a crash file or a pasted log into plain English: what failed, why and what to do next.", true),
        new Feature(GAME_LOGS, "LOGS", "GAME LOGS",
            "Read Balatro's own logs (Lovely, SMODS, the game's log) from the game's folder, in the LOGS page.", true),
        new Feature(THEMES, "LOOK", "COLOUR DECKS",
            "Switch the table palette and turn the rotating background on or off.", true),
        new Feature(AUTO_UPDATE, "APP", "UPDATE CHECK",
            "Look for a newer Mod Deck release shortly after launch.", true),
        new Feature(WHATS_NEW, "APP", "WHAT'S NEW",
            "Show the changelog once after Mod Deck updates to a new version.", true),
    };

    private static final String PREFIX = "feat_";

    private Features() {
    }

    static Feature byId(String id) {
        for (Feature feature : ALL) {
            if (feature.id.equals(id)) return feature;
        }
        return null;
    }

    static boolean on(Context context, String id) {
        Feature feature = byId(id);
        boolean fallback = feature == null || feature.fallback;
        return Prefs.prefs(context).getBoolean(PREFIX + id, fallback);
    }

    static void set(Context context, String id, boolean value) {
        Prefs.prefs(context).edit().putBoolean(PREFIX + id, value).apply();
        Logs.d("features", id + " " + (value ? "on" : "off"));
    }

    static void reset(Context context) {
        for (Feature feature : ALL) {
            Prefs.prefs(context).edit().remove(PREFIX + feature.id).apply();
        }
        Logs.d("features", "all features back to their defaults");
    }

    static int offCount(Context context) {
        int off = 0;
        for (Feature feature : ALL) {
            if (!on(context, feature.id)) off++;
        }
        return off;
    }

    static List<Feature> group(String group) {
        List<Feature> found = new ArrayList<Feature>();
        for (Feature feature : ALL) {
            if (feature.group.equals(group)) found.add(feature);
        }
        return found;
    }

    static String[] groups() {
        List<String> names = new ArrayList<String>();
        for (Feature feature : ALL) {
            if (!names.contains(feature.group)) names.add(feature.group);
        }
        return names.toArray(new String[0]);
    }

    /** Number of features that are on: shown on the SETUP screen. */
    static String summary(Context context) {
        int on = ALL.length - offCount(context);
        return on + " of " + ALL.length + " features on";
    }
}
