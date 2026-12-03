package dev.moddeck.balatro;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * FEATURES: every optional part of 2.0 with its own switch.
 *
 * Turning something off hides its buttons, chips and cards everywhere; nothing breaks,
 * because every page asks Features.on(...) before drawing it.
 */
final class FeaturesPage extends Page {

    private LinearLayout list;
    private TextView summary;

    FeaturesPage(MainActivity host) {
        super(host);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), 0);

        LinearLayout header = new LinearLayout(host);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(host);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titles.addView(skin.title("FEATURES"));
        titles.addView(skin.section("\u2699 CHANGE WHAT MOD DECK DOES"));
        header.addView(titles);

        TextView reset = skin.pill("RESET", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        reset.setTextSize(8.5f);
        reset.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Features.reset(host);
                host.toast("Every feature is back to its default");
                fill();
            }
        });
        header.addView(reset);
        root.addView(header);

        summary = skin.text("", 9.5f, Skin.MUTED, false);
        summary.setPadding(0, skin.dp(8), 0, skin.dp(4));
        root.addView(summary);

        TextView note = skin.text("Switching something off only hides it — no data is deleted, and "
            + "switching it back on finds everything where it was.", 9, Skin.META, false);
        note.setPadding(0, 0, 0, skin.dp(6));
        root.addView(note);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, skin.dp(20));
        scroll.addView(list, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    void onShow() {
        fill();
    }

    private void fill() {
        summary.setText(Features.summary(host));
        list.removeAllViews();
        for (final String group : Features.groups()) {
            TextView heading = skin.section(group);
            heading.setPadding(skin.dp(2), skin.dp(10), 0, skin.dp(6));
            list.addView(heading);
            List<Features.Feature> features = Features.group(group);
            for (final Features.Feature feature : features) {
                list.addView(row(feature));
            }
        }
    }

    private View row(final Features.Feature feature) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(skin.dp(11), skin.dp(9), skin.dp(9), skin.dp(9));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 11, 2, Skin.INK));

        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = skin.text(feature.name, 10.5f, Skin.INK, true);
        name.setTypeface(Skin.CONDENSED);
        name.setLetterSpacing(0.04f);

        TextView detail = skin.text(feature.detail, 9, Skin.META, false);
        detail.setPadding(0, skin.dp(2), skin.dp(8), 0);

        texts.addView(name);
        texts.addView(detail);

        final TextView toggle = skin.pill("", Skin.GOOD, Skin.GOOD, Skin.INK);
        toggle.setTextSize(8);
        toggle.setPadding(skin.dp(9), skin.dp(7), skin.dp(9), skin.dp(7));
        paint(toggle, feature.id);

        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean next = !Features.on(host, feature.id);
                Features.set(host, feature.id, next);
                paint(toggle, feature.id);
                summary.setText(Features.summary(host));
                host.clearPages();
                host.toast(feature.name + (next ? " on" : " off"));
            }
        });

        card.addView(texts);
        card.addView(toggle);

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, 0, 0, skin.dp(6));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void paint(TextView toggle, String id) {
        boolean on = Features.on(host, id);
        toggle.setText(on ? "ON" : "OFF");
        toggle.setTextColor(on ? Skin.INK : Skin.MUTED);
        toggle.setBackground(skin.box(on ? Skin.GOOD : Skin.PANEL, on ? Skin.GOOD : Skin.PANEL,
            8, 2, on ? Skin.INK : Skin.PANEL_EDGE));
    }
}
