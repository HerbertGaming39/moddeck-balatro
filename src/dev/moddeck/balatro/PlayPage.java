package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/** Launch either build: the modded one Mod Deck installs into, or the untouched game. */
final class PlayPage extends Page {

    private LinearLayout moddedCard;
    private LinearLayout vanillaCard;

    PlayPage(MainActivity host) {
        super(host);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), skin.dp(14));

        root.addView(skin.title("PLAY"));
        root.addView(skin.section("\u2665 CHOOSE A DECK"));

        moddedCard = new LinearLayout(host);
        moddedCard.setOrientation(LinearLayout.VERTICAL);
        root.addView(card(moddedCard, "MODDED", Game.MODDED, Skin.RED, Skin.RED_DEEP));

        vanillaCard = new LinearLayout(host);
        vanillaCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, skin.dp(12), 0, 0);
        root.addView(card(vanillaCard, "VANILLA", Game.VANILLA, Skin.BLUE, Skin.BLUE_DEEP), params);

        TextView note = skin.body("Mods are written into the modded build's Mods folder:\n"
            + host.target().label() + "\n(" + host.target().mode() + ")"
            + "\n\nVanilla has no mod loader, so it ignores that folder.");
        note.setTextSize(10.5f);
        note.setTextColor(Skin.MUTED);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.setMargins(0, skin.dp(16), 0, 0);
        root.addView(note, noteParams);

        TextView refresh = skin.pill("REFRESH DETECTION", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        refresh.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                fill(Game.MODDED);
                fill(Game.VANILLA);
            }
        });
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        refreshParams.setMargins(0, skin.dp(14), 0, 0);
        root.addView(refresh, refreshParams);

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View card(LinearLayout body, String label, final String kind, int top, int bottom) {
        body.setPadding(skin.dp(14), skin.dp(12), skin.dp(14), skin.dp(14));
        body.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 14, 3, Skin.INK));

        TextView heading = skin.text(label, 17, Skin.INK, true);
        heading.setTypeface(Skin.CONDENSED);
        heading.setLetterSpacing(0.08f);

        TextView detail = skin.text("", 10, Skin.META, false);
        detail.setTag("detail");

        TextView launch = skin.pill("\u25b6  LAUNCH", top, bottom, Skin.CREAM);
        launch.setTextSize(10.5f);
        launch.setPadding(skin.dp(12), skin.dp(11), skin.dp(12), skin.dp(11));
        launch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                start(kind);
            }
        });

        body.addView(heading);
        body.addView(detail);
        LinearLayout.LayoutParams launchParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        launchParams.setMargins(0, skin.dp(10), 0, 0);
        body.addView(launch, launchParams);
        return body;
    }

    private void start(String kind) {
        if (Game.launch(host, kind)) {
            host.toast("Launching " + Game.label(kind).toLowerCase() + " build…");
            return;
        }
        String message = Game.MODDED.equals(kind)
            ? "Mod Deck manages modded Android builds (Lovely Mobile Maker, unofficial ports).\n\n"
                + "Build one, install it, then launch it from here. The Play Store version has no mod support."
            : "The Play Store Balatro (com.playstack.balatro.android) is not installed on this device.";
        new AlertDialog.Builder(host)
            .setTitle("No " + Game.label(kind).toLowerCase() + " Balatro found")
            .setMessage(message)
            .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    host.show("setup");
                }
            })
            .setNegativeButton("Close", null)
            .show();
    }

    @Override
    void onShow() {
        fill(Game.MODDED);
        fill(Game.VANILLA);
    }

    private void fill(String kind) {
        LinearLayout card = Game.MODDED.equals(kind) ? moddedCard : vanillaCard;
        TextView detail = (TextView) card.findViewWithTag("detail");
        if (detail == null) return;
        String pkg = Game.installed(host, kind);
        if (pkg == null) {
            detail.setText("not installed");
            detail.setTextColor(Skin.RED_DEEP);
        } else {
            String version = Game.version(host, pkg);
            detail.setText(pkg + (version.length() > 0 ? " · " + version : ""));
            detail.setTextColor(Skin.META);
        }
        Logs.d("play", kind + " detected " + pkg);
    }
}
