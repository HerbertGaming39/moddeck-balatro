package dev.moddeck.balatro;

import android.widget.FrameLayout;

/** One screen of the app, hosted in MainActivity's content area. */
abstract class Page extends FrameLayout {

    final MainActivity host;
    final Skin skin;

    Page(MainActivity host) {
        super(host);
        this.host = host;
        this.skin = host.skin();
        // Transparent so the rotating table shows through behind every page.
        setBackgroundColor(0x00000000);
    }

    /** Called every time the page becomes visible. */
    abstract void onShow();

    /** Called when mods changed elsewhere. */
    void refresh() {
    }
}
