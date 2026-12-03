package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * LIBRARY: what is in Mods right now, with the version it came from, a way back to the
 * previous build, notes, updates, safe mode, a diagnosis and whole-folder backups.
 */
final class LibraryPage extends Page {

    private TextView pathText;
    private TextView packPill;
    private TextView modsPill;
    private TextView statusText;
    private LinearLayout body;
    private ScrollView scroll;

    private final Map<String, Integer> counts = new HashMap<String, Integer>();
    private final Map<String, Installed.Entry> entries = new HashMap<String, Installed.Entry>();
    private final Map<String, String> notes = new HashMap<String, String>();
    private final Map<String, Integer> backupCounts = new HashMap<String, Integer>();
    private final Map<String, Versions.Release> updates = new HashMap<String, Versions.Release>();
    private List<Backups.Backup> backups = new ArrayList<Backups.Backup>();
    private List<Health.Check> checks = new ArrayList<Health.Check>();
    private boolean searching;

    LibraryPage(MainActivity host) {
        super(host);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), 0);

        LinearLayout header = new LinearLayout(host);
        header.setOrientation(LinearLayout.VERTICAL);
        header.addView(skin.title("LIBRARY"));
        header.addView(skin.section("\u2663 INSTALLED MODS"));
        root.addView(header);

        HorizontalScrollView toolbarScroll = new HorizontalScrollView(host);
        toolbarScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout toolbar = new LinearLayout(host);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(0, skin.dp(10), 0, skin.dp(6));

        toolbar.addView(pill("REFRESH", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                reload();
            }
        }));
        toolbar.addView(pill("PICK FOLDER", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.pickModsFolder();
            }
        }), gap());

        packPill = pill("PACKS", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.show("packs");
            }
        });
        toolbar.addView(packPill, gap());

        modsPill = pill("", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                toggleMods();
            }
        });
        toolbar.addView(modsPill, gap());
        toolbarScroll.addView(toolbar);
        root.addView(toolbarScroll);

        pathText = skin.text("", 9.5f, Skin.MUTED, false);
        pathText.setPadding(0, skin.dp(2), 0, skin.dp(6));
        root.addView(pathText);

        HorizontalScrollView actionScroll = new HorizontalScrollView(host);
        actionScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, 0, 0, skin.dp(6));

        if (Features.on(host, Features.HEALTH)) {
            actions.addView(pill("DIAGNOSE", Skin.BLUE, Skin.BLUE_DEEP, Skin.CREAM, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    diagnose();
                }
            }));
        }
        if (Features.on(host, Features.UPDATE_SCAN)) {
            actions.addView(pill("CHECK UPDATES", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    checkUpdates();
                }
            }), gap());
        }
        if (Features.on(host, Features.BACKUP)) {
            actions.addView(pill("BACKUP NOW", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    backupNow();
                }
            }), gap());
        }
        actionScroll.addView(actions);
        root.addView(actionScroll);

        statusText = skin.text("", 9, Skin.GOLD_DEEP, false);
        statusText.setPadding(0, 0, 0, skin.dp(6));
        root.addView(statusText);

        scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, skin.dp(20));
        scroll.addView(body, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ---------------------------------------------------------------- load

    @Override
    void onShow() {
        reload();
    }

    @Override
    void refresh() {
        reload();
    }

    /** Lists the folder, the versions and the notes on a worker thread. */
    private void reload() {
        final ModsTarget target = host.target();
        packPill.setText("PACKS: " + Packs.active(host).toUpperCase(Locale.US));
        paintModsPill();
        pathText.setText(target.label() + "\n" + target.mode() + (target.ready() ? "" : " · not writable"));
        pathText.setTextColor(target.ready() ? Skin.MUTED : Skin.RED_DEEP);

        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<String> installed = target.mods();
                final Map<String, Integer> found = new HashMap<String, Integer>();
                for (String name : installed) {
                    found.put(name, target.files(name));
                }
                final Map<String, Installed.Entry> known = new HashMap<String, Installed.Entry>();
                final Map<String, String> savedNotes = new HashMap<String, String>();
                for (Installed.Entry entry : Installed.all(host)) {
                    if (entry.folder.length() == 0) continue;
                    known.put(entry.folder.toLowerCase(Locale.US), entry);
                    String note = Notes.get(host, entry.key);
                    if (note.length() > 0) savedNotes.put(entry.key, note);
                }
                for (String name : installed) {
                    String key = "folder:" + name.toLowerCase(Locale.US);
                    if (known.containsKey(name.toLowerCase(Locale.US))) continue;
                    String note = Notes.get(host, key);
                    if (note.length() > 0) savedNotes.put(key, note);
                }
                final Map<String, Integer> folders = new HashMap<String, Integer>();
                final List<Backups.Backup> foundBackups = Backups.list(host);
                for (Backups.Backup backup : foundBackups) {
                    folders.put(backup.name(), Backups.folders(backup.file));
                }
                Logs.d("library", "reload " + installed.size() + " mods in " + target.label());
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        counts.clear();
                        counts.putAll(found);
                        entries.clear();
                        entries.putAll(known);
                        notes.clear();
                        notes.putAll(savedNotes);
                        backupCounts.clear();
                        backupCounts.putAll(folders);
                        backups = foundBackups;
                        render(installed);
                    }
                });
            }
        });
    }

    private void render(List<String> installed) {
        body.removeAllViews();
        if (installed.isEmpty()) {
            TextView empty = skin.body(Packs.modsParked(host)
                ? "Mods is empty because MODS OFF parked everything.\nTap MODS ON to put it back."
                : "Nothing installed yet.\nOpen SHOP and tap INSTALL on a mod.");
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(skin.dp(18), skin.dp(28), skin.dp(18), skin.dp(28));
            body.addView(empty);
        } else {
            for (String name : installed) {
                body.addView(row(name, counts.containsKey(name) ? counts.get(name) : 0));
            }
        }

        if (!checks.isEmpty() && Features.on(host, Features.HEALTH)) {
            body.addView(diagnosticsCard());
        }
        if (Features.on(host, Features.BACKUP)) {
            body.addView(backupsCard());
        }
    }

    private void paintModsPill() {
        if (!Features.on(host, Features.SAFE_MODE)) {
            modsPill.setVisibility(View.GONE);
            return;
        }
        modsPill.setVisibility(View.VISIBLE);
        boolean parked = Packs.modsParked(host);
        modsPill.setText(parked ? "MODS ON" : "MODS OFF");
        modsPill.setTextColor(parked ? Skin.INK : Skin.CREAM);
        modsPill.setBackground(skin.box(parked ? Skin.GOLD : Skin.PANEL,
            parked ? Skin.GOLD : Skin.PANEL, 8, 2, parked ? Skin.INK : Skin.PANEL_EDGE));
    }

    // ---------------------------------------------------------------- rows

    private View row(final String name, int files) {
        final Installed.Entry entry = entries.get(name.toLowerCase(Locale.US));
        final String noteKey = entry != null ? entry.key : "folder:" + name.toLowerCase(Locale.US);
        String note = notes.containsKey(noteKey) ? notes.get(noteKey) : "";

        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(10), skin.dp(10), skin.dp(10));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 3, Skin.INK));

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = skin.text(name.toUpperCase(Locale.US), 12, Skin.INK, true);
        title.setTypeface(Skin.CONDENSED);
        title.setMaxLines(1);

        StringBuilder meta = new StringBuilder();
        meta.append(files).append(files == 1 ? " file" : " files");
        if (Features.on(host, Features.INSTALLED_META)) {
            meta.append(" · ").append(entry == null ? "version unknown" : entry.label());
        }
        TextView metaView = skin.text(meta.toString(), 9, Skin.META, false);
        metaView.setMaxLines(1);

        texts.addView(title);
        texts.addView(metaView);
        if (note.length() > 0 && Features.on(host, Features.NOTES)) {
            TextView noteView = skin.text("\u270E " + note, 8.5f, Skin.GOLD_DEEP, false);
            noteView.setMaxLines(2);
            texts.addView(noteView);
        }

        TextView remove = skin.pill("REMOVE", Skin.PANEL, Skin.PANEL, Skin.RED);
        remove.setTextSize(8);
        remove.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 8, 2, Skin.RED));
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                confirmDelete(name);
            }
        });

        top.addView(texts);
        top.addView(remove);
        card.addView(top);

        LinearLayout actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, skin.dp(7), 0, 0);

        Versions.Release update = updates.get(name);
        if (update != null && Features.on(host, Features.UPDATE_SCAN)) {
            actions.addView(pill("UPDATE " + Versions.clean(update.label), Skin.RED, Skin.RED_DEEP, Skin.CREAM,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        installVersion(entry, update);
                    }
                }));
        } else if (entry != null && entry.trackable() && Features.on(host, Features.VERSIONS)) {
            actions.addView(pill("VERSIONS", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        pickVersion(entry);
                    }
                }));
        }
        if (entry != null && entry.previousRelease() != null && Features.on(host, Features.ROLLBACK)) {
            actions.addView(pill("ROLLBACK", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    rollback(entry);
                }
            }), gap());
        }
        if (Features.on(host, Features.NOTES)) {
            actions.addView(pill(note.length() > 0 ? "EDIT NOTE" : "NOTE", Skin.PANEL, Skin.PANEL, Skin.CREAM,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        editNote(noteKey, name);
                    }
                }), gap());
        }
        if (actions.getChildCount() > 0) card.addView(actions);

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, 0, 0, skin.dp(8));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    // ------------------------------------------------------------ versions

    private void pickVersion(final Installed.Entry entry) {
        VersionsDialog.show(host, entry.asMod(), new VersionsDialog.Listener() {
            @Override
            public void install(Mod mod, Versions.Release release) {
                installVersion(entry, release);
            }
        });
    }

    private void installVersion(Installed.Entry entry, Versions.Release release) {
        if (entry == null || release == null) return;
        if (!host.ensureAccess()) return;
        Downloads.enqueueMod(entry.asMod(), release);
        host.toast("Installing " + entry.name + " " + Versions.clean(release.label));
        Logs.d("library", "installing " + entry.name + " " + release.label);
    }

    private void rollback(final Installed.Entry entry) {
        final Versions.Release previous = entry.previousRelease();
        if (previous == null) {
            host.toast("No earlier download is recorded for " + entry.name);
            return;
        }
        new AlertDialog.Builder(host)
            .setTitle("Roll " + entry.name + " back?")
            .setMessage("Put " + Versions.clean(previous.label) + " back in place of " + entry.label()
                + "?\n\nThe current folder is replaced.")
            .setPositiveButton("Roll back", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    installVersion(entry, previous);
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // --------------------------------------------------------------- notes

    private void editNote(final String noteKey, final String folder) {
        final android.widget.EditText input = new android.widget.EditText(host);
        input.setText(Notes.get(host, noteKey));
        input.setHint("e.g. works with 1.0.1 only");
        input.setHintTextColor(0xFF6F8B83);
        input.setTextColor(Skin.CREAM);
        input.setTextSize(11);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        new AlertDialog.Builder(host)
            .setTitle("Note for " + folder)
            .setView(input)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Notes.set(host, noteKey, input.getText().toString());
                    reload();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // ------------------------------------------------------------ safe mode

    private void toggleMods() {
        final boolean parked = Packs.modsParked(host);
        int count = parked ? Packs.parkedCount(host) : host.installed().size();
        new AlertDialog.Builder(host)
            .setTitle(parked ? "Put your mods back?" : "Turn every mod off?")
            .setMessage(parked
                ? count + " entries are parked in Mod Deck's storage. This puts them back into Mods."
                : count + " entries in Mods will be moved into Mod Deck's storage, so Balatro starts with no mods. "
                    + "Nothing is deleted: MODS ON puts them back.")
            .setPositiveButton(parked ? "MODS ON" : "MODS OFF", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    runSafeMode(parked);
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void runSafeMode(final boolean parked) {
        statusText.setText(parked ? "Putting mods back…" : "Parking every mod…");
        final Packs.Progress progress = new Packs.Progress() {
            @Override
            public void say(String label) {
                Logs.d("safe", label);
            }

            @Override
            public boolean cancelled() {
                return false;
            }
        };
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    if (parked) Packs.unpark(host, host.target(), progress);
                    else Packs.park(host, host.target(), progress);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            host.toast(parked ? "Mods back on" : "Mods off — start Balatro and see");
                            host.modsChanged();
                            reload();
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("safe", "safe mode failed", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            statusText.setText("Safe mode failed: " + error.getMessage());
                            host.toast("Could not move the mods — " + error.getMessage());
                            reload();
                        }
                    });
                }
            }
        });
    }

    // -------------------------------------------------------------- updates

    private void checkUpdates() {
        if (searching) return;
        searching = true;
        statusText.setText("Checking installed mods for newer versions…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                final Map<String, Versions.Release> found = new HashMap<String, Versions.Release>();
                int scanned = 0;
                for (Installed.Entry entry : Installed.all(host)) {
                    if (!entry.trackable() || entry.version.length() == 0) continue;
                    if (scanned >= 15) break;
                    scanned++;
                    try {
                        List<Versions.Release> releases = Versions.fetch(entry.asMod());
                        if (releases.isEmpty()) continue;
                        Versions.Release newest = releases.get(0);
                        if (Update.isNewer(Versions.clean(newest.label), entry.version)) {
                            found.put(entry.folder, newest);
                        }
                    } catch (Exception error) {
                        Logs.d("library", "update check failed for " + entry.name + " · " + error.getMessage());
                    }
                }
                final int count = scanned;
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        searching = false;
                        updates.clear();
                        updates.putAll(found);
                        statusText.setText(found.isEmpty()
                            ? "Checked " + count + (count == 1 ? " mod — everything is up to date" : " mods — everything is up to date")
                            : found.size() + (found.size() == 1 ? " update found" : " updates found"));
                        reload();
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------ diagnosis

    private void diagnose() {
        statusText.setText("Running the checks…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<Health.Check> result = Health.run(host);
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        checks = result;
                        statusText.setText(Health.score(result));
                        render(host.installed());
                    }
                });
            }
        });
    }

    private View diagnosticsCard() {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(10), skin.dp(12), skin.dp(11));
        card.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 12, 2, Skin.PANEL_EDGE));

        TextView heading = skin.text("DIAGNOSIS · " + Health.score(checks).toUpperCase(Locale.US), 10, Skin.GOLD, true);
        heading.setTypeface(Skin.CONDENSED);
        card.addView(heading);

        for (final Health.Check check : checks) {
            LinearLayout line = new LinearLayout(host);
            line.setOrientation(LinearLayout.VERTICAL);
            line.setPadding(0, skin.dp(7), 0, 0);

            TextView label = skin.text((check.ok ? "\u2713 " : "\u2717 ") + check.label, 9.5f,
                check.ok ? Skin.GOOD : Skin.RED, true);
            line.addView(label);

            TextView detail = skin.text(check.detail, 8.5f, Skin.MUTED, false);
            line.addView(detail);

            if (check.action.length() > 0) {
                TextView fix = skin.pill("FIX IT", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
                fix.setTextSize(7.5f);
                fix.setPadding(skin.dp(8), skin.dp(6), skin.dp(8), skin.dp(6));
                fix.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        host.show(check.action);
                    }
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMargins(0, skin.dp(5), 0, 0);
                line.addView(fix, params);
            }
            card.addView(line);
        }

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, skin.dp(10), 0, 0);
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    // -------------------------------------------------------------- backups

    private int backupFolders(Backups.Backup backup) {
        Integer count = backupCounts.get(backup.name());
        return count == null ? 0 : count;
    }

    private View backupsCard() {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(10), skin.dp(12), skin.dp(11));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 2, Skin.INK));

        TextView heading = skin.text("BACKUPS", 10.5f, Skin.INK, true);
        heading.setTypeface(Skin.CONDENSED);
        heading.setLetterSpacing(0.05f);
        card.addView(heading);

        TextView sub = skin.text(backups.isEmpty()
            ? "No backup yet. BACKUP NOW zips every mod into Mod Deck's own storage."
            : backups.size() + (backups.size() == 1 ? " backup" : " backups") + " · restore adds or replaces those folders",
            9, Skin.META, false);
        sub.setPadding(0, skin.dp(2), 0, skin.dp(5));
        card.addView(sub);

        for (final Backups.Backup backup : backups) {
            LinearLayout line = new LinearLayout(host);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0, skin.dp(5), 0, 0);

            LinearLayout texts = new LinearLayout(host);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = skin.text(backup.name(), 9, Skin.INK, true);
            name.setMaxLines(1);
            TextView meta = skin.text(backup.meta() + " · " + backupFolders(backup) + " folders",
                8.5f, Skin.META, false);
            texts.addView(name);
            texts.addView(meta);

            TextView restore = skin.pill("RESTORE", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
            restore.setTextSize(7.5f);
            restore.setPadding(skin.dp(8), skin.dp(6), skin.dp(8), skin.dp(6));
            restore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmRestore(backup);
                }
            });

            TextView remove = skin.pill("\u2715", Skin.PANEL, Skin.PANEL, Skin.RED);
            remove.setTextSize(8);
            remove.setPadding(skin.dp(8), skin.dp(6), skin.dp(8), skin.dp(6));
            remove.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 8, 2, Skin.RED));
            remove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Backups.delete(backup.file);
                    reload();
                }
            });

            line.addView(texts);
            line.addView(restore);
            LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            removeParams.setMargins(skin.dp(5), 0, 0, 0);
            line.addView(remove, removeParams);
            card.addView(line);
        }

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, skin.dp(10), 0, 0);
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void backupNow() {
        statusText.setText("Zipping the Mods folder…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    Backups.Backup backup = Backups.create(host, host.target(), new Backups.Listener() {
                        @Override
                        public void say(String detail) {
                            Logs.d("backups", detail);
                        }

                        @Override
                        public boolean cancelled() {
                            return false;
                        }
                    });
                    final String message = "Backup saved: " + backup.name() + " (" + Downloads.size(backup.size) + ")";
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            statusText.setText(message);
                            host.toast(message);
                            reload();
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("backups", "backup failed", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            statusText.setText("Backup failed: " + error.getMessage());
                            host.toast("Backup failed — " + error.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void confirmRestore(final Backups.Backup backup) {
        new AlertDialog.Builder(host)
            .setTitle("Restore " + backup.name() + "?")
            .setMessage("Writes the " + backupFolders(backup) + " folders in this backup back into Mods. "
                + "Mods they replace are overwritten; other installed mods stay.")
            .setPositiveButton("Restore", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    restore(backup);
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void restore(final Backups.Backup backup) {
        if (!host.ensureAccess()) return;
        statusText.setText("Restoring " + backup.name() + "…");
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    final int files = Backups.restore(host, host.target(), backup.file, new Backups.Listener() {
                        @Override
                        public void say(String detail) {
                            Logs.d("backups", detail);
                        }

                        @Override
                        public boolean cancelled() {
                            return false;
                        }
                    });
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            host.toast(files + " files restored");
                            host.modsChanged();
                            reload();
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("backups", "restore failed", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            statusText.setText("Restore failed: " + error.getMessage());
                            host.toast("Restore failed — " + error.getMessage());
                        }
                    });
                }
            }
        });
    }

    // --------------------------------------------------------------- remove

    private void confirmDelete(final String name) {
        new AlertDialog.Builder(host)
            .setTitle("Remove " + name + "?")
            .setMessage("Deletes Mods/" + name + " from the game folder. A backup in LIBRARY keeps it safe.")
            .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    boolean ok = host.target().delete(name);
                    Logs.d("library", (ok ? "removed " : "could not remove ") + name);
                    host.toast(ok ? name + " removed" : "Could not remove " + name);
                    if (ok) Installed.forget(host, name);
                    host.modsChanged();
                    reload();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // ------------------------------------------------------------------ ui

    private TextView pill(String label, int top, int bottom, int color, View.OnClickListener listener) {
        TextView view = skin.pill(label, top, bottom, color);
        view.setTextSize(8);
        view.setPadding(skin.dp(9), skin.dp(7), skin.dp(9), skin.dp(7));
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

}
