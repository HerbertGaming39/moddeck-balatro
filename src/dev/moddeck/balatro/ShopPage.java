package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The shop: browse GameBanana, GitHub and Thunderstore, filter by category, install. */
final class ShopPage extends Page implements Downloads.Listener {

    private static final String ALL = "ALL";

    private final List<Mod> gbMods = new ArrayList<Mod>();
    private final List<Mod> ghMods = new ArrayList<Mod>();
    private final List<Mod> tsMods = new ArrayList<Mod>();
    private final List<Mod> shown = new ArrayList<Mod>();
    private final Map<String, Bitmap> thumbs = new LinkedHashMap<String, Bitmap>();
    private final Set<String> loadingThumbs = new HashSet<String>();
    private final Set<String> installedNames = new HashSet<String>();
    private final Map<String, Downloads.Task> installs = new HashMap<String, Downloads.Task>();
    private final Set<String> faveKeys = new HashSet<String>();
    private boolean favesOnly;
    private boolean installedOnly;
    private String chipSignature = "";

    private String source = Mod.SOURCE_GAMEBANANA;
    private String query = "";
    private String category = ALL;
    private int gbPage = 0;
    private boolean gbDone = false;
    private boolean loading = false;
    private boolean tsLoading = false;

    private TextView tabGb;
    private TextView tabGh;
    private TextView tabTs;
    private EditText search;
    private LinearLayout chipRow;
    private HorizontalScrollView chipScroll;
    private ListView list;
    private Adapter adapter;
    private TextView empty;
    private TextView footerLabel;
    private View footer;
    private TextView countLabel;

    private final Runnable searchDebounce = new Runnable() {
        @Override
        public void run() {
            if (Mod.SOURCE_GITHUB.equals(source)) {
                loadGithub(query);
            } else {
                refresh();
            }
        }
    };

    ShopPage(MainActivity host) {
        super(host);
        build();
    }

    // ------------------------------------------------------------------ UI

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
        titles.addView(skin.title("SHOP"));
        titles.addView(skin.section("\u2660 MOD CATALOGUE"));
        header.addView(titles);

        countLabel = skin.text("", 9, Skin.MUTED, true);
        header.addView(countLabel);
        root.addView(header);

        LinearLayout tabs = new LinearLayout(host);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, skin.dp(10), 0, skin.dp(8));

        tabGb = skin.tab("GAMEBANANA", true);
        tabGh = skin.tab("GITHUB", false);
        tabTs = skin.tab("THUNDERSTORE", false);
        tabGb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectSource(Mod.SOURCE_GAMEBANANA);
            }
        });
        tabGh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectSource(Mod.SOURCE_GITHUB);
            }
        });
        tabTs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectSource(Mod.SOURCE_THUNDERSTORE);
            }
        });

        LinearLayout.LayoutParams tabParams =
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabParams.setMargins(0, 0, skin.dp(6), 0);
        tabs.addView(tabGb, tabParams);
        LinearLayout.LayoutParams middleParams =
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        middleParams.setMargins(0, 0, skin.dp(6), 0);
        tabs.addView(tabGh, middleParams);
        tabs.addView(tabTs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(tabs);

        search = new EditText(host);
        search.setHint("Search mods\u2026");
        search.setTextSize(12.5f);
        search.setSingleLine(true);
        search.setTextColor(Skin.CREAM);
        search.setHintTextColor(0xFF6F8B83);
        search.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 10, 2, Skin.GOLD_DEEP));
        search.setPadding(skin.dp(14), skin.dp(9), skin.dp(14), skin.dp(9));
        root.addView(search, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                query = text.toString().trim();
                // One debounce for every source: typing no longer rebuilds the whole
                // catalogue (and touches the Mods folder) on each keystroke.
                Work.cancel(searchDebounce);
                Work.ui(searchDebounce, 220);
            }
        });

        chipScroll = new HorizontalScrollView(host);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipRow = new LinearLayout(host);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(chipRow, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipParams.setMargins(0, skin.dp(8), 0, skin.dp(4));
        root.addView(chipScroll, chipParams);

        FrameLayout listBox = new FrameLayout(host);

        list = new ListView(host);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setVerticalScrollBarEnabled(false);

        adapter = new Adapter();
        list.setAdapter(adapter);

        empty = skin.body("Loading the deck\u2026");
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(skin.dp(24), skin.dp(36), skin.dp(24), skin.dp(36));

        listBox.addView(list, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listBox.addView(empty, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        list.setEmptyView(empty);

        footerLabel = skin.pill("LOAD MORE", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
        LinearLayout footerWrap = new LinearLayout(host);
        footerWrap.setPadding(0, skin.dp(8), 0, skin.dp(20));
        footerWrap.addView(footerLabel, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        footerLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                loadGameBanana(gbPage + 1);
            }
        });
        list.addFooterView(footerWrap, null, false);
        footer = footerWrap;
        footer.setVisibility(View.GONE);

        root.addView(listBox, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void selectSource(String next) {
        if (source.equals(next)) return;
        source = next;
        category = ALL;
        refreshTabs();
        Logs.d("shop", "source " + next);
        if (Mod.SOURCE_GITHUB.equals(next) && ghMods.isEmpty() && !loading) {
            loadGithub(query);
        } else if (Mod.SOURCE_THUNDERSTORE.equals(next) && tsMods.isEmpty() && !tsLoading) {
            loadThunderstore();
        } else {
            refresh();
        }
    }

    private void refreshTabs() {
        styleTab(tabGb, Mod.SOURCE_GAMEBANANA.equals(source));
        styleTab(tabGh, Mod.SOURCE_GITHUB.equals(source));
        styleTab(tabTs, Mod.SOURCE_THUNDERSTORE.equals(source));
        if (Mod.SOURCE_GITHUB.equals(source)) {
            search.setHint("Search GitHub for Balatro mods\u2026");
        } else if (Mod.SOURCE_THUNDERSTORE.equals(source)) {
            search.setHint("Search Thunderstore mods\u2026");
        } else {
            search.setHint("Search the loaded mods\u2026");
        }
    }

    private void styleTab(TextView view, boolean active) {
        if (active) {
            view.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 9, 3, Skin.INK));
            view.setTextColor(Skin.INK);
        } else {
            view.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
            view.setTextColor(Skin.MUTED);
        }
    }

    // --------------------------------------------------------------- state

    @Override
    void onShow() {
        Downloads.listen(this);
        refreshTabs();
        if (gbMods.isEmpty() && !loading) {
            loadCatalogue();
        } else {
            refresh();
        }
    }

    @Override
    void refresh() {
        // Installed names come from the cached scan, never from the folder itself: listing
        // Android/data on the UI thread is what made the shop freeze while it was busy.
        installedNames.clear();
        for (String name : host.installed()) {
            installedNames.add(name.toLowerCase(Locale.US));
        }
        faveKeys.clear();
        faveKeys.addAll(Faves.keys(host));

        shown.clear();
        List<Mod> pool = pool();
        String needle = query.toLowerCase(Locale.US);
        for (Mod mod : pool) {
            if (!ALL.equals(category) && !category.equalsIgnoreCase(mod.category)) continue;
            if (favesOnly && !faveKeys.contains(mod.key)) continue;
            if (installedOnly && !installed(mod)) continue;
            if (needle.length() > 0 && !matches(mod, needle)) continue;
            shown.add(mod);
        }
        adapter.notifyDataSetChanged();
        updateCounts();
        if (shown.isEmpty()) {
            if (favesOnly) {
                empty.setText("No favourites in this source yet.\nTap the \u2606 beside any mod to keep it here.");
            } else if (installedOnly) {
                empty.setText("Nothing from this source is installed yet.");
            } else if (Mod.SOURCE_GITHUB.equals(source)) {
                empty.setText("Search GitHub for a Balatro mod, e.g. \u201cCryptid\u201d.");
            } else if (loading || tsLoading) {
                empty.setText("Loading\u2026");
            } else {
                empty.setText("No mods match that search.");
            }
        }
        rebuildChips();
        updateFooter();
    }

    /** Matches name, author, category, description and the repository/folder name. */
    private static boolean matches(Mod mod, String needle) {
        if (contains(mod.name, needle)
            || contains(mod.author, needle)
            || contains(mod.category, needle)
            || contains(mod.description, needle)
            || contains(mod.repo, needle)
            || contains(mod.version, needle)) return true;
        // Several words in any order, e.g. "dice smods" or "crypt id".
        String[] words = needle.split("\\s+");
        if (words.length < 2) return false;
        String haystack = (nullToEmpty(mod.name) + " " + nullToEmpty(mod.author) + " "
            + nullToEmpty(mod.category) + " " + nullToEmpty(mod.description) + " "
            + nullToEmpty(mod.repo)).toLowerCase(Locale.US);
        for (String word : words) {
            if (word.length() > 1 && !haystack.contains(word)) return false;
        }
        return true;
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.US).contains(needle);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private List<Mod> pool() {
        if (Mod.SOURCE_GITHUB.equals(source)) return ghMods;
        if (Mod.SOURCE_THUNDERSTORE.equals(source)) return tsMods;
        return gbMods;
    }

    private void rebuildChips() {
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        for (Mod mod : pool()) {
            String value = mod.category == null ? "" : mod.category.trim();
            if (value.length() == 0) continue;
            Integer previous = counts.get(value);
            counts.put(value, previous == null ? 1 : previous + 1);
        }
        chipScroll.setVisibility(View.VISIBLE);

        List<String> names = new ArrayList<String>(counts.keySet());
        Collections.sort(names, new java.util.Comparator<String>() {
            @Override
            public int compare(String left, String right) {
                int count = counts.get(right) - counts.get(left);
                return count != 0 ? count : left.compareToIgnoreCase(right);
            }
        });
        if (names.size() > 9) names = new ArrayList<String>(names.subList(0, 9));
        if (!ALL.equals(category) && !counts.containsKey(category)) category = ALL;
        boolean categories = counts.size() > 1;
        if (!categories) {
            category = ALL;
            names = new ArrayList<String>();
        }

        // The chips only change when the catalogue or the active filter does, so a keystroke
        // no longer rebuilds every chip view.
        StringBuilder key = new StringBuilder().append(favesOnly).append(installedOnly).append(category);
        for (String name : names) key.append('|').append(name);
        if (key.toString().equals(chipSignature)) return;
        chipSignature = key.toString();

        chipRow.removeAllViews();
        chipRow.addView(filterChip("\u2605 FAVES", favesOnly, true), chipParams(0));
        chipRow.addView(filterChip("\u2713 INSTALLED", installedOnly, false), chipParams(6));
        if (categories) {
            chipRow.addView(chip("ALL", ALL.equals(category)), chipParams(6));
            for (String name : names) {
                chipRow.addView(chip(name.toUpperCase(Locale.US), name.equalsIgnoreCase(category)),
                    chipParams(6));
            }
        }
    }

    /** The two stateful filters that sit in front of the category chips. */
    private TextView filterChip(String label, boolean active, final boolean faves) {
        TextView view = skin.chip(label, active);
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (faves) favesOnly = !favesOnly;
                else installedOnly = !installedOnly;
                Logs.d("shop", "filter faves=" + favesOnly + " installed=" + installedOnly);
                refresh();
            }
        });
        return view;
    }

    private LinearLayout.LayoutParams chipParams(int leftMargin) {
        LinearLayout.LayoutParams params =
            new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(skin.dp(leftMargin), 0, 0, 0);
        return params;
    }

    private TextView chip(final String label, boolean active) {
        TextView view = skin.chip(label, active);
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                category = ALL.equals(label) ? ALL : label;
                Logs.d("shop", "category " + category);
                refresh();
            }
        });
        return view;
    }

    private void updateFooter() {
        boolean show = Mod.SOURCE_GAMEBANANA.equals(source) && !gbDone && !gbMods.isEmpty();
        footer.setVisibility(show ? View.VISIBLE : View.GONE);
        footerLabel.setText(loading ? "LOADING\u2026" : "LOAD MORE");
    }

    // ---------------------------------------------------------------- data

    /**
     * Loads the whole GameBanana catalogue instead of the first 24 mods.
     * Balatro has ~155 submissions, so searching used to miss anything past page one.
     */
    private void loadCatalogue() {
        if (loading) return;
        loading = true;
        empty.setText("Loading the catalogue\u2026");
        updateFooter();
        Logs.d("shop", "loading the full gamebanana catalogue");
        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<Mod> all = new ArrayList<Mod>();
                int page = 1;
                boolean complete = false;
                try {
                    while (!complete && page <= 10) {
                        Sources.Page result = Sources.gameBananaPage(page);
                        all.addAll(result.mods);
                        complete = result.complete || result.mods.isEmpty();
                        final int loaded = all.size();
                        final int currentPage = page;
                        final boolean done = complete;
                        Work.ui(new Runnable() {
                            @Override
                            public void run() {
                                gbMods.clear();
                                gbMods.addAll(all);
                                gbPage = currentPage;
                                gbDone = done;
                                loading = !done;
                                if (Mod.SOURCE_GAMEBANANA.equals(source)) refresh();
                                updateFooter();
                            }
                        });
                        page++;
                    }
                    Logs.d("shop", "catalogue loaded: " + all.size() + " mods in " + (page - 1) + " pages");
                } catch (final Exception error) {
                    Logs.e("shop", "catalogue load failed on page " + page, error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            if (gbMods.isEmpty()) {
                                empty.setText("Could not reach GameBanana.\nCheck your connection and pull to retry.");
                            }
                            updateFooter();
                        }
                    });
                }
            }
        });
    }

    private void loadGameBanana(final int page) {
        if (loading) return;
        loading = true;
        updateFooter();
        Logs.d("shop", "gamebanana page " + page);
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    final Sources.Page result = Sources.gameBananaPage(page);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            if (page == 1) gbMods.clear();
                            gbMods.addAll(result.mods);
                            gbPage = page;
                            gbDone = result.complete;
                            loading = false;
                            Logs.d("shop", "gamebanana page " + page + " → " + result.mods.size() + " mods");
                            if (Mod.SOURCE_GAMEBANANA.equals(source)) refresh();
                            updateFooter();
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("shop", "gamebanana page " + page + " failed", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            empty.setText("Could not reach GameBanana.\nCheck your connection and try again.");
                            updateFooter();
                        }
                    });
                }
            }
        });
    }

    private void loadGithub(final String term) {
        if (loading) return;
        loading = true;
        empty.setText("Searching GitHub\u2026");
        ghMods.clear();
        refresh();
        Logs.d("shop", "github search " + term);
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Mod> found = Sources.githubSearch(term);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            ghMods.clear();
                            ghMods.addAll(found);
                            loading = false;
                            Logs.d("shop", "github search → " + found.size() + " mods");
                            if (Mod.SOURCE_GITHUB.equals(source)) refresh();
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("shop", "github search failed", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            loading = false;
                            empty.setText("GitHub search failed.\nRate limits reset after a minute.");
                            updateFooter();
                        }
                    });
                }
            }
        });
    }

    private void loadThunderstore() {
        if (tsLoading) return;
        tsLoading = true;
        empty.setText("Loading Thunderstore\u2026");
        Logs.d("shop", "thunderstore list");
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Mod> found = Sources.thunderstoreList();
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            tsMods.clear();
                            tsMods.addAll(found);
                            tsLoading = false;
                            Logs.d("shop", "thunderstore → " + found.size() + " packages");
                            if (Mod.SOURCE_THUNDERSTORE.equals(source)) refresh();
                        }
                    });
                } catch (final Exception error) {
                    Logs.e("shop", "thunderstore list failed", error);
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            tsLoading = false;
                            empty.setText("Could not reach Thunderstore.\nCheck your connection and try again.");
                            updateFooter();
                        }
                    });
                }
            }
        });
    }

    // ------------------------------------------------------------- install

    /**
     * Hands the mod to the download queue instead of blocking the UI with a spinner.
     * Several installs can be queued at once; each one shows its own progress in DOWNLOADS.
     */
    private void install(final Mod mod) {
        if (!host.ensureAccess()) return;
        Downloads.Task running = installs.get(mod.key);
        if (running != null && !running.finished()) {
            host.toast(mod.name + " is already installing");
            return;
        }
        installs.put(mod.key, Downloads.enqueueMod(mod));
        Logs.d("install", "queued " + mod.source + " " + mod.key + " · " + mod.name);
        // Stay in the shop: the card shows the progress instead of sending you to DOWNLOADS.
        host.toast("Installing " + mod.name);
        updateRows();
    }

    private void details(final Mod mod) {
        StringBuilder body = new StringBuilder();
        body.append(skin.sourceName(mod.source));
        if (mod.metaLine().length() > 0) body.append(" · ").append(mod.metaLine());
        body.append("\n");
        if (mod.stat != null && mod.stat.length() > 0) body.append(mod.stat).append("\n");
        if (mod.description != null && mod.description.length() > 0) {
            body.append("\n").append(mod.description).append("\n");
        }
        body.append("\nInstalls into:\n").append(host.target().label())
            .append("\n(").append(host.target().mode()).append(")");

        AlertDialog.Builder builder = new AlertDialog.Builder(host);
        builder.setTitle(mod.name);
        builder.setMessage(body.toString());
        builder.setPositiveButton("Install", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                install(mod);
            }
        });
        builder.setNegativeButton("Close", null);
        if (mod.pageUrl != null && mod.pageUrl.startsWith("http")) {
            builder.setNeutralButton("Page", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    host.openUrl(mod.pageUrl);
                }
            });
        }
        builder.show();
    }

    // ------------------------------------------------------------- adapter

    private static final class Holder {
        Mod mod;
        ImageView thumb;
        TextView name;
        TextView meta;
        TextView stat;
        TextView install;
        TextView star;
        View stripe;
    }

    private View buildRow() {
        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, skin.dp(4), 0, skin.dp(4));

        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(skin.dp(7), skin.dp(8), skin.dp(9), skin.dp(8));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 3, Skin.INK));

        View stripe = new View(host);
        stripe.setLayoutParams(new LinearLayout.LayoutParams(skin.dp(5), skin.dp(50)));
        stripe.setBackground(skin.solid(Skin.RED, 3, Skin.INK));

        ImageView thumb = new ImageView(host);
        LinearLayout.LayoutParams thumbParams = new LinearLayout.LayoutParams(skin.dp(50), skin.dp(50));
        thumbParams.setMargins(skin.dp(8), 0, 0, 0);
        thumb.setLayoutParams(thumbParams);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(skin.box(0xFF0E2A22, 0xFF08170F, 8, 2, Skin.INK));

        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(skin.dp(9), 0, skin.dp(6), 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = skin.text("", 12, Skin.INK, true);
        name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        name.setMaxLines(2);

        TextView meta = skin.text("", 9.5f, Skin.META, false);
        meta.setMaxLines(1);

        TextView stat = skin.text("", 9, Skin.GOLD_DEEP, false);
        stat.setMaxLines(1);

        texts.addView(name);
        texts.addView(meta);
        texts.addView(stat);

        TextView star = skin.text("\u2606", 17, Skin.GOLD_DEEP, false);
        star.setGravity(Gravity.CENTER);
        star.setPadding(skin.dp(6), 0, skin.dp(6), 0);

        TextView install = skin.pill("INSTALL", Skin.RED, Skin.RED_DEEP, Skin.CREAM);
        install.setTextSize(8.5f);
        install.setPadding(skin.dp(9), skin.dp(8), skin.dp(9), skin.dp(8));

        card.addView(stripe);
        card.addView(thumb);
        card.addView(texts);
        card.addView(star);
        card.addView(install);
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Holder holder = new Holder();
        holder.thumb = thumb;
        holder.stripe = stripe;
        holder.name = name;
        holder.meta = meta;
        holder.stat = stat;
        holder.install = install;
        holder.star = star;
        wrap.setTag(holder);
        return wrap;
    }

    private final class Adapter extends BaseAdapter {

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int position) {
            return shown.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView == null ? buildRow() : convertView;
            Holder holder = (Holder) row.getTag();
            final Mod mod = shown.get(position);
            holder.mod = mod;

            holder.name.setText(mod.name.toUpperCase(Locale.US));
            holder.meta.setText(mod.metaLine());
            int tint = skin.sourceTint(mod.source);
            holder.stripe.setBackground(skin.solid(tint, 3, Skin.INK));

            StringBuilder stat = new StringBuilder();
            if (mod.stat != null && mod.stat.length() > 0) stat.append(mod.stat).append(" · ");
            stat.append(skin.sourceName(mod.source));
            if (installed(mod)) stat.append(" · \u2713 INSTALLED");
            holder.stat.setText(stat.toString());

            final boolean fave = faveKeys.contains(mod.key);
            holder.star.setText(fave ? "\u2605" : "\u2606");
            holder.star.setTextColor(fave ? Skin.GOLD_DEEP : Skin.MUTED);
            holder.star.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    boolean now = Faves.toggle(host, mod);
                    faveKeys.clear();
                    faveKeys.addAll(Faves.keys(host));
                    host.toast(now ? "Starred " + mod.name : "Unstarred " + mod.name);
                    refresh();
                }
            });
            paintInstall(holder, mod);

            holder.install.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    install(mod);
                }
            });
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    details(mod);
                }
            });

            holder.thumb.setTag(mod.thumbUrl);
            if (mod.thumbUrl != null && mod.thumbUrl.length() > 0) {
                loadThumb(mod.thumbUrl, holder.thumb);
            } else {
                holder.thumb.setImageBitmap(null);
            }
            return row;
        }
    }

    private String folderHint(Mod mod) {
        if (mod.repo == null) return mod.name;
        int slash = mod.repo.indexOf('/');
        return slash >= 0 ? mod.repo.substring(slash + 1) : mod.repo;
    }

    private boolean installed(Mod mod) {
        return installedNames.contains(mod.name.toLowerCase(Locale.US))
            || installedNames.contains(folderHint(mod).toLowerCase(Locale.US));
    }

    // ----------------------------------------------------------- queue state

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Downloads.forget(this);
    }

    @Override
    public void downloadsChanged() {
        if (isShown()) updateRows();
    }

    /** Labels each card's pill with what the queue is doing for that mod. */
    private void paintInstall(Holder holder, Mod mod) {
        Downloads.Task task = installs.get(mod.key);
        if (task != null) {
            switch (task.state) {
                case Downloads.QUEUED:
                    holder.install.setText("QUEUED");
                    return;
                case Downloads.RESOLVING:
                    holder.install.setText("LOOK UP");
                    return;
                case Downloads.DOWNLOADING:
                    holder.install.setText(task.percent > 0 ? task.percent + "%" : "GETTING");
                    return;
                case Downloads.INSTALLING:
                    holder.install.setText(task.percent > 0 ? "UNZIP " + task.percent + "%" : "UNZIP");
                    return;
                case Downloads.DONE:
                    installs.remove(mod.key);
                    holder.install.setText("INSTALLED");
                    return;
                case Downloads.FAILED:
                case Downloads.CANCELLED:
                    installs.remove(mod.key);
                    holder.install.setText("RETRY");
                    return;
                default:
                    break;
            }
        }
        holder.install.setText(installed(mod) ? "REINSTALL" : "INSTALL");
    }

    /** Repaints the visible cards only, so progress ticks never rebuild the list. */
    private void updateRows() {
        for (int i = 0; i < list.getChildCount(); i++) {
            Object tag = list.getChildAt(i).getTag();
            if (!(tag instanceof Holder)) continue;
            Holder holder = (Holder) tag;
            if (holder.mod != null) paintInstall(holder, holder.mod);
        }
        updateCounts();
    }

    private void updateCounts() {
        int running = 0;
        for (Downloads.Task task : installs.values()) {
            if (!task.finished()) running++;
        }
        String text = shown.size() + (shown.size() == 1 ? " MOD" : " MODS");
        if (running > 0) text += " · " + running + " INSTALLING";
        countLabel.setText(text);
    }

    /**
     * Decodes a cover at roughly the size it is drawn. GameBanana previews are often over
     * 1000 px wide; decoding them full size and caching them cost a lot of memory for a
     * 50 dp thumbnail.
     */
    private Bitmap decodeThumb(byte[] data) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        int target = Math.max(48, skin.dp(56));
        int sample = 1;
        while (longest / (sample * 2) >= target) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }

    private void loadThumb(final String url, final ImageView view) {
        Bitmap cached = thumbs.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageBitmap(null);
        if (loadingThumbs.contains(url)) return;
        loadingThumbs.add(url);
        Work.io(new Runnable() {
            @Override
            public void run() {
                Bitmap bitmap = null;
                try {
                    byte[] data = Http.getBytes(url, "image/*");
                    bitmap = decodeThumb(data);
                } catch (Exception error) {
                    Logs.d("thumb", "failed " + url + " · " + error);
                }
                final Bitmap ready = bitmap;
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        loadingThumbs.remove(url);
                        if (ready == null) return;
                        if (thumbs.size() > 120) thumbs.clear();
                        thumbs.put(url, ready);
                        // Paint the row that asked for it instead of rebinding the whole list.
                        if (url.equals(view.getTag())) view.setImageBitmap(ready);
                    }
                });
            }
        });
    }
}
