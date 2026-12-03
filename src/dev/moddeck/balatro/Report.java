package dev.moddeck.balatro;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds a complete bug report (device, game builds, mods folder, recent log, crash text) and
 * files it as a GitHub issue.
 *
 * With a token saved in Setup the issue is POSTed straight to the API — no taps at all.
 * Without a token GitHub refuses anonymous issues, so the same report opens in the browser
 * with the title and body already filled in.
 */
final class Report {

    static final String OWNER = "HerbertGaming39";
    static final String REPO = "moddeck-balatro";
    private static final String PREFS = "moddeck";
    private static final String KEY_TOKEN = "gh_token";
    private static final String KEY_AUTO = "auto_report";

    interface Listener {
        void done(boolean posted, String message);
    }

    private Report() {
    }

    static boolean autoEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO, true);
    }

    static void setAutoEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO, enabled).apply();
        Logs.d("report", "auto report " + (enabled ? "on" : "off"));
    }

    static String token(Context context) {
        String value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TOKEN, "");
        return value == null ? "" : value.trim();
    }

    static boolean hasToken(Context context) {
        return token(context).length() > 10;
    }

    static void setToken(Context context, String value) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TOKEN, value == null ? "" : value.trim()).apply();
        Logs.d("report", "issue token " + (hasToken(context) ? "saved" : "cleared"));
    }

    static String title(Context context, String kind) {
        String stamp = android.text.format.DateFormat.format("MM-dd HH:mm", System.currentTimeMillis()).toString();
        return "[" + kind + "] Mod Deck " + Device.appVersion(context) + " on " + Build0.model() + " · " + stamp;
    }

    static String body(Context context, String kind, String detail, int logChars) {
        StringBuilder out = new StringBuilder();
        out.append("**").append(kind.toUpperCase()).append("** reported from the app.\n\n");
        if (detail != null && detail.trim().length() > 0) {
            out.append("### What happened\n```\n").append(detail.trim()).append("\n```\n\n");
        }
        out.append("### Device and app\n").append(Device.full(context)).append("\n");
        ModsTarget target = ModsTarget.resolve(context);
        out.append("### Storage\n- Mods target: ").append(target.label())
            .append(" (").append(target.mode())
            .append(target.ready() ? ", writable" : ", NOT writable").append(")\n\n");
        out.append("### Installed mods\n");
        java.util.List<String> installed = target.mods();
        if (installed.isEmpty()) {
            out.append("- (none)\n");
        } else {
            for (String name : installed) out.append("- ").append(name).append("\n");
        }
        out.append("\n");
        if (logChars > 0) {
            out.append("### Recent log\n```\n").append(Logs.tail(logChars)).append("\n```\n\n");
        }
        out.append("---\n<sub>filed by Mod Deck's built-in reporter</sub>\n");
        return out.toString();
    }

    static void send(final Activity activity, final String kind, final String detail, final Listener listener) {
        final String title = title(activity, kind);
        final String token = token(activity);
        // The browser composer carries the whole report in the URL, so it gets a short log.
        final String body = body(activity, kind, detail, token.length() > 10 ? 12000 : 2200);
        Logs.d("report", "send " + kind + " · token=" + (token.length() > 10 ? "yes" : "no")
            + " · " + body.length() + " chars");

        if (token.length() <= 10) {
            openComposer(activity, title, body, listener);
            return;
        }

        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject payload = new JSONObject();
                    payload.put("title", title);
                    payload.put("body", body);
                    org.json.JSONArray labels = new org.json.JSONArray();
                    labels.put("bug");
                    labels.put("auto-report");
                    payload.put("labels", labels);

                    Map<String, String> headers = new LinkedHashMap<String, String>();
                    headers.put("Authorization", "Bearer " + token);
                    String response = Http.postJson("https://api.github.com/repos/" + OWNER + "/" + REPO + "/issues",
                        payload.toString(), headers);
                    JSONObject created = new JSONObject(response);
                    final String url = created.optString("html_url", "");
                    final int number = created.optInt("number", 0);
                    Logs.d("report", "issue #" + number + " created " + url);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            if (listener != null) {
                                listener.done(true, "Report sent to GitHub as issue #" + number + ".");
                            }
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("report", "issue creation failed", error);
                    final String reason = error.getMessage() == null ? error.toString() : error.getMessage();
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            if (listener != null) {
                                listener.done(false, "GitHub refused the report (" + reason
                                    + "). Opening it in the browser instead.");
                            }
                            openComposer(activity, title, body, null);
                        }
                    });
                }
            }
        });
    }

    private static void openComposer(Activity activity, String title, String body, final Listener listener) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(issueUrl(title, body)));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
            Logs.d("report", "opened issue composer");
            if (listener != null) {
                listener.done(false, "Report filled in on GitHub — tap Submit issue to post it.");
            }
        } catch (Exception error) {
            Logs.e("report", "no browser for the issue composer", error);
            if (listener != null) listener.done(false, "No browser found to open the report.");
        }
    }

    static String issueUrl(String title, String body) {
        return "https://github.com/" + OWNER + "/" + REPO + "/issues/new?labels=bug&title="
            + encode(title) + "&body=" + encode(body);
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (Exception error) {
            return "";
        }
    }

    /** Small shim so Report does not depend on android.os.Build details directly. */
    private static final class Build0 {
        static String model() {
            return android.os.Build.MODEL == null ? "Android" : android.os.Build.MODEL;
        }
    }
}
