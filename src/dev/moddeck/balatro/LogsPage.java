package dev.moddeck.balatro;

import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

/** The debugger: live log, self checks, crash files and the report button. */
final class LogsPage extends Page {

    private TextView logText;
    private TextView statusText;
    private ScrollView scroll;

    LogsPage(MainActivity host) {
        super(host);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), skin.dp(10));

        LinearLayout header = new LinearLayout(host);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(host);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titles.addView(skin.title("LOGS"));
        titles.addView(skin.section("\u2605 DEBUGGER"));
        header.addView(titles);

        TextView refresh = skin.pill("RELOAD", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        refresh.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showTail(true);
            }
        });
        header.addView(refresh);
        root.addView(header);

        LinearLayout toolbar = new LinearLayout(host);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, skin.dp(9), 0, skin.dp(8));

        toolbar.addView(action("SEND", Skin.RED, Skin.RED_DEEP, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sendReport();
            }
        }));
        toolbar.addView(action("CHECKS", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runChecks();
            }
        }), gap());
        toolbar.addView(action("COPY", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                copy();
            }
        }), gap());
        toolbar.addView(action("CLEAR", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Logs.clear();
                showTail(true);
            }
        }), gap());
        root.addView(toolbar);

        statusText = skin.text("", 9, Skin.MUTED, false);
        statusText.setPadding(0, 0, 0, skin.dp(6));
        root.addView(statusText);

        scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(true);
        logText = skin.text("", 9, 0xFFCFE0D4, false);
        logText.setTypeface(Skin.MONO);
        logText.setTextSize(8.5f);
        logText.setTextIsSelectable(true);
        logText.setPadding(skin.dp(9), skin.dp(9), skin.dp(9), skin.dp(9));
        logText.setBackground(skin.box(Skin.PANEL, Skin.DEEP, 10, 2, Skin.PANEL_EDGE));
        scroll.addView(logText, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextView action(String label, int top, int bottom, int color, View.OnClickListener listener) {
        TextView view = skin.pill(label, top, bottom, color);
        view.setTextSize(8.5f);
        view.setPadding(skin.dp(9), skin.dp(8), skin.dp(9), skin.dp(8));
        view.setOnClickListener(listener);
        return view;
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(skin.dp(6), 0, 0, 0);
        return params;
    }

    @Override
    void onShow() {
        showTail(true);
    }

    private void showTail(boolean toBottom) {
        String text = Logs.tail(28000);
        logText.setText(text);
        int crashes = Logs.crashes().length;
        statusText.setText("Mod Deck " + MainActivity.VERSION + " · " + Device.summary(host)
            + " · " + crashes + (crashes == 1 ? " crash file" : " crash files")
            + " · log " + (Logs.file() == null ? "-" : Logs.file().getName()));
        if (toBottom) {
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    scroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    private void sendReport() {
        String crash = "";
        File[] crashes = Logs.crashes();
        if (crashes.length > 0) crash = Logs.read(crashes[crashes.length - 1], 4000);
        String detail = crash.length() > 0 ? crash : "Report sent from the logs screen. Nothing specific typed.";
        Logs.d("logs", "manual report, crash files=" + crashes.length);
        Report.send(host, "bug", detail, new Report.Listener() {
            @Override
            public void done(boolean posted, String message) {
                host.toast(message);
                showTail(true);
            }
        });
    }

    private void copy() {
        try {
            android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mod Deck log", logText.getText()));
            host.toast("Log copied");
        } catch (Exception error) {
            Logs.e("logs", "clipboard failed", error);
            host.toast("Could not copy");
        }
    }

    /** Endpoint + folder + package self checks, written to the same log. */
    private void runChecks() {
        Logs.d("diag", "=== checks start ===");
        statusText.setText("Running checks…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                long started = System.currentTimeMillis();
                try {
                    Sources.Page page = Sources.gameBananaPage(1);
                    Logs.d("diag", "GameBanana ok · " + page.mods.size() + " mods");
                } catch (Exception error) {
                    Logs.e("diag", "GameBanana failed", error);
                }
                try {
                    List<Mod> found = Sources.githubSearch("cryptid");
                    Logs.d("diag", "GitHub ok · " + found.size() + " results");
                } catch (Exception error) {
                    Logs.e("diag", "GitHub failed", error);
                }
                try {
                    List<Mod> packages = Sources.thunderstoreList();
                    Logs.d("diag", "Thunderstore ok · " + packages.size() + " packages");
                } catch (Exception error) {
                    Logs.e("diag", "Thunderstore failed", error);
                }

                File dir = host.modsDir();
                Logs.d("diag", "mods dir " + dir.getAbsolutePath() + " exists=" + dir.isDirectory()
                    + " access=" + ModsFolder.hasAccess());
                File probe = new File(dir, ".moddeck-probe");
                boolean wrote = false;
                try {
                    if (!dir.isDirectory()) dir.mkdirs();
                    wrote = probe.createNewFile() || probe.exists();
                } catch (Exception error) {
                    Logs.e("diag", "cannot write into the Mods folder", error);
                }
                Logs.d("diag", "write test " + (wrote ? "ok" : "FAILED"));
                Probe.delete(probe);

                Logs.d("diag", "packages seen " + host.detectedBuilds());
                Logs.d("diag", "free heap " + (Runtime.getRuntime().freeMemory() / (1024 * 1024)) + " MB");
                Logs.d("diag", "=== checks done in " + (System.currentTimeMillis() - started) + "ms ===");
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        showTail(true);
                    }
                });
            }
        });
    }

    private static final class Probe {
        static void delete(File file) {
            try {
                if (file != null && file.exists()) file.delete();
            } catch (Exception ignored) {
                // best effort
            }
        }
    }
}
