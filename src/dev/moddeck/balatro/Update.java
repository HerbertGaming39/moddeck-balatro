package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;

/** Checks GitHub releases for a newer Mod Deck and installs the APK from inside the app. */
final class Update {

    static final class Info {
        final String version;
        final String url;
        final long size;
        final String page;

        Info(String version, String url, long size, String page) {
            this.version = version;
            this.url = url;
            this.size = size;
            this.page = page;
        }
    }

    private static final String LATEST =
        "https://api.github.com/repos/" + Report.OWNER + "/" + Report.REPO + "/releases/latest";

    private Update() {
    }

    static String installed(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (info.versionName != null) return info.versionName;
        } catch (Exception error) {
            Logs.e("update", "cannot read the installed version", error);
        }
        return MainActivity.VERSION;
    }

    /** Blocking: call from a worker thread. */
    static Info fetch() throws Exception {
        JSONObject root = new JSONObject(Http.getText(LATEST));
        String tag = root.optString("tag_name", "");
        String version = tag.length() > 1 && (tag.charAt(0) == 'v' || tag.charAt(0) == 'V')
            ? tag.substring(1) : tag;
        if (version.length() == 0) version = root.optString("name", "unknown");

        String url = null;
        long size = 0;
        JSONArray assets = root.optJSONArray("assets");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            if (!name.toLowerCase().endsWith(".apk")) continue;
            url = asset.optString("browser_download_url", null);
            size = asset.optLong("size", 0);
            break;
        }
        String page = root.optString("html_url", "https://github.com/" + Report.OWNER + "/" + Report.REPO + "/releases");
        if (url == null || url.length() == 0) throw new Exception("The latest release has no APK attached");
        return new Info(version, url, size, page);
    }

    static boolean isNewer(String remote, String local) {
        return compare(remote, local) > 0;
    }

    private static int compare(String left, String right) {
        String[] a = clean(left).split("\\.");
        String[] b = clean(right).split("\\.");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            int one = i < a.length ? number(a[i]) : 0;
            int two = i < b.length ? number(b[i]) : 0;
            if (one != two) return one > two ? 1 : -1;
        }
        return 0;
    }

    private static String clean(String version) {
        String value = version == null ? "0" : version.trim();
        while (value.length() > 0 && (value.charAt(0) == 'v' || value.charAt(0) == 'V')) {
            value = value.substring(1);
        }
        int dash = value.indexOf('-');
        if (dash > 0) value = value.substring(0, dash);
        return value.length() == 0 ? "0" : value;
    }

    private static int number(String part) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c < '0' || c > '9') break;
            digits.append(c);
        }
        try {
            return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
        } catch (Exception error) {
            return 0;
        }
    }

    private static final String KEY_POSTPONED = "update_postponed";

    private static String postponed(Context context) {
        String value = Storage.prefs(context).getString(KEY_POSTPONED, "");
        return value == null ? "" : value;
    }

    private static void postpone(Context context, String version) {
        Storage.prefs(context).edit().putString(KEY_POSTPONED, version).apply();
        Logs.d("update", "postponed " + version);
    }

    /** Looks for a newer release; silent checks only speak up when one exists. */
    static void check(final MainActivity host, final boolean silent) {
        if (!silent) Storage.prefs(host).edit().remove(KEY_POSTPONED).apply();
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    final Info info = fetch();
                    final String local = installed(host);
                    final boolean newer = isNewer(info.version, local);
                    final boolean skipped = silent && info.version.equals(postponed(host));
                    Logs.d("update", "latest " + info.version + " · installed " + local + " · newer=" + newer
                        + (skipped ? " · postponed" : ""));
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            if (newer && !skipped) offer(host, info);
                            else if (!silent) host.toast("Mod Deck is up to date (" + local + ")");
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("update", "update check failed", error);
                    if (!silent) {
                        Work.ui(new Runnable() {
                            @Override
                            public void run() {
                                host.toast("Could not check for updates — " + safe(error));
                            }
                        });
                    }
                }
            }
        });
    }

    private static String safe(Exception error) {
        String text = error.getMessage();
        return text == null || text.length() == 0 ? error.getClass().getSimpleName() : text;
    }

    static void offer(final MainActivity host, final Info info) {
        String size = info.size > 0 ? "\n" + Downloads.size(info.size) : "";
        new AlertDialog.Builder(host)
            .setTitle("Update " + info.version + " is out")
            .setMessage("You have Mod Deck " + installed(host) + ". The new APK downloads inside the app, "
                + "then Android asks you to install it over this one — your mods and settings stay." + size)
            .setPositiveButton("Download update", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Downloads.enqueueUpdate(info);
                    host.show("downloads");
                }
            })
            .setNeutralButton("Release notes", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    host.openUrl(info.page);
                }
            })
            .setNegativeButton("Later", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    postpone(host, info.version);
                }
            })
            .show();
    }

    /** Hands a downloaded APK to the system installer. */
    static void install(MainActivity host, File apk) {
        if (apk == null || !apk.isFile()) {
            host.toast("The update file is gone — download it again");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean allowed;
            try {
                allowed = host.getPackageManager().canRequestPackageInstalls();
            } catch (Exception error) {
                allowed = true;
            }
            if (!allowed) {
                allowInstallDialog(host);
                return;
            }
        }
        try {
            Uri uri = ApkProvider.uriFor(host, apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            host.startActivity(intent);
            Logs.d("update", "installer opened for " + apk.getAbsolutePath());
        } catch (Exception error) {
            Logs.e("update", "cannot open the installer", error);
            host.toast("No package installer on this device — open " + apk.getAbsolutePath() + " by hand");
        }
    }

    private static void allowInstallDialog(final MainActivity host) {
        new AlertDialog.Builder(host)
            .setTitle("Allow the update to install")
            .setMessage("Android needs permission before Mod Deck can install its own update.\n\n"
                + "Turn on “Allow from this source” for Mod Deck, then come back and tap INSTALL on the "
                + "finished download.")
            .setPositiveButton("Open settings", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + host.getPackageName()));
                        host.startActivity(intent);
                    } catch (Exception error) {
                        Logs.e("update", "cannot open the unknown-sources settings", error);
                        host.toast("Open Settings → Apps → Mod Deck → Install unknown apps");
                    }
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
