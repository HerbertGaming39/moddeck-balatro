package dev.moddeck.balatro;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.TextView;

/**
 * The Balatro table: felt, cream card stock, ink edges, mult red / chip blue / gold.
 *
 * The colours are not final: Theme.apply() copies a palette in here, so every page keeps
 * reading Skin.CREAM and friends while the user switches decks.
 */
final class Skin {

    static int INK = 0xFF12100C;
    static int CREAM = 0xFFF6E7C1;
    static int CARD_TOP = 0xFFFFF8E7;
    static int RED = 0xFFFF4B3E;
    static int RED_DEEP = 0xFFC22F26;
    static int GOLD = 0xFFF5B628;
    static int GOLD_DEEP = 0xFFB58613;
    static int BLUE = 0xFF3DA9F0;
    static int BLUE_DEEP = 0xFF1E6FA8;
    static int FELT = 0xFF11453A;
    static int DEEP = 0xFF04100C;
    static int PANEL = 0xFF0B211B;
    static int PANEL_EDGE = 0xFF2E5B4C;
    static int MUTED = 0xFF8FA79C;
    static int META = 0xFF6B5B45;
    static int TEXT = 0xFFE4D7B6;
    static int GOOD = 0xFF6FD08C;

    static final Typeface CONDENSED = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    static final Typeface MONO = Typeface.MONOSPACE;

    private final Context context;
    private final float density;

    Skin(Context context) {
        this.context = context;
        this.density = context.getResources().getDisplayMetrics().density;
    }

    static void apply(Theme.Palette palette) {
        INK = palette.color(Theme.INK);
        CREAM = palette.color(Theme.CREAM);
        CARD_TOP = palette.color(Theme.CARD_TOP);
        RED = palette.color(Theme.RED);
        RED_DEEP = palette.color(Theme.RED_DEEP);
        GOLD = palette.color(Theme.GOLD);
        GOLD_DEEP = palette.color(Theme.GOLD_DEEP);
        BLUE = palette.color(Theme.BLUE);
        BLUE_DEEP = palette.color(Theme.BLUE_DEEP);
        FELT = palette.color(Theme.FELT);
        DEEP = palette.color(Theme.DEEP);
        PANEL = palette.color(Theme.PANEL);
        PANEL_EDGE = palette.color(Theme.PANEL_EDGE);
        MUTED = palette.color(Theme.MUTED);
        META = palette.color(Theme.META);
        TEXT = palette.color(Theme.TEXT);
        GOOD = palette.color(Theme.GOOD);
    }

    Context context() {
        return context;
    }

    int dp(float value) {
        return Math.round(value * density);
    }

    /** Two-tone card fill with a thick ink edge. */
    GradientDrawable box(int top, int bottom, int radiusDp, int strokeDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{top, bottom});
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(strokeDp), strokeColor);
        return drawable;
    }

    GradientDrawable solid(int color, int radiusDp, int strokeColor) {
        return box(color, color, radiusDp, 2, strokeColor);
    }

    TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    TextView title(String value) {
        TextView view = text(value, 19, CREAM, true);
        view.setTypeface(CONDENSED);
        view.setLetterSpacing(0.08f);
        return view;
    }

    TextView section(String value) {
        TextView view = text(value, 9.5f, GOLD_DEEP, true);
        view.setLetterSpacing(0.18f);
        return view;
    }

    TextView body(String value) {
        TextView view = text(value, 11.5f, TEXT, false);
        view.setLineSpacing(dp(3), 1f);
        return view;
    }

    TextView pill(String label, int top, int bottom, int textColor) {
        TextView view = text(label, 9.5f, textColor, true);
        view.setGravity(Gravity.CENTER);
        view.setLetterSpacing(0.08f);
        view.setPadding(dp(12), dp(9), dp(12), dp(9));
        view.setBackground(box(top, bottom, 9, 2, INK));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    TextView chip(String label, boolean active) {
        TextView view = text(label, 9, active ? INK : MUTED, true);
        view.setGravity(Gravity.CENTER);
        view.setLetterSpacing(0.06f);
        view.setPadding(dp(10), dp(6), dp(10), dp(6));
        view.setBackground(active ? box(GOLD, GOLD_DEEP, 7, 2, INK) : box(PANEL, PANEL, 7, 2, PANEL_EDGE));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    TextView tab(String label, boolean active) {
        TextView view = text(label, 9.5f, active ? INK : MUTED, true);
        view.setGravity(Gravity.CENTER);
        view.setLetterSpacing(0.05f);
        view.setPadding(dp(6), dp(9), dp(6), dp(9));
        view.setBackground(active ? box(CARD_TOP, CREAM, 9, 3, INK) : box(PANEL, PANEL, 9, 2, PANEL_EDGE));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    int sourceTint(String source) {
        if (Mod.SOURCE_GITHUB.equals(source)) return BLUE;
        if (Mod.SOURCE_THUNDERSTORE.equals(source)) return GOLD;
        return RED;
    }

    String sourceName(String source) {
        if (Mod.SOURCE_GITHUB.equals(source)) return "GITHUB";
        if (Mod.SOURCE_THUNDERSTORE.equals(source)) return "THUNDERSTORE";
        return "GAMEBANANA";
    }
}
