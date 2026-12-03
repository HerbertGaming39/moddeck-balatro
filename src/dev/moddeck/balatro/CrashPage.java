package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * CRASH: the newest crash file explained in plain English, a paste-a-log box for logs that
 * arrive from Discord, and the two fixes people actually need (turn mods off, send a report).
 */
final class CrashPage extends Page {

    private LinearLayout causesBox;
    private TextView status;
    private TextView summary;
    private TextView detail;
    private TextView frame;
    private String latestText = "";
    private String latestName = "";

    CrashPage(MainActivity host) {
        super(host);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), 0);

        LinearLayout header = new LinearLayout(host);
        header.setOrientation(LinearLayout.VERTICAL);
        header.addView(skin.title("CRASH"));
        header.addView(skin.section("\u26A0 CRASH EXPLAINER"));
        root.addView(header);

        HorizontalScrollView tools = new HorizontalScrollView(host);
        tools.setHorizontalScrollBarEnabled(false);
        LinearLayout toolbar = new LinearLayout(host);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, skin.dp(10), 0, skin.dp(8));

        toolbar.addView(pill("PASTE A LOG", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                paste();
            }
        }));
        toolbar.addView(pill("VIEW RAW", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                raw();
            }
        }), gap());
        toolbar.addView(pill("REPORT", Skin.RED, Skin.RED_DEEP, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                report();
            }
        }), gap());
        toolbar.addView(pill("DELETE", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                deleteCrashes();
            }
        }), gap());
        tools.addView(toolbar);
        root.addView(tools);

        status = skin.text("", 9, Skin.MUTED, false);
        status.setPadding(0, 0, 0, skin.dp(8));
        root.addView(status);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, 0, 0, skin.dp(20));

        // what happened
        LinearLayout what = card("WHAT HAPPENED", "The newest crash report, decoded.");
        summary = skin.text("", 11, Skin.INK, true);
        summary.setTypeface(Skin.CONDENSED);
        summary.setPadding(0, skin.dp(4), 0, skin.dp(6));
        what.addView(summary);

        detail = skin.text("", 9.5f, Skin.META, false);
        detail.setPadding(0, 0, 0, skin.dp(6));
        what.addView(detail);

        frame = skin.text("", 8.5f, Skin.META, false);
        frame.setTypeface(Skin.MONO);
        frame.setPadding(0, 0, 0, skin.dp(6));
        what.addView(frame);

        causesBox = new LinearLayout(host);
        causesBox.setOrientation(LinearLayout.VERTICAL);
        what.addView(causesBox);
        content.addView(what, block());

        // how to narrow it down
        LinearLayout help = card("HOW TO NARROW IT DOWN", "When the log names a mod but not which one.");
        help.addView(skin.body("1. LIBRARY → MODS OFF, then start Balatro. If it runs, the game is fine and a mod is not."
            + "\n\n2. MODS ON with half the mods. Still fine? The other half holds the culprit."
            + "\n\n3. When one mod is left, open its VERSIONS and install the build that matched your game version."
            + "\n\n4. Packs make this fast: keep a known-good pack and switch to it when testing."));
        content.addView(help, block());

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ------------------------------------------------------------------ data

    @Override
    void onShow() {
        if (!Features.on(host, Features.CRASH)) {
            status.setText("The crash explainer is switched off in FEATURES.");
            summary.setText("CRASH EXPLAINER IS OFF");
            detail.setText("Turn it back on in FEATURES to decode crash logs here.");
            frame.setText("");
            causesBox.removeAllViews();
            return;
        }
        load();
    }

    private void load() {
        File[] crashes = Logs.crashes();
        if (crashes.length == 0) {
            latestText = "";
            latestName = "";
            status.setText("No crash file on this phone · " + Logs.crashes().length + " saved");
            summary.setText("NO CRASH SAVED");
            detail.setText("Mod Deck did not crash, or the crash file was already sent. Balatro's own logs "
                + "live in LOGS → GAME LOGS; a log from anywhere else can be pasted with PASTE A LOG.");
            frame.setText("");
            causesBox.removeAllViews();
            return;
        }
        final File newest = crashes[crashes.length - 1];
        latestName = newest.getName();
        status.setText(crashes.length + (crashes.length == 1 ? " crash file" : " crash files")
            + " · newest " + newest.getName());
        Work.io(new Runnable() {
            @Override
            public void run() {
                final String text = Logs.read(newest, 24000);
                final Crash.Diagnosis diagnosis = Crash.analyse(text);
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        latestText = text;
                        render(diagnosis);
                    }
                });
            }
        });
    }

    private void render(Crash.Diagnosis diagnosis) {
        summary.setText(diagnosis.summary.toUpperCase());
        detail.setText(diagnosis.exception.length() > 0
            ? "Exception: " + diagnosis.exception
            : "No exception line in the log — it may have been killed by Android itself.");
        frame.setText(diagnosis.frame.length() > 0 ? diagnosis.frame : "");

        causesBox.removeAllViews();
        int index = 1;
        for (Crash.Cause cause : diagnosis.causes) {
            causesBox.addView(causeCard(index++, cause));
        }
    }

    private View causeCard(int index, final Crash.Cause cause) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(10), skin.dp(9), skin.dp(10), skin.dp(10));
        card.setBackground(skin.box(0xFFFFF3D2, Skin.CREAM, 10, 2, Skin.INK));

        TextView title = skin.text(index + ". " + cause.title.toUpperCase(), 10.5f, Skin.INK, true);
        title.setTypeface(Skin.CONDENSED);
        card.addView(title);

        TextView plain = skin.text(cause.plain, 9, Skin.META, false);
        plain.setPadding(0, skin.dp(3), 0, skin.dp(5));
        card.addView(plain);

        TextView fix = skin.text("FIX  " + cause.fix, 9, Skin.RED_DEEP, false);
        fix.setPadding(0, 0, 0, 0);
        card.addView(fix);

        if (cause.action.length() > 0) {
            TextView button = skin.pill("OPEN " + cause.action.toUpperCase(), Skin.PANEL, Skin.PANEL, Skin.CREAM);
            button.setTextSize(8);
            button.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 8, 2, Skin.PANEL_EDGE));
            button.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.show(cause.action);
                }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, skin.dp(7), 0, 0);
            card.addView(button, params);
        }

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, 0, 0, skin.dp(7));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    // --------------------------------------------------------------- actions

    private void paste() {
        final EditText input = new EditText(host);
        input.setHint("Paste the crash text or stack trace here…");
        input.setHintTextColor(0xFF6F8B83);
        input.setTextColor(Skin.CREAM);
        input.setTextSize(10.5f);
        input.setTypeface(Skin.MONO);
        input.setMinLines(6);
        input.setGravity(Gravity.TOP);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        new AlertDialog.Builder(host)
            .setTitle("Paste a crash log")
            .setMessage("Anything works: a Lovely log, an SMODS error, an Android crash dialog.")
            .setView(input)
            .setPositiveButton("Explain", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String text = input.getText().toString();
                    if (text.trim().length() < 8) {
                        host.toast("Paste a bit more of the log");
                        return;
                    }
                    Crash.Diagnosis diagnosis = Crash.analyse(text);
                    Logs.d("crash", "explained a pasted log (" + text.length() + " chars)");
                    new AlertDialog.Builder(host)
                        .setTitle("What this log says")
                        .setMessage(Crash.format(diagnosis))
                        .setPositiveButton("OK", null)
                        .show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void raw() {
        if (latestText.length() == 0) {
            host.toast("No crash file to show");
            return;
        }
        new AlertDialog.Builder(host)
            .setTitle(latestName)
            .setMessage(latestText.length() > 6000 ? latestText.substring(0, 6000) + "\n…(cut)" : latestText)
            .setPositiveButton("Close", null)
            .setNeutralButton("Copy", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    copy(latestText);
                }
            })
            .show();
    }

    private void report() {
        String detail = latestText.length() > 0 ? latestText
            : "Crash screen opened; no crash file on the device.";
        Report.send(host, "crash", detail, new Report.Listener() {
            @Override
            public void done(boolean posted, String message) {
                host.toast(message);
            }
        });
    }

    private void deleteCrashes() {
        File[] crashes = Logs.crashes();
        if (crashes.length == 0) {
            host.toast("There is no crash file to delete");
            return;
        }
        int removed = 0;
        for (File file : crashes) {
            if (file.delete()) removed++;
        }
        Logs.d("crash", "deleted " + removed + " crash file(s)");
        host.toast(removed + (removed == 1 ? " crash file deleted" : " crash files deleted"));
        load();
    }

    private void copy(String text) {
        try {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                host.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mod Deck crash", text));
            host.toast("Crash log copied");
        } catch (Exception error) {
            Logs.e("crash", "clipboard failed", error);
            host.toast("Could not copy");
        }
    }

    // ------------------------------------------------------------------ ui

    private TextView pill(String label, int top, int bottom, int color, View.OnClickListener listener) {
        TextView view = skin.pill(label, top, bottom, color);
        view.setTextSize(8);
        view.setPadding(skin.dp(9), skin.dp(8), skin.dp(9), skin.dp(8));
        if (top == Skin.PANEL) view.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 8, 2, Skin.PANEL_EDGE));
        view.setOnClickListener(listener);
        return view;
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(skin.dp(6), 0, 0, 0);
        return params;
    }

    private LinearLayout card(String title, String subtitle) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(11), skin.dp(12), skin.dp(12));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 13, 3, Skin.INK));

        TextView heading = skin.text(title, 11, Skin.INK, true);
        heading.setTypeface(Skin.CONDENSED);
        heading.setLetterSpacing(0.05f);
        card.addView(heading);

        TextView sub = skin.text(subtitle, 9, Skin.META, false);
        sub.setPadding(0, skin.dp(1), 0, skin.dp(4));
        card.addView(sub);
        return card;
    }

    private LinearLayout.LayoutParams block() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, skin.dp(10));
        return params;
    }
}
