package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LOGS: Mod Deck's own log on one tab, the game's logs on the other.
 *
 * The game tab reads Balatro's working folder (Lovely, SMODS, the game's log) through plain
 * file access or through the granted folder, so a mod failure can be read without a PC.
 */
final class LogsPage extends Page {

    private TextView logText;
    private TextView statusText;
    private ScrollView logScroll;
    private ScrollView gameScroll;
    private LinearLayout gameList;
    private TextView tabApp;
    private TextView tabGame;
    private boolean gameMode;
    private List<GameLogs.LogFile> gameFiles = new ArrayList<GameLogs.LogFile>();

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
                reloadCurrent();
            }
        });
        header.addView(refresh);
        root.addView(header);

        if (Features.on(host, Features.GAME_LOGS)) {
            LinearLayout tabs = new LinearLayout(host);
            tabs.setOrientation(LinearLayout.HORIZONTAL);
            tabs.setPadding(0, skin.dp(9), 0, skin.dp(6));

            tabApp = skin.chip("MOD DECK", true);
            tabApp.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    select(false);
                }
            });
            tabGame = skin.chip("\u2660 GAME LOGS", false);
            tabGame.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    select(true);
                }
            });
            tabs.addView(tabApp);
            LinearLayout.LayoutParams gameParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gameParams.setMargins(skin.dp(6), 0, 0, 0);
            tabs.addView(tabGame, gameParams);
            root.addView(tabs);
        }

        LinearLayout toolbar = new LinearLayout(host);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, skin.dp(6), 0, skin.dp(6));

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
                reloadCurrent();
            }
        }), gap());
        root.addView(toolbar);

        statusText = skin.text("", 9, Skin.MUTED, false);
        statusText.setPadding(0, 0, 0, skin.dp(6));
        root.addView(statusText);

        FrameLayout body = new FrameLayout(host);

        logScroll = new ScrollView(host);
        logScroll.setVerticalScrollBarEnabled(true);
        logText = skin.text("", 9, 0xFFCFE0D4, false);
        logText.setTypeface(Skin.MONO);
        logText.setTextSize(8.5f);
        logText.setTextIsSelectable(true);
        logText.setPadding(skin.dp(9), skin.dp(9), skin.dp(9), skin.dp(9));
        logText.setBackground(skin.box(Skin.PANEL, Skin.DEEP, 10, 2, Skin.PANEL_EDGE));
        logScroll.addView(logText, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        gameScroll = new ScrollView(host);
        gameScroll.setVerticalScrollBarEnabled(false);
        gameScroll.setVisibility(View.GONE);
        gameList = new LinearLayout(host);
        gameList.setOrientation(LinearLayout.VERTICAL);
        gameList.setPadding(0, 0, 0, skin.dp(16));
        gameScroll.addView(gameList, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        body.addView(logScroll, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(gameScroll, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(body, new LinearLayout.LayoutParams(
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

    // ---------------------------------------------------------------- tabs

    @Override
    void onShow() {
        reloadCurrent();
    }

    private void select(boolean game) {
        gameMode = game;
        if (tabApp != null) styleTab(tabApp, !game);
        if (tabGame != null) styleTab(tabGame, game);
        logScroll.setVisibility(game ? View.GONE : View.VISIBLE);
        gameScroll.setVisibility(game ? View.VISIBLE : View.GONE);
        Logs.d("logs", game ? "game log tab" : "mod deck log tab");
        reloadCurrent();
    }

    private void styleTab(TextView view, boolean active) {
        view.setBackground(skin.chip("", active).getBackground());
        view.setTextColor(active ? Skin.INK : Skin.MUTED);
    }

    private void reloadCurrent() {
        if (gameMode) {
            loadGameLogs();
        } else {
            showTail(true);
        }
    }

    private void showTail(boolean toBottom) {
        logText.setText(Logs.tail(28000));
        int crashes = Logs.crashes().length;
        statusText.setText("Mod Deck " + MainActivity.VERSION + " · " + Device.summary(host)
            + " · " + crashes + (crashes == 1 ? " crash file" : " crash files")
            + " · log " + (Logs.file() == null ? "-" : Logs.file().getName()));
        if (toBottom) {
            logScroll.post(new Runnable() {
                @Override
                public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    // ----------------------------------------------------------- game logs

    private void loadGameLogs() {
        statusText.setText("Looking for Balatro's logs…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<GameLogs.LogFile> found = GameLogs.find(host);
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        gameFiles = found;
                        paintGameList();
                    }
                });
            }
        });
    }

    private void paintGameList() {
        gameList.removeAllViews();
        statusText.setText(gameFiles.isEmpty()
            ? "No game log found · checked Android/data/<game>/files and the granted folder"
            : gameFiles.size() + (gameFiles.size() == 1 ? " game log found" : " game logs found")
                + " · tap one to read it");

        if (gameFiles.isEmpty()) {
            TextView empty = skin.body("Balatro's build keeps its working files in\n"
                + "Android/data/<game>/files.\n\n"
                + "Launch the modded build once, then tap RELOAD. If this phone blocks that folder, "
                + "grant it in SETUP → CHOOSE FOLDER and the granted folder is searched too.");
            empty.setPadding(skin.dp(4), skin.dp(14), skin.dp(4), skin.dp(14));
            gameList.addView(empty);
            return;
        }

        List<GameLogs.LogFile> ordered = new ArrayList<GameLogs.LogFile>(gameFiles);
        Collections.sort(ordered, new java.util.Comparator<GameLogs.LogFile>() {
            @Override
            public int compare(GameLogs.LogFile left, GameLogs.LogFile right) {
                return left.name.compareToIgnoreCase(right.name);
            }
        });

        for (final GameLogs.LogFile file : ordered) {
            LinearLayout card = new LinearLayout(host);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(skin.dp(11), skin.dp(9), skin.dp(11), skin.dp(9));
            card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 11, 2, Skin.INK));

            TextView name = skin.text(file.name.toUpperCase(), 10.5f, Skin.INK, true);
            name.setTypeface(Skin.CONDENSED);
            name.setMaxLines(1);

            TextView meta = skin.text(file.meta() + (file.where.length() > 0 ? " · " + file.where : ""),
                8.5f, Skin.META, false);
            meta.setMaxLines(2);

            card.addView(name);
            card.addView(meta);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    openLog(file);
                }
            });

            LinearLayout wrap = new LinearLayout(host);
            wrap.setPadding(0, 0, 0, skin.dp(7));
            wrap.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            gameList.addView(wrap);
        }
    }

    private void openLog(final GameLogs.LogFile file) {
        statusText.setText("Reading " + file.name + "…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                final String text = GameLogs.read(host, file, 20000);
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        statusText.setText(file.name + " · " + file.meta());
                        showLogDialog(file, text);
                    }
                });
            }
        });
    }

    private void showLogDialog(final GameLogs.LogFile file, final String text) {
        String shown = text.length() > 7000 ? text.substring(text.length() - 7000) : text;
        AlertDialog.Builder builder = new AlertDialog.Builder(host)
            .setTitle(file.name)
            .setMessage(shown.trim().length() == 0 ? "(this log is empty)" : shown)
            .setPositiveButton("Close", null)
            .setNeutralButton("Copy", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    copyText(text, "Game log copied");
                }
            });
        if (Features.on(host, Features.CRASH)) {
            builder.setNegativeButton("Explain", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Crash.Diagnosis diagnosis = Crash.analyse(text);
                    Logs.d("crash", "explained game log " + file.name);
                    new AlertDialog.Builder(host)
                        .setTitle("What " + file.name + " says")
                        .setMessage(Crash.format(diagnosis))
                        .setPositiveButton("OK", null)
                        .show();
                }
            });
        }
        builder.show();
    }

    // ------------------------------------------------------------- reports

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
        copyText(logText.getText().toString(), "Log copied");
    }

    private void copyText(String text, String done) {
        try {
            android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mod Deck log", text));
            host.toast(done);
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

                ModsTarget target = host.target();
                Logs.d("diag", "mods " + target.label() + " · " + target.mode()
                    + " · ready=" + target.ready()
                    + " · all-files=" + ModsFolder.hasAccess()
                    + " · modded build=" + Game.installed(host, Game.MODDED));
                boolean wrote = target.probe();
                Logs.d("diag", "write test " + (wrote ? "ok" : "FAILED"));

                List<GameLogs.LogFile> logs = GameLogs.find(host);
                Logs.d("diag", "game logs " + logs.size() + " · " + (logs.isEmpty() ? "none" : logs.get(0).reading()));

                Logs.d("diag", "packages seen " + host.detectedBuilds());
                Logs.d("diag", "free heap " + (Runtime.getRuntime().freeMemory() / (1024 * 1024)) + " MB");
                Logs.d("diag", "=== checks done in " + (System.currentTimeMillis() - started) + "ms ===");
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        reloadCurrent();
                    }
                });
            }
        });
    }
}
