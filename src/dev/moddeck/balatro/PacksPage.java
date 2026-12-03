package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Modpacks: several sets of mods, one Mods folder.
 *
 * The list shows the pack that is loaded right now first, then every pack parked in Mod Deck's
 * storage. SWITCH moves the current folders into the pack you leave and the chosen pack's folders
 * back into Mods, so the game only ever sees one set.
 */
final class PacksPage extends Page {

    private LinearLayout list;
    private TextView status;
    private TextView activeText;
    private TextView cancelButton;
    private TextView newButton;
    private TextView renameButton;
    private boolean busy;
    private volatile boolean cancelRequested;

    PacksPage(MainActivity host) {
        super(host);
        build();
    }

    private interface Op {
        void run(ModsTarget target, Packs.Progress progress) throws Exception;
    }

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), 0);

        root.addView(skin.title("MODPACKS"));
        root.addView(skin.section("\u2660 ONE MODS FOLDER, MANY SETS"));

        LinearLayout toolbar = new LinearLayout(host);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, skin.dp(10), 0, skin.dp(6));

        newButton = skin.pill("NEW PACK", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
        newButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                newPack();
            }
        });
        toolbar.addView(newButton);

        renameButton = skin.pill("RENAME", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        renameButton.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        renameButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                renameActive();
            }
        });
        LinearLayout.LayoutParams renameParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        renameParams.setMargins(skin.dp(8), 0, 0, 0);
        toolbar.addView(renameButton, renameParams);

        cancelButton = skin.pill("CANCEL", Skin.RED, Skin.RED_DEEP, Skin.CREAM);
        cancelButton.setVisibility(View.GONE);
        cancelButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                cancelRequested = true;
                status.setText("cancelling\u2026");
            }
        });
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelParams.setMargins(skin.dp(8), 0, 0, 0);
        toolbar.addView(cancelButton, cancelParams);

        root.addView(toolbar);

        activeText = skin.text("", 9.5f, Skin.MUTED, false);
        activeText.setPadding(0, 0, 0, skin.dp(4));
        root.addView(activeText);

        status = skin.text("", 9, Skin.GOLD_DEEP, false);
        status.setPadding(0, 0, 0, skin.dp(8));
        root.addView(status);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, skin.dp(18));
        scroll.addView(list, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    void onShow() {
        reload();
    }

    @Override
    void refresh() {
        reload();
    }

    /** Reads the Mods folder and the pack folders on a worker thread. */
    private void reload() {
        if (busy) return;
        final ModsTarget target = host.target();
        activeText.setText("Mods folder: " + target.label()
            + (target.ready() ? "" : " \u00b7 not writable"));
        activeText.setTextColor(target.ready() ? Skin.MUTED : Skin.RED_DEEP);
        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<Packs.Pack> packs = Packs.list(host, target);
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        if (busy) return;
                        list.removeAllViews();
                        for (Packs.Pack pack : packs) list.addView(row(pack));
                    }
                });
            }
        });
    }

    private String mods(int count) {
        return count + (count == 1 ? " mod" : " mods");
    }

    private View row(final Packs.Pack pack) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(11), skin.dp(12), skin.dp(11));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 3, Skin.INK));

        LinearLayout head = new LinearLayout(host);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = skin.text(pack.name.toUpperCase(), 12.5f, Skin.INK, true);
        title.setTypeface(Skin.CONDENSED);
        title.setMaxLines(1);

        TextView meta = skin.text(pack.active
            ? mods(pack.mods) + " \u00b7 in the game folder now"
            : mods(pack.mods) + " \u00b7 stored in Mod Deck", 9.5f, Skin.META, false);
        meta.setMaxLines(1);

        texts.addView(title);
        texts.addView(meta);
        head.addView(texts);

        if (pack.active) {
            TextView here = skin.pill("ACTIVE", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
            here.setClickable(false);
            here.setFocusable(false);
            head.addView(here);
        } else {
            TextView use = skin.pill("SWITCH", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
            use.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmSwitch(pack);
                }
            });
            head.addView(use);
        }
        card.addView(head);

        if (!pack.active) {
            TextView remove = skin.pill("DELETE", Skin.PANEL, Skin.DEEP, Skin.RED);
            remove.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.RED));
            remove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmDelete(pack);
                }
            });
            LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            removeParams.setMargins(0, skin.dp(9), 0, 0);
            card.addView(remove, removeParams);
        }

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, 0, 0, skin.dp(8));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    // -------------------------------------------------------------- actions

    private void newPack() {
        final EditText name = new EditText(host);
        name.setHint("Vanilla+, QoL only, Hard mode\u2026");
        name.setHintTextColor(0xFF6F8B83);
        name.setTextColor(Skin.CREAM);
        name.setTextSize(11);
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        name.setPadding(skin.dp(10), skin.dp(8), skin.dp(10), skin.dp(8));

        final CheckBox keep = new CheckBox(host);
        keep.setText("Start it with a copy of the mods installed now");
        keep.setTextSize(10);
        keep.setTextColor(Skin.TEXT);
        keep.setChecked(false);

        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(skin.dp(14), skin.dp(6), skin.dp(14), 0);
        box.addView(name);
        box.addView(keep);

        new AlertDialog.Builder(host)
            .setTitle("New modpack")
            .setMessage("The mods in Mods/ now stay in the pack you are leaving. "
                + "The new pack becomes the folder the game loads.")
            .setView(box)
            .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    final String pack = Packs.unique(host, name.getText().toString());
                    final boolean copy = keep.isChecked();
                    run("creating " + pack, new Op() {
                        @Override
                        public void run(ModsTarget target, Packs.Progress progress) throws Exception {
                            Packs.create(host, target, pack, copy, progress);
                        }
                    });
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void renameActive() {
        final EditText name = new EditText(host);
        name.setText(Packs.active(host));
        name.setTextColor(Skin.CREAM);
        name.setTextSize(11);
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        name.setPadding(skin.dp(10), skin.dp(8), skin.dp(10), skin.dp(8));

        new AlertDialog.Builder(host)
            .setTitle("Rename pack")
            .setView(name)
            .setPositiveButton("Rename", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    final String wanted = name.getText().toString();
                    run("renaming\u2026", new Op() {
                        @Override
                        public void run(ModsTarget target, Packs.Progress progress) throws Exception {
                            Packs.rename(host, wanted);
                        }
                    });
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void confirmSwitch(final Packs.Pack pack) {
        new AlertDialog.Builder(host)
            .setTitle("Switch to " + pack.name + "?")
            .setMessage("The " + mods(host.installed().size()) + " in Mods/ move into the pack you "
                + "are leaving, then " + pack.name + "'s " + mods(pack.mods) + " move in.\n\n"
                + "Restart Balatro afterwards so it loads the new set.")
            .setPositiveButton("Switch", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    run("switching to " + pack.name, new Op() {
                        @Override
                        public void run(ModsTarget target, Packs.Progress progress) throws Exception {
                            Packs.switchTo(host, target, pack.name, progress);
                        }
                    });
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void confirmDelete(final Packs.Pack pack) {
        new AlertDialog.Builder(host)
            .setTitle("Delete " + pack.name + "?")
            .setMessage("Removes the pack and its " + mods(pack.mods)
                + " from Mod Deck's storage. Mods that are in the game folder now are not touched.")
            .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    run("deleting " + pack.name, new Op() {
                        @Override
                        public void run(ModsTarget target, Packs.Progress progress) throws Exception {
                            Packs.delete(host, pack.name);
                        }
                    });
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // ------------------------------------------------------------- worker

    private void run(String start, final Op op) {
        if (busy) {
            host.toast("A pack switch is already running");
            return;
        }
        if (Downloads.activeCount() > 0) {
            host.toast("Let the downloads in the queue finish first");
            return;
        }
        final ModsTarget target = host.target();
        if (!target.ready()) {
            host.toast("The Mods folder is not writable yet");
            host.storageHelp();
            return;
        }
        busy = true;
        cancelRequested = false;
        setBusy(true);
        status.setText(start);

        final Packs.Progress progress = new Packs.Progress() {
            @Override
            public void say(final String label) {
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        if (busy) status.setText(label);
                    }
                });
            }

            @Override
            public boolean cancelled() {
                return cancelRequested;
            }
        };

        Work.io(new Runnable() {
            @Override
            public void run() {
                String failure = null;
                try {
                    op.run(target, progress);
                } catch (Exception error) {
                    String message = error.getMessage();
                    failure = message == null || message.length() == 0 ? error.toString() : message;
                    if ("Cancelled".equals(failure)) Logs.d("packs", "pack operation cancelled");
                    else Logs.e("packs", "pack operation failed", error);
                }
                final String result = failure;
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        setBusy(false);
                        if (result == null) {
                            status.setText("Done \u2014 restart Balatro to load this pack");
                            host.toast("Mods folder switched to " + Packs.active(host));
                        } else {
                            status.setText(result);
                            host.toast("Cancelled".equals(result) ? "Pack switch cancelled" : result);
                        }
                        ModsTarget.invalidate();
                        host.modsChanged();
                        reload();
                    }
                });
            }
        });
    }

    private void setBusy(boolean working) {
        newButton.setEnabled(!working);
        renameButton.setEnabled(!working);
        newButton.setAlpha(working ? 0.4f : 1f);
        renameButton.setAlpha(working ? 0.4f : 1f);
        cancelButton.setVisibility(working ? View.VISIBLE : View.GONE);
    }
}
