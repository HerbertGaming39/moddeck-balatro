package dev.moddeck.balatro;

import android.content.Context;
import android.os.Environment;
import android.os.StatFs;

import java.util.ArrayList;
import java.util.List;

/**
 * The LIBRARY → DIAGNOSE checks: the things that actually break mod installs, in the order
 * they break them. Every line carries a verdict, the detail behind it and the screen that
 * fixes it.
 *
 * Blocking: call from a worker thread.
 */
final class Health {

    static final class Check {
        final String label;
        final boolean ok;
        final String detail;
        final String action;

        Check(String label, boolean ok, String detail, String action) {
            this.label = label;
            this.ok = ok;
            this.detail = detail;
            this.action = action;
        }
    }

    private Health() {
    }

    static List<Check> run(Context context) {
        List<Check> checks = new ArrayList<Check>();
        ModsTarget target = ModsTarget.resolve(context);

        boolean wrote = target.probe();
        checks.add(new Check("Mods folder writable", wrote,
            target.label() + "\n" + target.mode() + (wrote ? " · write test passed" : " · write test FAILED"),
            wrote ? "" : "setup"));

        String modded = Game.installed(context, Game.MODDED);
        checks.add(new Check("Modded Balatro installed", modded != null,
            modded == null ? "No Lovely Mobile Maker / unofficial build found. Build the APK, install it, then launch it from PLAY."
                : modded + (Game.version(context, modded).length() > 0 ? " · " + Game.version(context, modded) : ""),
            modded == null ? "play" : ""));

        String vanilla = Game.installed(context, Game.VANILLA);
        checks.add(new Check("Vanilla Balatro installed", vanilla != null,
            vanilla == null ? "The Play Store build is not installed. Not needed for mods." : vanilla,
            ""));

        int mods = target.mods().size();
        checks.add(new Check("Mods installed", mods > 0,
            mods == 0 ? "The Mods folder is empty. Install something from SHOP."
                : mods + (mods == 1 ? " mod in Mods/" : " mods in Mods/"),
            mods == 0 ? "shop" : ""));

        List<GameLogs.LogFile> logs = GameLogs.find(context);
        checks.add(new Check("Game logs reachable", !logs.isEmpty(),
            logs.isEmpty() ? "No Balatro log found in Android/data/<game>/files. Launch the game once, then check again."
                : logs.size() + (logs.size() == 1 ? " log file found" : " log files found")
                    + " · newest " + logs.get(0).name,
            logs.isEmpty() ? "logs" : ""));

        int tracked = Installed.count(context);
        checks.add(new Check("Version records", true,
            tracked == 0 ? "No installs recorded yet (mods installed before 2.0 have no version)."
                : tracked + (tracked == 1 ? " mod has a recorded version" : " mods have recorded versions")
                    + " · " + Installed.all(context).size() + " entries",
            ""));

        boolean online;
        String networkDetail;
        try {
            Http.getText("https://api.github.com/rate_limit");
            online = true;
            networkDetail = "GitHub, GameBanana and Thunderstore all use this connection.";
        } catch (Exception error) {
            online = false;
            networkDetail = "No usable connection: " + (error.getMessage() == null ? error.toString() : error.getMessage());
        }
        checks.add(new Check("Catalogue reachable", online, networkDetail, ""));

        checks.add(new Check("Free storage", free() > 200L * 1024 * 1024,
            free() / (1024 * 1024) + " MB free on this device. A big mod needs room for its zip too.",
            ""));

        return checks;
    }

    private static long free() {
        try {
            StatFs stats = new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath());
            return stats.getAvailableBytes();
        } catch (Exception error) {
            return 0;
        }
    }

    static String score(List<Check> checks) {
        int ok = 0;
        for (Check check : checks) {
            if (check.ok) ok++;
        }
        return ok + " of " + checks.size() + " checks passed";
    }
}
