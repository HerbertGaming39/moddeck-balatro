package dev.moddeck.balatro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Mod Deck shell: sidebar navigation, the rotating table, and the download queue. */
public class MainActivity extends Activity implements Downloads.Listener {

    static final String VERSION = "2.1.0";
    private static final int REQUEST_FOLDER = 11;
    private static final int REQUEST_ARCHIVE = 12;

    private static final String[][] NAV = {
        {"shop", "\u2660", "SHOP"},
        {"random", "\u2684", "RANDOM"},
        {"library", "\u2663", "LIBRARY"},
        {"packs", "\u25A4", "PACKS"},
        {"play", "\u2665", "PLAY"},
        {"downloads", "\u25BC", "DOWNLOADS"},
        {"setup", "\u2666", "SETUP"},
        {"logs", "\u2605", "LOGS"},
        {"crash", "\u26A0", "CRASH"},
        {"features", "\u2699", "FEATURES"},
    };

    private Skin skin;
    private Background backdrop;
    private FrameLayout content;
    private final Map<String, Page> pages = new HashMap<String, Page>();
    private final Map<String, LinearLayout> railButtons = new HashMap<String, LinearLayout>();
    private final Map<String, TextView> railLabels = new HashMap<String, TextView>();
    private final Map<Integer, Integer> taskStates = new HashMap<Integer, Integer>();
    private final Set<Integer> installerOpened = new HashSet<Integer>();
    private String current = "shop";
    private volatile List<String> installedCache = Collections.emptyList();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Logs.init(this);
        Downloads.init(this);
        Theme.apply(Theme.current(this));
        skin = new Skin(this);
        Logs.d("app", "launch Mod Deck " + VERSION + " on " + Device.summary(this));
        Logs.d("app", "app version " + Device.appVersion(this)
            + " theme " + Theme.current(this).name
            + " background " + (Theme.rotating(this) ? "rotating" : "static"));

        ModsTarget target = ModsTarget.resolve(this);
        Logs.d("app", "mods=" + target.label() + " mode=" + target.mode()
            + " ready=" + target.ready() + " access=" + ModsFolder.hasAccess());
        Logs.d("app", "builds modded=" + Game.installed(this, Game.MODDED)
            + " vanilla=" + Game.installed(this, Game.VANILLA));

        buildShell();
        show("shop");
        Downloads.listen(this);
        scanInstalled(null);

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
        Work.ui(new Runnable() {
            @Override
            public void run() {
                if (Features.on(MainActivity.this, Features.AUTO_UPDATE)) {
                    Update.check(MainActivity.this, true);
                }
            }
        }, 1600);
        Work.ui(new Runnable() {
            @Override
            public void run() {
                whatsNew();
            }
        }, 1200);
    }

    /** The changelog shown once after the app updates to a new version. */
    private void whatsNew() {
        if (!Features.on(this, Features.WHATS_NEW)) return;
        if (VERSION.equals(Prefs.seenVersion(this))) return;
        Prefs.setSeenVersion(this, VERSION);
        Logs.d("app", "what's new for " + VERSION);
        new AlertDialog.Builder(this)
            .setTitle("Mod Deck " + VERSION + " is here")
            .setMessage("Everything in the deck is now optional and switchable in FEATURES.\n\n"
                + "\u2022 VERSIONS on every mod: install any published build, not just the newest.\n"
                + "\u2022 The library remembers what it installed, shows the version and can ROLLBACK.\n"
                + "\u2022 CHECK UPDATES scans your whole mod list.\n"
                + "\u2022 MODS OFF parks everything for troubleshooting; BACKUP zips the folder.\n"
                + "\u2022 CRASH reads a crash log and says what actually broke.\n"
                + "\u2022 LOGS now opens Balatro's own game logs too.\n"
                + "\u2022 Sort, shuffle, recent, hidden, notes, per-mod diagnosis, speed and time left.\n"
                + "\u2022 2.1: a RANDOM page that deals a chosen number of mods, with popularity min/max limits.\n\n"
                + Features.summary(this) + " — change any of it in FEATURES.")
            .setPositiveButton("Open FEATURES", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    show("features");
                }
            })
            .setNegativeButton("Close", null)
            .show();
    }

    /** Drops every cached page so feature switches take effect the next time one opens. */
    void clearPages() {
        Page keep = pages.get("features");
        pages.clear();
        if (keep != null) pages.put("features", keep);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ModsTarget.invalidate();
        ModsTarget.resolve(this);
        scanInstalled(new Runnable() {
            @Override
            public void run() {
                Page page = pages.get(current);
                if (page != null) page.refresh();
            }
        });
    }

    @Override
    protected void onDestroy() {
        Downloads.forget(this);
        super.onDestroy();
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
        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);

        backdrop = new Background(this);
        backdrop.setAnimated(Theme.rotating(this));
        root.addView(backdrop, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        // Slightly see-through so the turning table shows behind the sidebar.
        rail.setBackgroundColor((Skin.PANEL & 0x00FFFFFF) | 0xE0000000);
        rail.setPadding(skin.dp(6), skin.dp(10), skin.dp(6), skin.dp(10));
        rail.setLayoutParams(new LinearLayout.LayoutParams(
            skin.dp(74), ViewGroup.LayoutParams.MATCH_PARENT));

        TextView logo = skin.text("MD", 12, Skin.INK, true);
        logo.setTypeface(Skin.CONDENSED);
        logo.setGravity(Gravity.CENTER);
        logo.setLetterSpacing(0.04f);
        logo.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 9, 3, Skin.INK));
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(skin.dp(40), skin.dp(40));
        logoParams.setMargins(0, 0, 0, skin.dp(10));
        rail.addView(logo, logoParams);

        railButtons.clear();
        railLabels.clear();
        // Ten screens no longer fit on every phone: the rail scrolls instead of clipping.
        ScrollView navScroll = new ScrollView(this);
        navScroll.setVerticalScrollBarEnabled(false);
        LinearLayout navBox = new LinearLayout(this);
        navBox.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < NAV.length; i++) {
            LinearLayout button = railButton(NAV[i][0], NAV[i][1], NAV[i][2]);
            LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, skin.dp(42));
            params.setMargins(0, 0, 0, skin.dp(3));
            navBox.addView(button, params);
            railButtons.put(NAV[i][0], button);
        }
        navScroll.addView(navBox, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rail.addView(navScroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView version = skin.text("v" + VERSION, 7.5f, Skin.MUTED, false);
        version.setGravity(Gravity.CENTER);
        rail.addView(version);

        content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        shell.addView(rail);
        shell.addView(content);
        root.addView(shell, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        styleRail();
        updateDownloadsLabel();
    }

    private LinearLayout railButton(final String id, String glyph, String label) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(skin.dp(2), skin.dp(5), skin.dp(2), skin.dp(5));
        box.setClickable(true);
        box.setFocusable(true);

        TextView mark = skin.text(glyph, 15, Skin.CREAM, false);
        mark.setGravity(Gravity.CENTER);

        TextView name = skin.text(label, 7, Skin.MUTED, true);
        name.setGravity(Gravity.CENTER);
        name.setLetterSpacing(0.03f);
        name.setPadding(0, skin.dp(2), 0, 0);

        box.addView(mark);
        box.addView(name);
        railLabels.put(id, name);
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
        updateDownloadsLabel();
        Logs.d("nav", "page " + id);
    }

    private Page create(String id) {
        if ("random".equals(id)) return new RandomPage(this);
        if ("library".equals(id)) return new LibraryPage(this);
        if ("packs".equals(id)) return new PacksPage(this);
        if ("play".equals(id)) return new PlayPage(this);
        if ("downloads".equals(id)) return new DownloadsPage(this);
        if ("setup".equals(id)) return new SetupPage(this);
        if ("logs".equals(id)) return new LogsPage(this);
        if ("crash".equals(id)) return new CrashPage(this);
        if ("features".equals(id)) return new FeaturesPage(this);
        return new ShopPage(this);
    }

    /** Pages that changed the Mods folder call this so the visible page reloads. */
    void modsChanged() {
        ModsTarget.invalidate();
        ModsTarget.resolve(this);
        scanInstalled(new Runnable() {
            @Override
            public void run() {
                Page page = pages.get(current);
                if (page != null) page.refresh();
            }
        });
    }

    // ------------------------------------------------------------- helpers

    Skin skin() {
        return skin;
    }

    ModsTarget target() {
        return ModsTarget.resolve(this);
    }

    /** Names of the installed mod folders, refreshed off the UI thread. */
    List<String> installed() {
        return installedCache;
    }

    /** Lists the Mods folder on a worker thread, then hands the names to the UI. */
    void scanInstalled(final Runnable after) {
        final ModsTarget target = target();
        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<String> names = target.mods();
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        installedCache = names;
                        if (after != null) after.run();
                    }
                });
            }
        });
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    /** Sends plain text to whatever the user wants (a mod link, diagnostics). */
    void share(String text) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(intent, "Share"));
        } catch (Exception error) {
            Logs.e("app", "cannot share text", error);
            toast("No app can share that");
        }
    }

    /** Shares a backup zip through the same provider that hands out the update APK. */
    void shareFile(File file) {
        if (file == null || !file.isFile()) {
            toast("That file is gone");
            return;
        }
        try {
            Uri uri = ApkProvider.uriFor(this, file);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("application/zip");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Share backup"));
        } catch (Exception error) {
            Logs.e("app", "cannot share " + file.getName(), error);
            toast("No app can share that file");
        }
    }

    void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception error) {
            Logs.e("app", "cannot open " + url, error);
            toast("No app can open that link");
        }
    }

    // -------------------------------------------------------------- themes

    void applyTheme(String id) {
        Theme.Palette palette = Theme.byId(id);
        Theme.save(this, palette.id);
        Theme.apply(palette);
        skin = new Skin(this);
        String keep = current;
        pages.clear();
        buildShell();
        show(keep);
        toast("Theme: " + palette.name);
        Logs.d("theme", "applied " + palette.name);
    }

    void setRotatingBackground(boolean on) {
        Theme.setRotating(this, on);
        if (backdrop != null) backdrop.setAnimated(on);
        toast(on ? "Rotating table on" : "Static table");
    }

    // ------------------------------------------------------------ downloads

    @Override
    public void downloadsChanged() {
        updateDownloadsLabel();
        announce();
    }

    private void updateDownloadsLabel() {
        TextView label = railLabels.get("downloads");
        if (label == null) return;
        int count = Downloads.activeCount();
        label.setText(count > 0 ? "QUEUE " + count : "DOWNLOADS");
    }

    /** Toasts finished tasks and opens the installer for a downloaded update. */
    private void announce() {
        for (Downloads.Task task : Downloads.tasks()) {
            Integer previous = taskStates.get(task.id);
            taskStates.put(task.id, task.state);
            if (previous != null && previous == task.state) continue;
            if (previous == null) continue;

            if (task.state == Downloads.DONE) {
                if (task.apkFile != null) {
                    if (installerOpened.add(task.id)) Update.install(this, task.apkFile);
                } else {
                    toast(task.message.length() > 0 ? task.message + " — restart Balatro to load it"
                        : "Installed");
                    modsChanged();
                }
            } else if (task.state == Downloads.FAILED) {
                toast(task.title + " failed: " + task.detail);
            } else if (task.state == Downloads.CANCELLED) {
                Logs.d("downloads", "task " + task.id + " cancelled");
            }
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

    // ------------------------------------------------------ local mod zip

    /** Lets the user install a zip that is already on the phone, no download needed. */
    void pickArchive() {
        if (!ensureAccess()) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_ARCHIVE);
        } catch (Exception error) {
            Logs.e("import", "cannot open the file picker", error);
            toast("No file picker on this device");
        }
    }

    /** Copies the picked document into the cache, then hands it to the install queue. */
    private void handlePickedArchive(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            Logs.d("import", "file picker cancelled");
            return;
        }
        final Uri uri = data.getData();
        final String name = displayName(uri);
        toast("Reading " + name + "…");
        Logs.d("import", "picked " + uri + " · " + name);
        Work.io(new Runnable() {
            @Override
            public void run() {
                File copy = new File(getCacheDir(), "import-" + System.currentTimeMillis() + ".zip");
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("that file cannot be read");
                    OutputStream out = new FileOutputStream(copy);
                    try {
                        byte[] buffer = new byte[65536];
                        int read;
                        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                        out.flush();
                    } finally {
                        in.close();
                        out.close();
                    }
                    if (copy.length() < 64) throw new IOException("that file is empty");
                    Downloads.enqueueArchive(copy, name);
                    Logs.d("import", "queued " + name + " (" + copy.length() + " bytes)");
                } catch (final Exception error) {
                    copy.delete();
                    Logs.e("import", "cannot read the picked file", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            String reason = error.getMessage();
                            toast("Could not read that file — "
                                + (reason == null || reason.length() == 0 ? "try another one" : reason));
                        }
                    });
                }
            }
        });
    }

    private String displayName(Uri uri) {
        String name = null;
        android.database.Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (column >= 0) name = cursor.getString(column);
            }
        } catch (Exception error) {
            Logs.d("import", "no display name for " + uri + " · " + error);
        } finally {
            if (cursor != null) cursor.close();
        }
        if (name == null || name.length() == 0) name = uri.getLastPathSegment();
        return name == null || name.length() == 0 ? "picked.zip" : name;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ARCHIVE) {
            handlePickedArchive(resultCode, data);
            return;
        }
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
        ModsTarget.invalidate();
        ModsTarget target = ModsTarget.resolve(this);
        Logs.d("folder", "granted " + target.label());
        toast("Folder granted: " + target.label());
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
            .setNeutralButton(Features.on(this, Features.CRASH) ? "Explain" : "View log",
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        show(Features.on(MainActivity.this, Features.CRASH) ? "crash" : "logs");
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
