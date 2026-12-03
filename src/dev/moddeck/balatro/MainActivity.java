package dev.moddeck.balatro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mod Deck shell: sidebar navigation plus the page area. */
public class MainActivity extends Activity {

    static final String VERSION = "1.4.0";
    private static final int REQUEST_FOLDER = 11;

    private static final String[][] NAV = {
        {"shop", "\u2660", "SHOP"},
        {"library", "\u2663", "LIBRARY"},
        {"play", "\u2665", "PLAY"},
        {"setup", "\u2666", "SETUP"},
        {"logs", "\u2605", "LOGS"},
    };

    private Skin skin;
    private FrameLayout content;
    private final Map<String, Page> pages = new HashMap<String, Page>();
    private final Map<String, LinearLayout> railButtons = new HashMap<String, LinearLayout>();
    private String current = "shop";
    private ModsTarget mods;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Logs.init(this);
        skin = new Skin(this);
        Logs.d("app", "launch Mod Deck " + VERSION + " on " + Device.summary(this));
        Logs.d("app", "app version " + Device.appVersion(this));
        mods = ModsTarget.resolve(this);
        Logs.d("app", "mods=" + mods.label() + " mode=" + mods.mode()
            + " ready=" + mods.ready() + " access=" + ModsFolder.hasAccess()
            + " installed=" + mods.mods().size());
        Logs.d("app", "builds modded=" + Game.installed(this, Game.MODDED)
            + " vanilla=" + Game.installed(this, Game.VANILLA));

        buildShell();
        show("shop");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            try {
                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
            } catch (Exception error) {
                Logs.e("app", "storage permission request failed", error);
            }
        }
        Work.ui(new Runnable() {
            @Override
            public void run() {
                askForAccessIfNeeded();
            }
        }, 500);
        Work.ui(new Runnable() {
            @Override
            public void run() {
                handlePendingCrash();
            }
        }, 900);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mods = ModsTarget.resolve(this);
        Page page = pages.get(current);
        if (page != null) page.refresh();
    }

    @Override
    public void onBackPressed() {
        if (!"shop".equals(current)) {
            show("shop");
            return;
        }
        super.onBackPressed();
    }

    // ---------------------------------------------------------------- shell

    private void buildShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Skin.FELT, Skin.DEEP}));
        root.setFitsSystemWindows(true);

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setBackgroundColor(Skin.PANEL);
        rail.setPadding(skin.dp(6), skin.dp(12), skin.dp(6), skin.dp(10));
        rail.setLayoutParams(new LinearLayout.LayoutParams(skin.dp(74), ViewGroup.LayoutParams.MATCH_PARENT));

        TextView logo = skin.text("MD", 12, Skin.INK, true);
        logo.setTypeface(Skin.CONDENSED);
        logo.setGravity(Gravity.CENTER);
        logo.setLetterSpacing(0.04f);
        logo.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 9, 3, Skin.INK));
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(skin.dp(42), skin.dp(42));
        logoParams.setMargins(0, 0, 0, skin.dp(14));
        rail.addView(logo, logoParams);

        for (int i = 0; i < NAV.length; i++) {
            LinearLayout button = railButton(NAV[i][0], NAV[i][1], NAV[i][2]);
            LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, skin.dp(58));
            params.setMargins(0, 0, 0, skin.dp(6));
            rail.addView(button, params);
            railButtons.put(NAV[i][0], button);
        }

        View spacer = new View(this);
        rail.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        TextView version = skin.text("v" + VERSION, 7.5f, Skin.MUTED, false);
        version.setGravity(Gravity.CENTER);
        rail.addView(version);

        content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        root.addView(rail);
        root.addView(content);
        setContentView(root);
        styleRail();
    }

    private LinearLayout railButton(final String id, String glyph, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(skin.dp(2), skin.dp(7), skin.dp(2), skin.dp(7));
        box.setClickable(true);
        box.setFocusable(true);

        TextView mark = skin.text(glyph, 17, Skin.CREAM, false);
        mark.setGravity(Gravity.CENTER);

        TextView name = skin.text(label, 7.5f, Skin.MUTED, true);
        name.setGravity(Gravity.CENTER);
        name.setLetterSpacing(0.04f);
        name.setPadding(0, skin.dp(3), 0, 0);

        box.addView(mark);
        box.addView(name);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                show(id);
            }
        });
        return box;
    }

    private void styleRail() {
        for (Map.Entry<String, LinearLayout> entry : railButtons.entrySet()) {
            boolean active = entry.getKey().equals(current);
            LinearLayout box = entry.getValue();
            box.setBackground(active
                ? skin.box(Skin.CARD_TOP, Skin.CREAM, 10, 3, Skin.INK)
                : skin.solid(0x00000000, 10, 0x00000000));
            TextView mark = (TextView) box.getChildAt(0);
            TextView name = (TextView) box.getChildAt(1);
            mark.setTextColor(active ? Skin.INK : Skin.CREAM);
            name.setTextColor(active ? Skin.RED_DEEP : Skin.MUTED);
        }
    }

    void show(String id) {
        Page page = pages.get(id);
        if (page == null) {
            page = create(id);
            pages.put(id, page);
            Logs.d("nav", "created page " + id);
        }
        current = id;
        content.removeAllViews();
        content.addView(page, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        page.onShow();
        styleRail();
        Logs.d("nav", "page " + id);
    }

    private Page create(String id) {
        if ("library".equals(id)) return new LibraryPage(this);
        if ("play".equals(id)) return new PlayPage(this);
        if ("setup".equals(id)) return new SetupPage(this);
        if ("logs".equals(id)) return new LogsPage(this);
        return new ShopPage(this);
    }

    /** Pages that changed the Mods folder call this so the visible page reloads. */
    void modsChanged() {
        mods = ModsTarget.resolve(this);
        Page page = pages.get(current);
        if (page != null) page.refresh();
    }

    // ------------------------------------------------------------- helpers

    Skin skin() {
        return skin;
    }

    ModsTarget target() {
        mods = ModsTarget.resolve(this);
        return mods;
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception error) {
            Logs.e("app", "cannot open " + url, error);
            toast("No app can open that link");
        }
    }

    // -------------------------------------------------------------- folder

    /** Opens the system folder picker aimed at the game's save folder. */
    void pickModsFolder() {
        try {
            startActivityForResult(Storage.picker(this, pickerStartPath()), REQUEST_FOLDER);
        } catch (Exception error) {
            Logs.e("app", "cannot open the folder picker", error);
            toast("No folder picker on this device — use DIRECT PATH in SETUP");
        }
    }

    private String pickerStartPath() {
        String pkg = Game.installed(this, Game.MODDED);
        if (pkg == null) pkg = Game.MODDED_PACKAGES[0];
        return new File(ModsFolder.storageRoot(), "Android/data/" + pkg + "/files/save").getAbsolutePath();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_FOLDER) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            Logs.d("folder", "picker cancelled");
            return;
        }
        Uri tree = Storage.accept(this, data);
        if (tree == null) {
            toast("No folder came back from the picker");
            return;
        }
        mods = ModsTarget.resolve(this);
        Logs.d("folder", "granted " + mods.label() + " · " + mods.mods().size() + " mods");
        toast("Folder granted: " + mods.label());
        modsChanged();
        Page page = pages.get("setup");
        if (page instanceof SetupPage) ((SetupPage) page).refresh();
    }

    // --------------------------------------------------------------- crash

    private void handlePendingCrash() {
        final File[] crashes = Logs.crashes();
        if (crashes.length == 0) return;
        final File newest = crashes[crashes.length - 1];
        final String text = Logs.read(newest, 6000);
        Logs.d("crash", "found " + crashes.length + " crash file(s), newest " + newest.getName());

        if (Report.autoEnabled(this) && Report.hasToken(this)) {
            Report.send(this, "crash", text, new Report.Listener() {
                @Override
                public void done(boolean posted, String message) {
                    toast(message);
                    if (posted) newest.delete();
                }
            });
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("Mod Deck closed unexpectedly")
            .setMessage("A crash report from the last run is saved on your phone. "
                + "It includes the device, the app version, the mods folder and the last log lines.\n\nSend it to GitHub?")
            .setPositiveButton("Send report", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Logs.d("crash", "user accepted crash report");
                    Report.send(MainActivity.this, "crash", text, new Report.Listener() {
                        @Override
                        public void done(boolean posted, String message) {
                            toast(message);
                            if (posted) newest.delete();
                        }
                    });
                }
            })
            .setNeutralButton("View log", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    show("logs");
                }
            })
            .setNegativeButton("Not now", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Logs.d("crash", "user dismissed crash report");
                }
            })
            .show();
    }

    // -------------------------------------------------------------- access

    void askForAccessIfNeeded() {
        if (target().ready()) return;
        Logs.d("folder", "no usable mods folder yet · " + target().label());
        storageHelp();
    }

    boolean ensureAccess() {
        if (target().ready()) return true;
        storageHelp();
        return false;
    }

    /** The one dialog that explains Android 11+ and offers the system folder picker. */
    void storageHelp() {
        new AlertDialog.Builder(this)
            .setTitle("Pick the game's Mods folder")
            .setMessage("Android 11 and newer do not let one app write into another app's "
                + "Android/data folder, even with all-files access. The system folder picker can "
                + "grant it instead.\n\n"
                + "Tap CHOOSE FOLDER, open Android/data/<game>/files/save and tap "
                + "“Use this folder”.\n\nCurrent target: " + target().label())
            .setPositiveButton("Choose folder", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    pickModsFolder();
                }
            })
            .setNeutralButton("All files settings", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    openAllFilesSettings();
                }
            })
            .setNegativeButton("Later", null)
            .show();
    }

    void openAllFilesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
                return;
            } catch (Exception ignored) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    return;
                } catch (Exception alsoIgnored) {
                    // fall through
                }
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
        } catch (Exception error) {
            Logs.e("app", "cannot open app settings", error);
            toast("Open Settings → Apps → Mod Deck → Permissions");
        }
    }

    /** Diagnostics helper: does this device see the game package at all? */
    List<String> detectedBuilds() {
        List<String> found = new ArrayList<String>();
        PackageManager manager = getPackageManager();
        for (String pkg : ModsFolder.packages()) {
            try {
                manager.getPackageInfo(pkg, 0);
                found.add(pkg);
            } catch (Exception ignored) {
                // not installed
            }
        }
        return found;
    }
}
