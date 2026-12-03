package dev.moddeck.balatro;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.File;
import java.util.Locale;

/** Everything we want in a bug report that the user should not have to type. */
final class Device {

    private Device() {
    }

    static String summary(Context context) {
        return capitalize(Build.MANUFACTURER) + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE
            + " (API " + Build.VERSION.SDK_INT + ")";
    }

    static String appVersion(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Exception error) {
            return "unknown";
        }
    }

    static String full(Context context) {
        StringBuilder out = new StringBuilder();
        out.append("- App: Mod Deck ").append(appVersion(context)).append("\n");
        out.append("- Device: ").append(summary(context)).append("\n");
        out.append("- Brand / product / board: ").append(Build.BRAND).append(" / ").append(Build.PRODUCT)
            .append(" / ").append(Build.BOARD).append("\n");
        out.append("- Hardware: ").append(Build.HARDWARE).append(" · ABI ").append(abi()).append("\n");
        out.append("- Build: ").append(Build.DISPLAY).append(" · ").append(Build.TYPE).append("\n");
        out.append("- Fingerprint: ").append(Build.FINGERPRINT).append("\n");
        out.append("- Locale: ").append(Locale.getDefault()).append("\n");
        out.append("- Screen: ").append(screen(context)).append("\n");
        out.append("- Memory: ").append(memory(context)).append("\n");
        out.append("- Storage: ").append(storage()).append("\n");
        out.append("- Network: ").append(network(context)).append("\n");
        out.append("- Uptime: ").append(human(SystemClock.elapsedRealtime())).append("\n");
        out.append("- All-files access: ").append(ModsFolder.hasAccess() ? "granted" : "NOT granted").append("\n");
        ModsTarget target = ModsTarget.resolve(context);
        out.append("- Mods target: ").append(target.label()).append(" (").append(target.mode())
            .append(target.ready() ? ", writable" : ", NOT writable").append(")\n");
        out.append("- Mods installed: ").append(target.mods().size()).append("\n");
        out.append("- Detected game builds: ").append(builds(context)).append("\n");
        return out.toString();
    }

    private static String builds(Context context) {
        StringBuilder out = new StringBuilder();
        String modded = Game.installed(context, Game.MODDED);
        String vanilla = Game.installed(context, Game.VANILLA);
        out.append("modded=").append(modded == null ? "none" : modded + " " + Game.version(context, modded));
        out.append(", vanilla=").append(vanilla == null ? "none" : vanilla + " " + Game.version(context, vanilla));
        return out.toString();
    }

    private static String abi() {
        if (Build.VERSION.SDK_INT >= 21) {
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis != null && abis.length > 0) return join(abis);
        }
        return Build.CPU_ABI;
    }

    private static String screen(Context context) {
        try {
            DisplayMetrics metrics = new DisplayMetrics();
            WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            manager.getDefaultDisplay().getMetrics(metrics);
            return metrics.widthPixels + "x" + metrics.heightPixels + " px @ " + metrics.densityDpi
                + "dpi (" + Math.round(metrics.widthPixels / metrics.density) + "x"
                + Math.round(metrics.heightPixels / metrics.density) + " dp)";
        } catch (Exception error) {
            return "unknown";
        }
    }

    private static String memory(Context context) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            long total = info.totalMem / (1024 * 1024);
            long free = info.availMem / (1024 * 1024);
            long heap = Runtime.getRuntime().maxMemory() / (1024 * 1024);
            return free + " MB free of " + total + " MB · app heap " + heap + " MB"
                + (info.lowMemory ? " · LOW" : "");
        } catch (Exception error) {
            return "unknown";
        }
    }

    private static String storage() {
        try {
            File root = Environment.getExternalStorageDirectory();
            StatFs stats = new StatFs(root.getAbsolutePath());
            long free = stats.getAvailableBytes() / (1024 * 1024);
            long total = stats.getTotalBytes() / (1024 * 1024);
            return free + " MB free of " + total + " MB";
        } catch (Exception error) {
            return "unknown";
        }
    }

    private static String network(Context context) {
        try {
            ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo info = manager.getActiveNetworkInfo();
            if (info == null || !info.isConnected()) return "offline";
            return info.getTypeName() + (info.getSubtypeName() == null ? "" : " / " + info.getSubtypeName());
        } catch (Exception error) {
            return "unknown";
        }
    }

    private static String join(String[] values) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) out.append(", ");
            out.append(values[i]);
        }
        return out.toString();
    }

    private static String human(long millis) {
        long minutes = millis / 60000;
        long hours = minutes / 60;
        if (hours > 0) return hours + "h " + (minutes % 60) + "m";
        return minutes + "m";
    }

    private static String capitalize(String value) {
        if (value == null || value.length() == 0) return "";
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
