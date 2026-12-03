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
import java.util.List;

/** Setup and config: mods folder, storage access, reporting, diagnostics, about. */
final class SetupPage extends Page {

    private TextView pathText;
    private TextView accessText;
    private TextView autoText;
    private TextView deviceText;
    private TextView featuresText;
    private TextView installsText;

    SetupPage(MainActivity host) {
        super(host);
        build();
    }

    private void build() {
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), skin.dp(24));

        root.addView(skin.title("SETUP"));
        root.addView(skin.section("\u2666 CONFIG"));

        // ---- mods folder
        LinearLayout folderCard = card("MODS FOLDER", "Where installed mods are written.");
        pathText = skin.text("", 10, Skin.CREAM, false);
        pathText.setPadding(0, skin.dp(4), 0, skin.dp(8));
        folderCard.addView(pathText);

        LinearLayout folderButtons = row();
        folderButtons.addView(button("CHOOSE FOLDER", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.pickModsFolder();
                }
            }));
        folderButtons.addView(button("DIRECT PATH", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    pickFolder();
                }
            }), spaced());
        folderCard.addView(folderButtons);

        LinearLayout folderButtons2 = row();
        folderButtons2.addView(button("CUSTOM", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    customFolder();
                }
            }));
        folderButtons2.addView(button("AUTO", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    ModsFolder.clearPath(host);
                    Storage.clear(host);
                    host.modsChanged();
                    fill();
                    host.toast("Back to auto-detection");
                }
            }), spaced());
        LinearLayout.LayoutParams secondRow = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        secondRow.setMargins(0, skin.dp(7), 0, 0);
        folderCard.addView(folderButtons2, secondRow);
        root.addView(folderCard, block());

        // ---- storage access
        LinearLayout accessCard = card("STORAGE ACCESS", "Android/data needs a folder grant.");
        accessText = skin.text("", 10, Skin.MUTED, false);
        accessText.setPadding(0, skin.dp(4), 0, skin.dp(8));
        accessCard.addView(accessText);

        LinearLayout accessButtons = row();
        accessButtons.addView(button("CHOOSE FOLDER", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.pickModsFolder();
                }
            }));
        accessButtons.addView(button("ALL FILES SETTINGS", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.openAllFilesSettings();
                }
            }), spaced());
        accessCard.addView(accessButtons);

        TextView explain = skin.text("Android 11+ blocks writing into another app's Android/data "
            + "folder by path, so all-files access is not enough. CHOOSE FOLDER opens the system "
            + "picker inside the game's folder; pick files/save and allow. Mod Deck then writes "
            + "mods through that grant.", 9, Skin.META, false);
        explain.setPadding(0, skin.dp(9), 0, 0);
        accessCard.addView(explain);
        root.addView(accessCard, block());

        // ---- theme and background
        LinearLayout lookCard = card("TABLE", "Colour deck and the turning background.");
        HorizontalScrollView themeScroll = new HorizontalScrollView(host);
        themeScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout themeRow = row();
        String currentTheme = Theme.current(host).id;
        for (final Theme.Palette palette : Theme.ALL) {
            TextView chip = skin.chip(palette.name, palette.id.equals(currentTheme));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.applyTheme(palette.id);
                }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, skin.dp(6), 0);
            themeRow.addView(chip, params);
        }
        themeScroll.addView(themeRow);
        lookCard.addView(themeScroll);

        TextView background = skin.pill("", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        background.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        background.setTextSize(8.5f);
        background.setText("ROTATING TABLE  " + (Theme.rotating(host) ? "ON" : "OFF"));
        background.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean on = !Theme.rotating(host);
                host.setRotatingBackground(on);
                ((TextView) view).setText("ROTATING TABLE  " + (on ? "ON" : "OFF"));
            }
        });
        LinearLayout.LayoutParams backgroundParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        backgroundParams.setMargins(0, skin.dp(10), 0, 0);
        lookCard.addView(background, backgroundParams);
        if (Features.on(host, Features.THEMES)) root.addView(lookCard, block());

        // ---- features
        LinearLayout featuresCard = card("FEATURES", "Every extra can be switched off without losing data.");
        featuresText = skin.text("", 9.5f, Skin.MUTED, false);
        featuresText.setPadding(0, skin.dp(4), 0, skin.dp(9));
        featuresCard.addView(featuresText);
        featuresCard.addView(button("OPEN FEATURES", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.show("features");
                }
            }));
        root.addView(featuresCard, block());

        // ---- installs
        if (Features.on(host, Features.PARALLEL)) {
            LinearLayout installCard = card("INSTALLS", "How many downloads and unpacks run at once.");
            installsText = skin.pill("", Skin.PANEL, Skin.PANEL, Skin.CREAM);
            installsText.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
            installsText.setTextSize(8.5f);
            installsText.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    int next = Prefs.parallel(host) % 3 + 1;
                    Prefs.setParallel(host, next);
                    fill();
                    host.toast("Running " + next + (next == 1 ? " install at a time" : " installs at a time"));
                }
            });
            installCard.addView(installsText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(installCard, block());
        }

        // ---- data
        LinearLayout dataCard = card("DATA", "What Mod Deck has saved on this phone.");
        LinearLayout dataRow = row();
        dataRow.addView(button("RESET SETTINGS", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmReset();
                }
            }));
        dataRow.addView(button("CLEAR VERSIONS", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Installed.clear(host);
                    host.toast("Recorded versions cleared");
                    fill();
                }
            }), spaced());
        dataCard.addView(dataRow);

        LinearLayout dataRow2 = row();
        dataRow2.addView(button("CLEAR STARS", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Faves.clear(host);
                    host.toast("Every star cleared");
                    fill();
                }
            }));
        dataRow2.addView(button("UNHIDE ALL", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Hidden.clear(host);
                    host.toast("Hidden mods are visible again");
                    fill();
                }
            }), spaced());
        dataRow2.addView(button("CLEAR NOTES", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Notes.clear(host);
                    host.toast("Every note cleared");
                    fill();
                }
            }), spaced());
        LinearLayout.LayoutParams dataParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dataParams.setMargins(0, skin.dp(7), 0, 0);
        dataCard.addView(dataRow2, dataParams);
        root.addView(dataCard, block());

        // ---- reporting
        LinearLayout reportCard = card("BUG REPORTS", "Device info, log and errors go to GitHub.");
        autoText = skin.pill("", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
        autoText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Report.setAutoEnabled(host, !Report.autoEnabled(host));
                fill();
            }
        });
        reportCard.addView(autoText, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tokenLabel = skin.text("GitHub token (fine-grained, Issues: write on "
            + Report.OWNER + "/" + Report.REPO + "). With one saved, crash reports are filed automatically.",
            9.5f, Skin.MUTED, false);
        tokenLabel.setPadding(0, skin.dp(10), 0, skin.dp(6));
        reportCard.addView(tokenLabel);

        final EditText tokenField = new EditText(host);
        tokenField.setHint("github_pat_\u2026");
        tokenField.setTextSize(11);
        tokenField.setSingleLine(true);
        tokenField.setTextColor(Skin.CREAM);
        tokenField.setHintTextColor(0xFF6F8B83);
        tokenField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tokenField.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        tokenField.setPadding(skin.dp(10), skin.dp(8), skin.dp(10), skin.dp(8));
        if (Report.hasToken(host)) tokenField.setText(Report.token(host));
        reportCard.addView(tokenField, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout tokenButtons = row();
        tokenButtons.addView(button("SAVE TOKEN", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Report.setToken(host, tokenField.getText().toString());
                fill();
                host.toast(Report.hasToken(host)
                    ? "Token saved on this device — reports file themselves now."
                    : "Token cleared — reports open on GitHub instead.");
            }
        }));
        tokenButtons.addView(button("REPORT A PROBLEM", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    describeProblem();
                }
            }), spaced());
        LinearLayout.LayoutParams tokenButtonsParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tokenButtonsParams.setMargins(0, skin.dp(8), 0, 0);
        reportCard.addView(tokenButtons, tokenButtonsParams);
        root.addView(reportCard, block());

        // ---- diagnostics
        LinearLayout debugCard = card("DIAGNOSTICS", "Copy these details into an issue if the reporter fails.");
        deviceText = skin.text("", 9.5f, Skin.MUTED, false);
        deviceText.setTypeface(Skin.MONO);
        deviceText.setTextSize(8.5f);
        deviceText.setPadding(0, skin.dp(4), 0, skin.dp(8));
        debugCard.addView(deviceText);
        LinearLayout debugButtons = row();
        debugButtons.addView(button("COPY", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                copy(deviceText.getText().toString());
            }
        }));
        debugButtons.addView(button("OPEN LOGS", Skin.PANEL, Skin.PANEL, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.show("logs");
                }
            }), spaced());
        debugCard.addView(debugButtons);
        root.addView(debugCard, block());

        // ---- about and updates
        LinearLayout aboutCard = card("ABOUT", "");
        TextView about = skin.body("Mod Deck " + Update.installed(host) + " · built as a Balatro deck\n"
            + Report.OWNER + "/" + Report.REPO);
        about.setTextSize(10);
        aboutCard.addView(about);
        LinearLayout aboutButtons = row();
        aboutButtons.addView(button("CHECK FOR UPDATES", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.toast("Checking GitHub for a newer APK\u2026");
                    Update.check(host, false);
                }
            }));
        aboutButtons.addView(button("GITHUB", Skin.RED, Skin.RED_DEEP, Skin.CREAM,
            new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    host.openUrl("https://github.com/" + Report.OWNER + "/" + Report.REPO);
                }
            }), spaced());
        LinearLayout.LayoutParams aboutParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aboutParams.setMargins(0, skin.dp(8), 0, 0);
        aboutCard.addView(aboutButtons, aboutParams);
        root.addView(aboutCard, block());

        scroll.addView(root);
        addView(scroll, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private LinearLayout card(String title, String subtitle) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(13), skin.dp(12), skin.dp(13), skin.dp(13));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 13, 3, Skin.INK));

        TextView heading = skin.text(title, 11, Skin.INK, true);
        heading.setTypeface(Skin.CONDENSED);
        heading.setLetterSpacing(0.06f);
        card.addView(heading);
        if (subtitle.length() > 0) {
            TextView sub = skin.text(subtitle, 9, Skin.META, false);
            sub.setPadding(0, skin.dp(1), 0, skin.dp(6));
            card.addView(sub);
        }
        return card;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout.LayoutParams block() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, skin.dp(10), 0, 0);
        return params;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(skin.dp(7), 0, 0, 0);
        return params;
    }

    private TextView button(String label, int top, int bottom, int color, View.OnClickListener listener) {
        TextView view = skin.pill(label, top, bottom, color);
        view.setTextSize(8.5f);
        view.setOnClickListener(listener);
        return view;
    }

    private void copy(String text) {
        try {
            android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) host.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mod Deck", text));
            host.toast("Copied");
        } catch (Exception error) {
            Logs.e("setup", "clipboard failed", error);
            host.toast("Could not copy");
        }
    }

    private void pickFolder() {
        final List<File> candidates = ModsFolder.candidates();
        final String[] labels = new String[candidates.size()];
        String root = ModsFolder.storageRoot().getAbsolutePath();
        for (int i = 0; i < candidates.size(); i++) {
            File file = candidates.get(i);
            labels[i] = file.getAbsolutePath().replace(root, "") + (file.isDirectory() ? "  \u2713" : "");
        }
        new AlertDialog.Builder(host)
            .setTitle("Direct Mods path")
            .setMessage("Only works where the app can really write (Android 10 and older, or a "
                + "folder you own). On Android 11+ use CHOOSE FOLDER instead.")
            .setItems(labels, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    ModsFolder.setPath(host, candidates.get(which).getAbsolutePath());
                    host.modsChanged();
                    fill();
                    host.toast("Direct path set");
                }
            })
            .show();
    }

    private void customFolder() {
        final EditText input = new EditText(host);
        input.setText(ModsFolder.resolve(host).getAbsolutePath());
        input.setTextSize(11);
        input.setTextColor(Skin.CREAM);
        input.setSingleLine(false);
        new AlertDialog.Builder(host)
            .setTitle("Custom Mods path")
            .setView(input)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String value = input.getText().toString().trim();
                    if (value.length() > 0) {
                        ModsFolder.setPath(host, value);
                        host.modsChanged();
                        fill();
                    }
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void confirmReset() {
        new AlertDialog.Builder(host)
            .setTitle("Reset settings?")
            .setMessage("Turns every feature and switch back to its default and forgets the shop's sort "
                + "and source. Mods, stars, notes and recorded versions stay.")
            .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Prefs.reset(host);
                    Features.reset(host);
                    fill();
                    host.toast("Settings reset");
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void describeProblem() {
        final EditText input = new EditText(host);
        input.setHint("What happened? Steps, mod name, what you expected\u2026");
        input.setHintTextColor(0xFF6F8B83);
        input.setTextColor(Skin.CREAM);
        input.setTextSize(11);
        input.setMinLines(4);
        input.setGravity(Gravity.TOP);
        new AlertDialog.Builder(host)
            .setTitle("Report a problem")
            .setMessage("Device info, the mods folder and the recent log are attached automatically.")
            .setView(input)
            .setPositiveButton("Send", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Report.send(host, "bug", input.getText().toString(), new Report.Listener() {
                        @Override
                        public void done(boolean posted, String message) {
                            host.toast(message);
                        }
                    });
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    @Override
    void onShow() {
        fill();
    }

    @Override
    void refresh() {
        fill();
    }

    private void fill() {
        ModsTarget target = host.target();
        int installed = host.installed().size();
        pathText.setText(target.label() + "\n" + target.mode() + " · " + installed
            + (installed == 1 ? " mod installed" : " mods installed")
            + (target.ready() ? "" : " · not writable"));
        pathText.setTextColor(target.ready() ? Skin.CREAM : Skin.RED_DEEP);

        String modded = Game.installed(host, Game.MODDED);
        accessText.setText(target.ready()
            ? "Ready — mods can be installed." + (modded == null
                ? "\nNo modded build detected yet: create one with Lovely Mobile Maker."
                : "\nModded build: " + modded)
            : "Not writable yet — grant the game's folder with CHOOSE FOLDER.\n"
                + "All-files access alone cannot write into Android/data on Android 11+.");
        accessText.setTextColor(target.ready() ? Skin.META : Skin.RED_DEEP);

        autoText.setText("AUTO-REPORT CRASHES  " + (Report.autoEnabled(host) ? "ON" : "OFF"));
        if (featuresText != null) {
            featuresText.setText(Features.summary(host) + "\n" + Faves.count(host) + " starred · "
                + Hidden.count(host) + " hidden · " + Notes.count(host) + " notes · "
                + Installed.count(host) + " version records");
        }
        if (installsText != null) {
            installsText.setText("RUNNING AT ONCE  " + Prefs.parallel(host));
        }
        deviceText.setText(Device.full(host) + "\nlog: "
            + (Logs.file() == null ? "-" : Logs.file().getAbsolutePath()));
    }
}
