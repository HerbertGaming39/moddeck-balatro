package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * The version chooser: every published version of one mod, newest first, each one
 * installable in place. Opened from a shop card's long-press, from a card's details,
 * and from an installed mod in LIBRARY.
 */
final class VersionsDialog {

    interface Listener {
        void install(Mod mod, Versions.Release release);
    }

    private VersionsDialog() {
    }

    static void show(final MainActivity host, final Mod mod, final Listener listener) {
        if (mod == null) return;
        final Skin skin = host.skin();

        final LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(skin.dp(14), skin.dp(10), skin.dp(14), skin.dp(6));

        String current = "";
        for (Installed.Entry entry : Installed.all(host)) {
            if (entry.key != null && entry.key.equals(mod.key)) current = entry.label();
        }
        TextView header = skin.text(
            (current.length() == 0 ? "Not recorded as installed" : "Installed: " + current)
                + " · tap a version to install it",
            9.5f, Skin.MUTED, false);
        header.setPadding(0, 0, 0, skin.dp(6));
        list.addView(header);

        final TextView status = skin.body("Looking up versions…");
        status.setPadding(0, skin.dp(10), 0, skin.dp(10));
        list.addView(status);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(host)
            .setTitle("VERSIONS · " + mod.name)
            .setView(scroll)
            .setPositiveButton("Close", null);
        if (mod.pageUrl != null && mod.pageUrl.startsWith("http")) {
            builder.setNeutralButton("Page", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    host.openUrl(mod.pageUrl);
                }
            });
        }
        final AlertDialog dialog = builder.create();
        dialog.show();
        Logs.d("versions", "opening the version list for " + mod.source + " " + mod.key);

        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Versions.Release> releases = Versions.fetch(mod);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            list.removeView(status);
                            if (releases.isEmpty()) {
                                TextView none = skin.body("This mod lists no downloadable versions.");
                                none.setPadding(0, skin.dp(12), 0, skin.dp(12));
                                list.addView(none);
                                return;
                            }
                            int index = 0;
                            for (Versions.Release release : releases) {
                                list.addView(row(skin, mod, release, index == 0, dialog, listener));
                                index++;
                            }
                            TextView foot = skin.text("Installing a version replaces Mods/"
                                + folderHint(mod) + ". Other mods are not touched.",
                                8.5f, Skin.META, false);
                            foot.setPadding(0, skin.dp(8), 0, skin.dp(4));
                            list.addView(foot);
                            Logs.d("versions", releases.size() + " versions for " + mod.name);
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("versions", "cannot list the versions of " + mod.name, error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            status.setText("Could not read the version list.\n"
                                + (error.getMessage() == null ? error.toString() : error.getMessage()));
                            status.setTextColor(Skin.RED_DEEP);
                        }
                    });
                }
            }
        });
    }

    private static View row(final Skin skin, final Mod mod, final Versions.Release release,
                            boolean latest, final AlertDialog dialog, final Listener listener) {
        LinearLayout card = new LinearLayout(skin.context());
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(skin.dp(10), skin.dp(9), skin.dp(8), skin.dp(9));
        card.setBackground(skin.box(latest ? 0xFFFFF3D2 : Skin.CARD_TOP, Skin.CREAM, 10, 2, latest ? Skin.GOLD_DEEP : Skin.INK));

        LinearLayout texts = new LinearLayout(skin.context());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView label = skin.text((latest ? "\u2605 " : "") + release.label, 11.5f, Skin.INK, true);
        label.setTypeface(Skin.CONDENSED);
        label.setMaxLines(1);

        TextView meta = skin.text(release.meta(), 9, Skin.META, false);
        meta.setMaxLines(2);

        texts.addView(label);
        texts.addView(meta);

        TextView install = skin.pill(latest ? "LATEST" : "INSTALL", Skin.RED, Skin.RED_DEEP, Skin.CREAM);
        install.setTextSize(8);
        install.setPadding(skin.dp(8), skin.dp(7), skin.dp(8), skin.dp(7));

        card.addView(texts);
        card.addView(install);

        View.OnClickListener click = new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Logs.d("versions", "chose " + release.label + " for " + mod.name);
                dialog.dismiss();
                listener.install(mod, release);
            }
        };
        card.setOnClickListener(click);
        install.setOnClickListener(click);

        LinearLayout wrap = new LinearLayout(skin.context());
        wrap.setPadding(0, 0, 0, skin.dp(6));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private static String folderHint(Mod mod) {
        if (mod.repo != null && mod.repo.indexOf('/') >= 0) {
            return mod.repo.substring(mod.repo.indexOf('/') + 1);
        }
        return mod.name;
    }
}
