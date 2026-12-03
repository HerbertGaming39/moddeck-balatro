package dev.moddeck.balatro;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Colour decks for the whole app.
 *
 * Skin keeps its field names (every page reads Skin.CREAM and friends); switching a theme
 * just copies another palette into those fields and rebuilds the shell.
 */
final class Theme {

    private static final String PREFS = "moddeck";
    private static final String KEY_THEME = "theme_id";
    private static final String KEY_BACKGROUND = "rotating_background";

    // Indices into Palette.colors.
    static final int INK = 0;
    static final int CREAM = 1;
    static final int CARD_TOP = 2;
    static final int RED = 3;
    static final int RED_DEEP = 4;
    static final int GOLD = 5;
    static final int GOLD_DEEP = 6;
    static final int BLUE = 7;
    static final int BLUE_DEEP = 8;
    static final int FELT = 9;
    static final int DEEP = 10;
    static final int PANEL = 11;
    static final int PANEL_EDGE = 12;
    static final int MUTED = 13;
    static final int META = 14;
    static final int TEXT = 15;
    static final int GOOD = 16;
    static final int BACKGROUND_TOP = 17;
    static final int BACKGROUND_BOTTOM = 18;
    static final int SWIRL_A = 19;
    static final int SWIRL_B = 20;

    static final class Palette {
        final String id;
        final String name;
        final int[] colors;

        Palette(String id, String name, int[] colors) {
            this.id = id;
            this.name = name;
            this.colors = colors;
        }

        int color(int index) {
            return colors[index];
        }
    }

    static final Palette[] ALL = {
        // The table as Balatro draws it: felt green, cream stock, ink edges.
        new Palette("felt", "FELT TABLE", new int[]{
            0xFF12100C, 0xFFF6E7C1, 0xFFFFF8E7, 0xFFFF4B3E, 0xFFC22F26, 0xFFF5B628, 0xFFB58613,
            0xFF3DA9F0, 0xFF1E6FA8, 0xFF11453A, 0xFF04100C, 0xFF0B211B, 0xFF2E5B4C, 0xFF8FA79C,
            0xFF6B5B45, 0xFFE4D7B6, 0xFF6FD08C, 0xFF0B2C24, 0xFF04100C, 0xFF17584A, 0xFF0A2B23}),
        // Deep red cloth, warm card white.
        new Palette("crimson", "CRIMSON DECK", new int[]{
            0xFF150808, 0xFFF7E3D2, 0xFFFFF4E8, 0xFFFF5A4A, 0xFFB32619, 0xFFF2A93B, 0xFF9E6414,
            0xFF5AA9E6, 0xFF215F92, 0xFF4A1013, 0xFF140406, 0xFF22090C, 0xFF5B2226, 0xFFB08E8A,
            0xFF6E4A42, 0xFFEDD6C6, 0xFF7BD39B, 0xFF3A0C10, 0xFF120406, 0xFF5C171C, 0xFF24080B}),
        // Arcade blue: cold felt, cyan chips.
        new Palette("midnight", "MIDNIGHT ARCADE", new int[]{
            0xFF080B18, 0xFFE6EAF7, 0xFFF6F8FF, 0xFFFF5C7A, 0xFFB02840, 0xFF6FE3FF, 0xFF2496BC,
            0xFF6C7BFF, 0xFF3B47B5, 0xFF101B3C, 0xFF05070F, 0xFF0B1230, 0xFF2A3A6B, 0xFF8C9BC4,
            0xFF4A5680, 0xFFD3DAF0, 0xFF68E0A8, 0xFF0A1130, 0xFF04060F, 0xFF16234F, 0xFF0A1330}),
        // Gold rush: warm brown cloth, bright gold chips.
        new Palette("gold", "GOLD RUSH", new int[]{
            0xFF1A1206, 0xFFFBEFD0, 0xFFFFF9E8, 0xFFE0662A, 0xFF9C3A12, 0xFFF7C948, 0xFF9A6E0B,
            0xFF4FA8A0, 0xFF256B66, 0xFF5A4113, 0xFF160E03, 0xFF2A1F08, 0xFF6B5220, 0xFFC0A875,
            0xFF6E5A32, 0xFFF0E1BE, 0xFF8FD35A, 0xFF3E2C0A, 0xFF150E03, 0xFF5C441A, 0xFF2A1D06}),
        // Ink and paper: almost monochrome, red only for warnings.
        new Palette("noir", "NOIR DECK", new int[]{
            0xFF0D0D0F, 0xFFF2F0EA, 0xFFFCFAF4, 0xFFD64541, 0xFF97201D, 0xFFD9B25A, 0xFF956F1E,
            0xFF6C8CA8, 0xFF3E5B73, 0xFF17181C, 0xFF08090B, 0xFF131418, 0xFF3A3D44, 0xFF9A9DA6,
            0xFF565A64, 0xFFE2E0D8, 0xFF74C69D, 0xFF15161A, 0xFF07080A, 0xFF26282E, 0xFF121317}),
        // Bright candy table for screenshots and bright rooms.
        new Palette("bubble", "BUBBLEGUM", new int[]{
            0xFF2A1020, 0xFFFFF1F7, 0xFFFFFAFC, 0xFFFF4F8B, 0xFFC0265C, 0xFF4ED0C6, 0xFF1D8F88,
            0xFF7A6CF0, 0xFF4A3FBF, 0xFF5B1F44, 0xFF20091A, 0xFF3A1230, 0xFF7A3762, 0xFFD3A6C4,
            0xFF7A4F66, 0xFFFBE4EE, 0xFF63D68B, 0xFF521A38, 0xFF200916, 0xFF7A2A55, 0xFF3A1230}),
        // Flat and high contrast for bright screens.
        new Palette("ice", "ICE TABLE", new int[]{
            0xFF101418, 0xFFF2F5F8, 0xFFFFFFFF, 0xFFE23A4E, 0xFFA01428, 0xFF2B7FD8, 0xFF1A5697,
            0xFF2B7FD8, 0xFF1A5697, 0xFF1B2A38, 0xFF0A1118, 0xFF16222E, 0xFF37505F, 0xFF9DB2C0,
            0xFF4A5B68, 0xFFDDE7EE, 0xFF39B36B, 0xFF14212D, 0xFF080D12, 0xFF1D3140, 0xFF0F1922}),
    };

    private Theme() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Palette byId(String id) {
        for (Palette palette : ALL) {
            if (palette.id.equals(id)) return palette;
        }
        return ALL[0];
    }

    static Palette current(Context context) {
        return byId(prefs(context).getString(KEY_THEME, ALL[0].id));
    }

    static void save(Context context, String id) {
        prefs(context).edit().putString(KEY_THEME, byId(id).id).apply();
        Logs.d("theme", "theme " + id);
    }

    static boolean rotating(Context context) {
        return prefs(context).getBoolean(KEY_BACKGROUND, true);
    }

    static void setRotating(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_BACKGROUND, on).apply();
        Logs.d("theme", "rotating background " + (on ? "on" : "off"));
    }

    /** Copies a palette into Skin and the backdrop, then everything drawn next uses it. */
    static void apply(Palette palette) {
        Skin.apply(palette);
        Background.use(palette);
    }
}
