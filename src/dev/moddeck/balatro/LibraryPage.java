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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Installed mods: what is in the Mods folder right now. */
final class LibraryPage extends Page {

    private TextView pathText;
    private TextView packPill;
    private LinearLayout list;
    private TextView empty;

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

        TextView title = skin.title("LIBRARY");
        TextView subtitle = skin.section("\u2663 INSTALLED MODS");
        header.addView(title);
        header.addView(subtitle);

        LinearLayout toolbar = new LinearLayout(host);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, skin.dp(10), 0, skin.dp(6));

        TextView refresh = skin.pill("REFRESH", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        refresh.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                reload();
            }
        });
        toolbar.addView(refresh);

        TextView folder = skin.pill("PICK FOLDER", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
        LinearLayout.LayoutParams folderParams =
            new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        folderParams.setMargins(skin.dp(8), 0, 0, 0);
        folder.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.pickModsFolder();
            }
        });
        toolbar.addView(folder, folderParams);

        packPill = skin.pill("PACKS", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        packPill.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        packPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.show("packs");
            }
        });
        LinearLayout.LayoutParams packParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        packParams.setMargins(skin.dp(8), 0, 0, 0);
        toolbar.addView(packPill, packParams);

        HorizontalScrollView scroller = new HorizontalScrollView(host);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(toolbar);
        header.addView(scroller);

        pathText = skin.text("", 9.5f, Skin.MUTED, false);
        pathText.setPadding(0, skin.dp(2), 0, skin.dp(8));
        header.addView(pathText);

        root.addView(header);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, skin.dp(18));
        scroll.addView(list, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        empty = skin.body("Nothing installed yet.\nOpen SHOP and tap INSTALL on a mod.");
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(skin.dp(20), skin.dp(40), skin.dp(20), skin.dp(40));

        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(empty, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    void onShow() {
        reload();
    }

    @Override
    void refresh() {
        reload();
    }

    /** Lists the folder and counts files on a worker thread: SAF queries are far too slow here. */
    private void reload() {
        final ModsTarget target = host.target();
        if (packPill != null) packPill.setText("PACKS: " + Packs.active(host).toUpperCase());
        String mode = target.mode() + (target.ready() ? "" : " · not writable");
        pathText.setText(target.label() + "\n" + mode);
        pathText.setTextColor(target.ready() ? Skin.MUTED : Skin.RED_DEEP);

        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<String> installed = target.mods();
                final Map<String, Integer> counts = new HashMap<String, Integer>();
                for (String name : installed) {
                    counts.put(name, target.files(name));
                }
                Logs.d("library", "reload " + installed.size() + " mods in " + target.label()
                    + " (" + target.mode() + ")");
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        list.removeAllViews();
                        for (String name : installed) {
                            Integer files = counts.get(name);
                            list.addView(row(name, files == null ? 0 : files));
                        }
                        empty.setVisibility(installed.isEmpty() ? View.VISIBLE : View.GONE);
                    }
                });
            }
        });
    }

    private View row(final String name, int files) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(11), skin.dp(10), skin.dp(11));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 3, Skin.INK));

        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = skin.text(name.toUpperCase(), 12.5f, Skin.INK, true);
        title.setTypeface(Skin.CONDENSED);
        title.setMaxLines(1);

        TextView meta = skin.text(files + (files == 1 ? " file · Mods/" : " files · Mods/") + name,
            9.5f, Skin.META, false);
        meta.setMaxLines(1);

        texts.addView(title);
        texts.addView(meta);

        TextView remove = skin.pill("REMOVE", Skin.PANEL, Skin.DEEP, Skin.RED);
        remove.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.RED));
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                confirmDelete(name);
            }
        });

        card.addView(texts);
        card.addView(remove);

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, 0, 0, skin.dp(8));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void confirmDelete(final String name) {
        new AlertDialog.Builder(host)
            .setTitle("Remove " + name + "?")
            .setMessage("Deletes Mods/" + name + " from the game folder.")
            .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    boolean ok = host.target().delete(name);
                    Logs.d("library", (ok ? "removed " : "could not remove ") + name);
                    host.toast(ok ? name + " removed" : "Could not remove " + name);
                    reload();
                    host.modsChanged();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
