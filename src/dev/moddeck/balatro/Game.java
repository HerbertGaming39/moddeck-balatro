package dev.moddeck.balatro;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

/** The Balatro builds Mod Deck knows about: modded (LMM / unofficial) and vanilla. */
final class Game {

    static final String MODDED = "modded";
    static final String VANILLA = "vanilla";

    /**
     * Lovely Mobile Maker builds are named after the app the user typed, e.g.
     * systems.shorty.lmm.mmbalatro2. Both spellings are listed because people read the
     * folder name differently ("shorty" / "shortly").
     */
    static final String[] MODDED_PACKAGES = {
        "systems.shorty.lmm.mmbalatro2",
        "systems.shortly.lmm.mmbalatro2",
        "com.unofficial.balatro",
        "com.playstack.balatro.android.mod",
        "com.balatro.android",
    };

    static final String[] VANILLA_PACKAGES = {
        "com.playstack.balatro.android",
        "com.playstack.balatro",
    };

    private Game() {
    }

    static String[] packages(String kind) {
        return VANILLA.equals(kind) ? VANILLA_PACKAGES : MODDED_PACKAGES;
    }

    static String label(String kind) {
        return VANILLA.equals(kind) ? "VANILLA" : "MODDED";
    }

    /** Package name of the installed build for this kind, or null. */
    static String installed(Context context, String kind) {
        PackageManager manager = context.getPackageManager();
        for (String pkg : packages(kind)) {
            try {
                manager.getPackageInfo(pkg, 0);
                return pkg;
            } catch (PackageManager.NameNotFoundException ignored) {
                // try the next candidate
            } catch (Exception ignored) {
                // a broken package manager entry should not break the list
            }
        }
        return null;
    }

    static String version(Context context, String pkg) {
        if (pkg == null) return "";
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(pkg, 0);
            return info.versionName == null ? String.valueOf(info.versionCode) : info.versionName;
        } catch (Exception error) {
            return "";
        }
    }

    static boolean launch(Activity activity, String kind) {
        PackageManager manager = activity.getPackageManager();
        for (String pkg : packages(kind)) {
            Intent intent = manager.getLaunchIntentForPackage(pkg);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Logs.d("game", "launch " + kind + " → " + pkg);
                try {
                    activity.startActivity(intent);
                    return true;
                } catch (Exception error) {
                    Logs.e("game", "launch failed for " + pkg, error);
                }
            }
        }
        Logs.d("game", "launch " + kind + " → nothing installed");
        return false;
    }
}
