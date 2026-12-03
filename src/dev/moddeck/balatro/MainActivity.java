package dev.moddeck.balatro;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Balatro mod browser, installer and launcher for Android. */
public class MainActivity extends Activity {

    private static final int INK = 0xFF07100D;
    private static final int CREAM = 0xFFF7EAD0;
    private static final int RED = 0xFFE94B3C;
    private static final int GOLD = 0xFFF3BA3F;
    private static final int MUTED = 0xFF9FBDB4;
    private static final int META = 0xFF5D6B55;

    private static final String SOURCE_GB = Mod.SOURCE_GAMEBANANA;
    private static final String SOURCE_GH = Mod.SOURCE_GITHUB;
    private static final String SOURCE_TS = Mod.SOURCE_THUNDERSTORE;

    private final List<Mod> gbMods = new ArrayList<Mod>();
    private final List<Mod> ghMods = new ArrayList<Mod>();
    private final List<Mod> tsMods = new ArrayList<Mod>();
    private final List<Mod> displayed = new ArrayList<Mod>();
    private final Map<String, Bitmap> thumbCache = new LinkedHashMap<String, Bitmap>();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(3);

    private String tab = SOURCE_GB;
    private String currentQuery = "";
    private int gbPage = 0;
    private boolean gbDone = false;
    private boolean loading = false;
    private boolean tsLoading = false;

    private File modsDir;

    private ListView list;
    private ModAdapter adapter;
    private EditText searchField;
    private TextView tabGb;
    private TextView tabGh;
    private TextView tabTs;
    private TextView statusText;
    private TextView emptyText;
    private View footer;
    private TextView footerLabel;

    private final Runnable githubDebounce = new Runnable() {
        @Override
        public void run() {
            loadGithub(currentQuery);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        modsDir = ModsFolder.resolve(this);
        buildUi();
        updateStatus();
        updateTabs();
        setEmpty("Loading the deck…");
        loadGameBanana(1);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        }
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                askForAccessIfNeeded();
            }
        }, 400);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (modsDir != null) updateStatus();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xFF16423A, 0xFF071310}));
        root.setFitsSystemWindows(true);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(18), dp(16), dp(8));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("MOD DECK");
        title.setTextSize(23);
        title.setTextColor(CREAM);
        title.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) title.setLetterSpacing(0.1f);

        TextView subtitle = new TextView(this);
        subtitle.setText("Balatro mods for Android");
        subtitle.setTextSize(11);
        subtitle.setTextColor(MUTED);

        titleBox.addView(title);
        titleBox.addView(subtitle);

        TextView launch = pill("▶  LAUNCH", RED, Color.WHITE);
        launch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchGame();
            }
        });

        header.addView(titleBox);
        header.addView(launch);
        root.addView(header);

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(dp(16), 0, dp(16), dp(8));

        statusText = new TextView(this);
        statusText.setTextSize(10.5f);
        statusText.setTextColor(0xFF8FADA4);
        statusText.setSingleLine(true);
        statusText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFolderDialog();
            }
        });

        TextView modsButton = pill("MODS", 0x33F7EAD0, CREAM);
        modsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showModsDialog();
            }
        });

        statusRow.addView(statusText);
        statusRow.addView(modsButton);
        root.addView(statusRow);

        LinearLayout tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setPadding(dp(16), dp(2), dp(16), dp(6));

        tabGb = pill("GAMEBANANA", CREAM, INK);
        tabGh = pill("GITHUB", 0x22F7EAD0, 0xFFB8CDC6);
        tabTs = pill("THUNDERSTORE", 0x22F7EAD0, 0xFFB8CDC6);
        tabGb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(SOURCE_GB);
            }
        });
        tabGh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(SOURCE_GH);
            }
        });
        tabTs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(SOURCE_TS);
            }
        });

        LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabParams.setMargins(0, 0, dp(8), 0);
        tabsRow.addView(tabGb, tabParams);

        LinearLayout.LayoutParams middleTabParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        middleTabParams.setMargins(0, 0, dp(8), 0);
        tabsRow.addView(tabGh, middleTabParams);

        LinearLayout.LayoutParams lastTabParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabsRow.addView(tabTs, lastTabParams);
        root.addView(tabsRow);

        searchField = new EditText(this);
        searchField.setHint("Search mods…");
        searchField.setTextSize(13);
        searchField.setSingleLine(true);
        searchField.setTextColor(CREAM);
        searchField.setHintTextColor(0xFF6F8B83);
        searchField.setBackground(rounded(0x66071310, 10, 0x55F7EAD0));
        searchField.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams searchParams =
            new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchParams.setMargins(dp(16), dp(4), dp(16), dp(10));
        root.addView(searchField, searchParams);
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                currentQuery = s.toString().trim();
                if (tab.equals(SOURCE_GH)) {
                    main.removeCallbacks(githubDebounce);
                    main.postDelayed(githubDebounce, 600);
                } else {
                    refreshList();
                }
            }
        });

        FrameLayout listBox = new FrameLayout(this);

        list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setVerticalScrollBarEnabled(false);

        adapter = new ModAdapter();
        list.setAdapter(adapter);

        emptyText = new TextView(this);
        emptyText.setTextSize(13);
        emptyText.setTextColor(MUTED);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(28), dp(40), dp(28), dp(40));
        FrameLayout.LayoutParams emptyParams = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        listBox.addView(list, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listBox.addView(emptyText, emptyParams);
        list.setEmptyView(emptyText);

        footerLabel = pill("LOAD MORE", GOLD, INK);
        FrameLayout footerWrap = new FrameLayout(this);
        footerWrap.setPadding(dp(16), dp(10), dp(16), dp(24));
        footerWrap.addView(footerLabel, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        footer = footerWrap;
        footerLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadGameBanana(gbPage + 1);
            }
        });
        list.addFooterView(footerWrap, null, false);
        footerWrap.setVisibility(View.GONE);
        footer = footerWrap;
        footerLabel.setVisibility(View.VISIBLE);

        root.addView(listBox, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private TextView pill(String label, int background, int textColor) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(10);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) view.setLetterSpacing(0.06f);
        view.setTextColor(textColor);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(12), dp(9), dp(12), dp(9));
        view.setBackground(rounded(background, 9, INK));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    private Drawable rounded(int color, int radiusDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setColor(color);
        drawable.setStroke(dp(2), strokeColor);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    // --------------------------------------------------------------- state

    private void switchTab(String next) {
        if (tab.equals(next)) return;
        tab = next;
        updateTabs();
        if (tab.equals(SOURCE_GH) && ghMods.isEmpty() && !loading) {
            loadGithub(currentQuery);
        } else if (tab.equals(SOURCE_TS) && tsMods.isEmpty()) {
            if (tsLoading) {
                refreshList();
                setEmpty("Loading Thunderstore…");
            } else {
                loadThunderstore();
            }
        } else {
            refreshList();
        }
    }

    private void updateTabs() {
        styleTab(tabGb, tab.equals(SOURCE_GB));
        styleTab(tabGh, tab.equals(SOURCE_GH));
        styleTab(tabTs, tab.equals(SOURCE_TS));
        if (tab.equals(SOURCE_GH)) {
            searchField.setHint("Search GitHub for Balatro mods…");
        } else if (tab.equals(SOURCE_TS)) {
            searchField.setHint("Search Thunderstore mods…");
        } else {
            searchField.setHint("Search the loaded mods…");
        }
    }

    private void styleTab(TextView view, boolean active) {
        view.setBackground(rounded(active ? CREAM : 0x22F7EAD0, 9, active ? INK : 0x44F7EAD0));
        view.setTextColor(active ? INK : 0xFFB8CDC6);
    }

    private void updateStatus() {
        if (statusText == null) return;
        String root = ModsFolder.storageRoot().getAbsolutePath();
        String path = modsDir.getAbsolutePath().replace(root, "");
        int count = ModsFolder.installed(modsDir).size();
        String prefix = ModsFolder.hasAccess() ? "" : "⚠ ";
        statusText.setText(prefix + path + " · " + count + (count == 1 ? " mod" : " mods"));
    }

    private void setEmpty(String message) {
        emptyText.setText(message);
    }

    private void updateFooter() {
        boolean show = tab.equals(SOURCE_GB) && !gbDone && !gbMods.isEmpty();
        footer.setVisibility(show ? View.VISIBLE : View.GONE);
        footerLabel.setText(loading ? "LOADING…" : "LOAD MORE");
    }

    private void refreshList() {
        displayed.clear();
        if (tab.equals(SOURCE_GH)) {
            displayed.addAll(ghMods);
        } else {
            List<Mod> pool = tab.equals(SOURCE_TS) ? tsMods : gbMods;
            String needle = currentQuery.toLowerCase();
            for (Mod mod : pool) {
                if (needle.length() == 0
                    || mod.name.toLowerCase().contains(needle)
                    || mod.author.toLowerCase().contains(needle)
                    || mod.category.toLowerCase().contains(needle)) {
                    displayed.add(mod);
                }
            }
        }
        adapter.notifyDataSetChanged();
        if (displayed.isEmpty()) {
            if (tab.equals(SOURCE_GB) || tab.equals(SOURCE_TS)) {
                setEmpty("No mods match that search.");
            } else {
                setEmpty("Search GitHub for a Balatro mod, e.g. “Cryptid”.");
            }
        }
        updateFooter();
    }

    // --------------------------------------------------------------- data

    private void loadGameBanana(final int page) {
        if (loading) return;
        loading = true;
        updateFooter();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final Sources.Page result = Sources.gameBananaPage(page);
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (page == 1) gbMods.clear();
                            gbMods.addAll(result.mods);
                            gbPage = page;
                            gbDone = result.complete;
                            loading = false;
                            if (tab.equals(SOURCE_GB)) refreshList();
                            updateFooter();
                        }
                    });
                } catch (final Exception error) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            toast("GameBanana: " + error.getMessage());
                            setEmpty("Could not reach GameBanana.\nCheck your connection and try again.");
                            updateFooter();
                        }
                    });
                }
            }
        }).start();
    }

    private void loadGithub(final String query) {
        if (loading) return;
        loading = true;
        setEmpty("Searching GitHub…");
        ghMods.clear();
        refreshList();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Mod> found = Sources.githubSearch(query);
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            ghMods.clear();
                            ghMods.addAll(found);
                            loading = false;
                            if (tab.equals(SOURCE_GH)) refreshList();
                        }
                    });
                } catch (final Exception error) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            toast("GitHub: " + error.getMessage());
                            setEmpty("GitHub search failed.\nRate limits reset after a minute.");
                            updateFooter();
                        }
                    });
                }
            }
        }).start();
    }

    private void loadThunderstore() {
        if (tsLoading) return;
        tsLoading = true;
        setEmpty("Loading Thunderstore…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Mod> found = Sources.thunderstoreList();
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            tsMods.clear();
                            tsMods.addAll(found);
                            tsLoading = false;
                            if (tab.equals(SOURCE_TS)) refreshList();
                        }
                    });
                } catch (final Exception error) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            tsLoading = false;
                            toast("Thunderstore: " + error.getMessage());
                            setEmpty("Could not reach Thunderstore.\nCheck your connection and try again.");
                            updateFooter();
                        }
                    });
                }
            }
        }).start();
    }

    // ------------------------------------------------------------- install

    private void install(final Mod mod) {
        if (!ensureAccess()) return;

        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("Downloading " + mod.name + "…");
        progress.setCancelable(false);
        progress.show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                String success = null;
                String failure = null;
                Sources.Download target = null;
                try {
                    if (mod.source.equals(Mod.SOURCE_GAMEBANANA)) {
                        target = Sources.gameBananaDownload(mod.gbId);
                    } else if (mod.source.equals(Mod.SOURCE_THUNDERSTORE)) {
                        target = Sources.thunderstoreDownload(mod.repo, mod.version);
                    } else {
                        target = Sources.githubDownload(mod.repo);
                    }
                    byte[] archive = Http.getBytes(target.url, "application/zip, application/octet-stream, */*");
                    if (archive.length < 64) throw new Exception("The download was empty");
                    modsDir = ModsFolder.resolve(MainActivity.this);
                    Installer.Result result = Installer.install(modsDir, archive, target.folderHint);
                    success = mod.name + " → Mods/" + result.folder;
                } catch (Exception error) {
                    failure = error.getMessage() == null ? error.toString() : error.getMessage();
                }

                final String ok = success;
                final String bad = failure;
                final Sources.Download usedTarget = target;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        progress.dismiss();
                        if (bad == null) {
                            toast(ok + "\nRestart Balatro to load it.");
                            updateStatus();
                        } else {
                            showInstallFailure(mod, bad, usedTarget);
                        }
                    }
                });
            }
        }).start();
    }

    private void showInstallFailure(final Mod mod, String reason, final Sources.Download target) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Install failed");
        builder.setMessage(mod.name + "\n\n" + reason);
        builder.setPositiveButton("Close", null);
        if (mod.pageUrl != null && mod.pageUrl.startsWith("http")) {
            builder.setNeutralButton("Open page", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        target != null && target.pageUrl != null ? target.pageUrl : mod.pageUrl)));
                }
            });
        }
        if (!ModsFolder.hasAccess()) {
            builder.setNegativeButton("Grant access", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    openAllFilesSettings();
                }
            });
        }
        builder.show();
    }

    // -------------------------------------------------------------- modals

    private void showDetails(final Mod mod) {
        StringBuilder body = new StringBuilder();
        if (mod.metaLine().length() > 0) body.append(mod.metaLine()).append("\n");
        if (mod.stat != null && mod.stat.length() > 0) body.append(mod.stat).append("\n");
        if (mod.description != null && mod.description.length() > 0) body.append("\n").append(mod.description).append("\n");
        body.append("\nInstalls into:\n").append(modsDir.getAbsolutePath());

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(mod.name);
        builder.setMessage(body.toString());
        builder.setPositiveButton("Install", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                install(mod);
            }
        });
        builder.setNeutralButton("Page", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(mod.pageUrl)));
            }
        });
        builder.setNegativeButton("Close", null);
        builder.show();
    }

    private void showModsDialog() {
        modsDir = ModsFolder.resolve(this);
        final List<String> installed = ModsFolder.installed(modsDir);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Installed · " + installed.size());
        if (installed.isEmpty()) {
            builder.setMessage("Nothing in\n" + modsDir.getAbsolutePath());
        } else {
            builder.setMessage("Tap a mod to remove it.\n" + modsDir.getAbsolutePath());
            builder.setItems(installed.toArray(new String[0]), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    confirmDelete(new File(modsDir, installed.get(which)));
                }
            });
        }
        builder.setPositiveButton("Close", null);
        builder.show();
    }

    private void confirmDelete(final File folder) {
        new AlertDialog.Builder(this)
            .setTitle("Remove " + folder.getName() + "?")
            .setMessage("This deletes the folder from your Mods directory.")
            .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    if (ModsFolder.deleteRecursive(folder)) {
                        toast(folder.getName() + " removed");
                    } else {
                        toast("Could not remove " + folder.getName());
                    }
                    updateStatus();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showFolderDialog() {
        final List<File> candidates = ModsFolder.candidates();
        final String[] labels = new String[candidates.size()];
        String root = ModsFolder.storageRoot().getAbsolutePath();
        for (int i = 0; i < candidates.size(); i++) {
            File file = candidates.get(i);
            String suffix = file.isDirectory() ? "  ✓" : "";
            labels[i] = file.getAbsolutePath().replace(root, "") + suffix;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Mods folder");
        builder.setMessage(ModsFolder.hasAccess()
            ? "Pick the folder of your modded Balatro build. ✓ = already on disk."
            : "No 'All files access' yet — installs will fail until it is granted.");
        builder.setItems(labels, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                ModsFolder.setPath(MainActivity.this, candidates.get(which).getAbsolutePath());
                modsDir = ModsFolder.resolve(MainActivity.this);
                updateStatus();
                toast("Mods folder set");
            }
        });
        builder.setNeutralButton("Custom…", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                askCustomPath();
            }
        });
        builder.setNegativeButton("Access", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                openAllFilesSettings();
            }
        });
        builder.setPositiveButton("Close", null);
        builder.show();
    }

    private void askCustomPath() {
        final EditText input = new EditText(this);
        input.setText(modsDir.getAbsolutePath());
        input.setTextSize(12);
        input.setSingleLine(false);

        new AlertDialog.Builder(this)
            .setTitle("Custom Mods path")
            .setView(input)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    String value = input.getText().toString().trim();
                    if (value.length() > 0) {
                        ModsFolder.setPath(MainActivity.this, value);
                        modsDir = ModsFolder.resolve(MainActivity.this);
                        updateStatus();
                    }
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    // ------------------------------------------------------------- launch

    private void launchGame() {
        PackageManager manager = getPackageManager();
        for (String pkg : ModsFolder.PACKAGES) {
            Intent intent = manager.getLaunchIntentForPackage(pkg);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            }
        }
        new AlertDialog.Builder(this)
            .setTitle("No modded Balatro found")
            .setMessage("Mod Deck manages modded Android builds — the Play Store version has no mod support.\n\n"
                + "Build one with Lovely Mobile Maker or balatro-portrait-mobile, install it, then come back.")
            .setPositiveButton("OK", null)
            .show();
    }

    // ------------------------------------------------------------- access

    private boolean ensureAccess() {
        if (ModsFolder.hasAccess()) return true;
        askForAccessIfNeeded();
        return false;
    }

    private void askForAccessIfNeeded() {
        if (ModsFolder.hasAccess()) return;
        new AlertDialog.Builder(this)
            .setTitle("Allow file access")
            .setMessage("Mod Deck writes mods into Balatro's app folder (Android/data). "
                + "Android only allows that with the “All files access” permission.")
            .setPositiveButton("Open settings", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    openAllFilesSettings();
                }
            })
            .setNegativeButton("Later", null)
            .show();
    }

    private void openAllFilesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
                startActivity(intent);
                return;
            } catch (Exception ignored) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    return;
                } catch (Exception alsoIgnored) {
                    // fall through to the generic settings screen
                }
            }
        }
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {
            toast("Open Settings → Apps → Mod Deck → Permissions");
        }
    }

    // ------------------------------------------------------------- adapter

    private final class Holder {
        View wrap;
        ImageView thumb;
        TextView name;
        TextView meta;
        TextView stat;
        TextView install;
    }

    private View buildRow() {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(14), dp(6), dp(14), dp(6));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(rounded(CREAM, 14, INK));

        ImageView thumb = new ImageView(this);
        LinearLayout.LayoutParams thumbParams = new LinearLayout.LayoutParams(dp(56), dp(56));
        thumb.setLayoutParams(thumbParams);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(rounded(0xFF12332C, 10, INK));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(10), 0, dp(8), 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setTextSize(12.5f);
        name.setTextColor(INK);
        name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        name.setMaxLines(2);

        TextView meta = new TextView(this);
        meta.setTextSize(10.5f);
        meta.setTextColor(META);
        meta.setMaxLines(1);

        TextView stat = new TextView(this);
        stat.setTextSize(10);
        stat.setTextColor(0xFF6B7A63);
        stat.setMaxLines(1);

        texts.addView(name);
        texts.addView(meta);
        texts.addView(stat);

        TextView install = pill("INSTALL", RED, Color.WHITE);

        card.addView(thumb);
        card.addView(texts);
        card.addView(install);

        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrap.addView(card, cardParams);

        Holder holder = new Holder();
        holder.wrap = wrap;
        holder.thumb = thumb;
        holder.name = name;
        holder.meta = meta;
        holder.stat = stat;
        holder.install = install;
        wrap.setTag(holder);
        return wrap;
    }

    private final class ModAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return displayed.size();
        }

        @Override
        public Object getItem(int position) {
            return displayed.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView == null ? buildRow() : convertView;
            Holder holder = (Holder) row.getTag();
            final Mod mod = displayed.get(position);

            holder.name.setText(mod.name.toUpperCase());
            holder.meta.setText(mod.metaLine());
            String stat = mod.stat;
            if (stat == null || stat.length() == 0) {
                stat = mod.source.equals(Mod.SOURCE_GITHUB)
                    ? "GitHub"
                    : mod.source.equals(Mod.SOURCE_THUNDERSTORE) ? "Thunderstore" : "GameBanana";
            }
            holder.stat.setText(stat);
            holder.install.setText("INSTALL");

            holder.install.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    install(mod);
                }
            });
            holder.wrap.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showDetails(mod);
                }
            });

            if (mod.thumbUrl != null && mod.thumbUrl.length() > 0) {
                loadThumb(mod.thumbUrl, holder.thumb);
            } else {
                holder.thumb.setImageBitmap(null);
            }
            return row;
        }
    }

    private void loadThumb(final String url, final ImageView view) {
        Bitmap cached = thumbCache.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageBitmap(null);
        pool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] data = Http.getBytes(url, "image/*");
                    final Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (bitmap == null) return;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (thumbCache.size() > 160) thumbCache.clear();
                            thumbCache.put(url, bitmap);
                            adapter.notifyDataSetChanged();
                        }
                    });
                } catch (Exception ignored) {
                    // thumbnail is optional
                }
            }
        });
    }
}
