package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * RANDOM: deals a handful of mods from the whole catalogue instead of scrolling it.
 *
 * The point is discovery with limits: how many cards to deal, which source, and a popularity
 * floor and ceiling (views on GameBanana, stars on GitHub, downloads on Thunderstore), so the
 * draw can be "only hidden gems" or "only the big ones". Installed, starred and hidden mods
 * can be kept out of the deck.
 */
final class RandomPage extends Page implements Downloads.Listener {

    private static final String ALL = "all";
    private static final int MAX_CARDS = 12;

    /** Popularity presets. 0 means "no limit". */
    private static final int[] FLOORS = {0, 10, 100, 1000, 10000};
    private static final String[] FLOOR_NAMES = {"ANY", "10+", "100+", "1K+", "10K+"};
    private static final int[] CEILINGS = {0, 100, 1000, 10000, 100000};
    private static final String[] CEILING_NAMES = {"ANY", "\u2264100", "\u22641K", "\u226410K", "\u2264100K"};

    private final List<Mod> pool = new ArrayList<Mod>();
    private final List<Mod> drawn = new ArrayList<Mod>();
    private final List<Holder> holders = new ArrayList<Holder>();
    private final Map<String, Downloads.Task> installs = new HashMap<String, Downloads.Task>();
    private final Map<String, Bitmap> thumbs = new LinkedHashMap<String, Bitmap>();
    private final Set<String> loadingThumbs = new HashSet<String>();
    private final Set<String> installedNames = new HashSet<String>();

    private String source = ALL;
    private String poolSource = "";
    private int count = 3;
    private int floor = 0;
    private int ceiling = 0;
    private boolean skipInstalled = true;
    private boolean skipFaves;
    private boolean loading;

    private TextView status;
    private TextView sourceAll;
    private TextView sourceGb;
    private TextView sourceGh;
    private TextView sourceTs;
    private TextView countLabel;
    private TextView floorPill;
    private TextView ceilingPill;
    private TextView skipInstalledChip;
    private TextView skipFavesChip;
    private LinearLayout results;

    RandomPage(MainActivity host) {
        super(host);
        build();
    }

    // ------------------------------------------------------------------ UI

    private void build() {
        LinearLayout root = new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(skin.dp(14), skin.dp(14), skin.dp(14), 0);

        LinearLayout header = new LinearLayout(host);
        header.setOrientation(LinearLayout.VERTICAL);
        header.addView(skin.title("RANDOM"));
        header.addView(skin.section("\u2684 DRAW FROM THE DECK"));
        root.addView(header);

        status = skin.text("", 9, Skin.MUTED, false);
        status.setPadding(0, skin.dp(6), 0, skin.dp(6));
        root.addView(status);

        LinearLayout controls = new LinearLayout(host);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(skin.dp(11), skin.dp(10), skin.dp(11), skin.dp(11));
        controls.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 12, 2, Skin.PANEL_EDGE));

        controls.addView(rowLabel("SOURCE"));
        HorizontalScrollView sourceScroll = new HorizontalScrollView(host);
        sourceScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout sources = new LinearLayout(host);
        sources.setOrientation(LinearLayout.HORIZONTAL);
        sourceAll = sourceChip("ALL", ALL);
        sourceGb = sourceChip("GAMEBANANA", Mod.SOURCE_GAMEBANANA);
        sourceGh = sourceChip("GITHUB", Mod.SOURCE_GITHUB);
        sourceTs = sourceChip("THUNDERSTORE", Mod.SOURCE_THUNDERSTORE);
        sources.addView(sourceAll);
        sources.addView(sourceGb, gap(6));
        sources.addView(sourceGh, gap(6));
        sources.addView(sourceTs, gap(6));
        sourceScroll.addView(sources);
        LinearLayout.LayoutParams sourceParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sourceParams.setMargins(0, skin.dp(6), 0, 0);
        controls.addView(sourceScroll, sourceParams);

        controls.addView(rowLabel("CARDS PER DEAL"), top(10));
        LinearLayout countRow = new LinearLayout(host);
        countRow.setOrientation(LinearLayout.HORIZONTAL);
        countRow.setGravity(Gravity.CENTER_VERTICAL);
        countRow.addView(stepButton("\u2212", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                count = Math.max(1, count - 1);
                paintControls();
            }
        }));
        countLabel = skin.text("", 10, Skin.GOLD, true);
        countLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(skin.dp(40),
            ViewGroup.LayoutParams.WRAP_CONTENT);
        countRow.addView(countLabel, countParams);
        countRow.addView(stepButton("+", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                count = Math.min(MAX_CARDS, count + 1);
                paintControls();
            }
        }));
        controls.addView(countRow, top(4));

        controls.addView(rowLabel("POPULARITY  (VIEWS / STARS / DOWNLOADS)"), top(10));
        LinearLayout rangeRow = new LinearLayout(host);
        rangeRow.setOrientation(LinearLayout.HORIZONTAL);
        rangeRow.setGravity(Gravity.CENTER_VERTICAL);
        floorPill = rangePill("", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                floor = (floor + 1) % FLOORS.length;
                keepRangeSane();
                paintControls();
            }
        });
        ceilingPill = rangePill("", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ceiling = (ceiling + 1) % CEILINGS.length;
                keepRangeSane();
                paintControls();
            }
        });
        rangeRow.addView(floorPill);
        TextView dash = skin.text("to", 9, Skin.MUTED, false);
        dash.setPadding(skin.dp(6), 0, skin.dp(6), 0);
        rangeRow.addView(dash);
        rangeRow.addView(ceilingPill);
        controls.addView(rangeRow, top(4));

        LinearLayout filters = new LinearLayout(host);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        filters.setPadding(0, skin.dp(9), 0, 0);
        skipInstalledChip = skin.chip("", skipInstalled);
        skipInstalledChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                skipInstalled = !skipInstalled;
                paintControls();
            }
        });
        skipFavesChip = skin.chip("", skipFaves);
        skipFavesChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                skipFaves = !skipFaves;
                paintControls();
            }
        });
        filters.addView(skipInstalledChip);
        filters.addView(skipFavesChip, gap(6));
        controls.addView(filters);

        TextView deal = skin.pill("\u2684  DEAL THE CARDS", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
        deal.setTextSize(10);
        deal.setPadding(skin.dp(12), skin.dp(12), skin.dp(12), skin.dp(12));
        deal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                ensurePool();
            }
        });
        controls.addView(deal, top(11));
        root.addView(controls);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        results = new LinearLayout(host);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setPadding(0, skin.dp(10), 0, skin.dp(20));
        scroll.addView(results, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        paintControls();
    }

    private TextView sourceChip(final String label, final String id) {
        TextView view = skin.chip(label, source.equals(id));
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (source.equals(id)) return;
                source = id;
                Logs.d("random", "source " + id);
                paintControls();
                ensurePool();
            }
        });
        return view;
    }

    private TextView stepButton(String label, View.OnClickListener listener) {
        TextView view = skin.pill(label, Skin.PANEL, Skin.PANEL, Skin.CREAM);
        view.setTextSize(13);
        view.setPadding(skin.dp(11), skin.dp(4), skin.dp(11), skin.dp(4));
        view.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 8, 2, Skin.PANEL_EDGE));
        view.setOnClickListener(listener);
        return view;
    }

    private TextView rangePill(String label, View.OnClickListener listener) {
        TextView view = skin.chip(label, true);
        view.setPadding(skin.dp(10), skin.dp(6), skin.dp(10), skin.dp(6));
        view.setOnClickListener(listener);
        return view;
    }

    private TextView rowLabel(String text) {
        TextView view = skin.text(text, 8, Skin.MUTED, true);
        view.setLetterSpacing(0.1f);
        return view;
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, skin.dp(dp), 0, 0);
        return params;
    }

    private LinearLayout.LayoutParams gap(int dp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(skin.dp(dp), 0, 0, 0);
        return params;
    }

    private void keepRangeSane() {
        int low = FLOORS[floor];
        int high = CEILINGS[ceiling];
        if (low > 0 && high > 0 && high < low) {
            // Snap the ceiling up to the first preset that can hold the floor.
            for (int i = 0; i < CEILINGS.length; i++) {
                if (CEILINGS[i] == 0 || CEILINGS[i] >= low) {
                    ceiling = i;
                    break;
                }
            }
        }
    }

    private void paintControls() {
        if (sourceAll == null) return;
        styleSource(sourceAll, ALL);
        styleSource(sourceGb, Mod.SOURCE_GAMEBANANA);
        styleSource(sourceGh, Mod.SOURCE_GITHUB);
        styleSource(sourceTs, Mod.SOURCE_THUNDERSTORE);
        countLabel.setText(String.valueOf(count));
        floorPill.setText("MIN " + FLOOR_NAMES[floor]);
        ceilingPill.setText("MAX " + CEILING_NAMES[ceiling]);
        paintChip(skipInstalledChip, "SKIP INSTALLED", skipInstalled);
        paintChip(skipFavesChip, "SKIP STARRED", skipFaves);
        if (!loading && drawn.isEmpty()) {
            status.setText(Features.on(host, Features.RANDOM)
                ? "Pick your limits, then DEAL. Popularity is views, stars or downloads depending on the source."
                : "The random draw is switched off in FEATURES.");
        }
    }

    private void styleSource(TextView view, String id) {
        boolean active = source.equals(id);
        view.setTextColor(active ? Skin.INK : Skin.MUTED);
        view.setBackground(active
            ? skin.box(Skin.GOLD, Skin.GOLD_DEEP, 7, 2, Skin.INK)
            : skin.box(Skin.PANEL, Skin.PANEL, 7, 2, Skin.PANEL_EDGE));
    }

    private void paintChip(TextView view, String label, boolean on) {
        view.setText(on ? "\u2713 " + label : label);
        view.setTextColor(on ? Skin.INK : Skin.MUTED);
        view.setBackground(on
            ? skin.box(Skin.GOLD, Skin.GOLD_DEEP, 7, 2, Skin.INK)
            : skin.box(Skin.PANEL, Skin.PANEL, 7, 2, Skin.PANEL_EDGE));
    }

    // ---------------------------------------------------------------- pool

    @Override
    void onShow() {
        Downloads.listen(this);
        if (!Features.on(host, Features.RANDOM)) {
            status.setText("The random draw is switched off in FEATURES.");
            results.removeAllViews();
            return;
        }
        paintControls();
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Downloads.forget(this);
    }

    private void ensurePool() {
        if (!Features.on(host, Features.RANDOM)) {
            host.toast("Turn RANDOM DRAW back on in FEATURES");
            return;
        }
        if (loading) return;
        if (source.equals(poolSource) && !pool.isEmpty()) {
            draw();
            return;
        }
        loading = true;
        status.setText("Loading " + sourceName(source) + "\u2026");
        Logs.d("random", "loading pool for " + source);
        Work.io(new Runnable() {
            @Override
            public void run() {
                final List<Mod> loaded = new ArrayList<Mod>();
                String failure = "";
                try {
                    if (ALL.equals(source) || Mod.SOURCE_GAMEBANANA.equals(source)) {
                        loaded.addAll(gameBananaAll());
                    }
                    if (ALL.equals(source) || Mod.SOURCE_THUNDERSTORE.equals(source)) {
                        try {
                            loaded.addAll(Sources.thunderstoreList());
                        } catch (Exception error) {
                            failure = "Thunderstore: " + message(error);
                            Logs.e("random", "thunderstore failed", error);
                        }
                    }
                    if (ALL.equals(source) || Mod.SOURCE_GITHUB.equals(source)) {
                        try {
                            loaded.addAll(Sources.githubSearch(""));
                        } catch (Exception error) {
                            failure = "GitHub: " + message(error);
                            Logs.e("random", "github failed", error);
                        }
                    }
                } catch (Exception error) {
                    failure = message(error);
                    Logs.e("random", "pool load failed", error);
                }
                final List<Mod> ready = loaded;
                final String broken = failure;
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        loading = false;
                        pool.clear();
                        pool.addAll(ready);
                        poolSource = source;
                        if (pool.isEmpty()) {
                            status.setText("Nothing loaded" + (broken.length() > 0 ? " — " + broken : "")
                                + ". Check the connection and tap DEAL again.");
                            Logs.d("random", "empty pool for " + source);
                            return;
                        }
                        Logs.d("random", "pool " + pool.size() + " mods for " + source);
                        draw();
                    }
                });
            }
        });
    }

    /** Every GameBanana page, the same catalogue the shop uses. */
    private List<Mod> gameBananaAll() throws Exception {
        List<Mod> all = new ArrayList<Mod>();
        int page = 1;
        boolean complete = false;
        while (!complete && page <= 10) {
            Sources.Page result = Sources.gameBananaPage(page);
            all.addAll(result.mods);
            complete = result.complete || result.mods.isEmpty();
            final int size = all.size();
            final int current = page;
            Work.ui(new Runnable() {
                @Override
                public void run() {
                    if (loading) status.setText("Loading GameBanana\u2026 " + size + " mods (page " + current + ")");
                }
            });
            page++;
        }
        return all;
    }

    private static String message(Exception error) {
        return error.getMessage() == null ? error.toString() : error.getMessage();
    }

    private static String sourceName(String id) {
        if (Mod.SOURCE_GAMEBANANA.equals(id)) return "GAMEBANANA";
        if (Mod.SOURCE_GITHUB.equals(id)) return "GITHUB";
        if (Mod.SOURCE_THUNDERSTORE.equals(id)) return "THUNDERSTORE";
        return "the catalogue";
    }

    // ---------------------------------------------------------------- draw

    private void draw() {
        installedNames.clear();
        for (String name : host.installed()) installedNames.add(name.toLowerCase(Locale.US));
        Set<String> faves = Faves.keys(host);
        Set<String> hidden = Hidden.keys(host);

        int low = FLOORS[floor];
        int high = CEILINGS[ceiling];
        List<Mod> candidates = new ArrayList<Mod>();
        for (Mod mod : pool) {
            if (hidden.contains(mod.key)) continue;
            if (skipInstalled && installed(mod)) continue;
            if (skipFaves && faves.contains(mod.key)) continue;
            int popularity = mod.popularity();
            if (low > 0 && popularity < low) continue;
            if (high > 0 && popularity > high) continue;
            candidates.add(mod);
        }
        if (candidates.isEmpty()) {
            drawn.clear();
            results.removeAllViews();
            status.setText("No mod matches those limits. Widen MIN/MAX or untick a filter.");
            Logs.d("random", "no candidates (pool " + pool.size() + ", min " + low + ", max " + high + ")");
            return;
        }

        Collections.shuffle(candidates, new Random());
        int wanted = Math.min(count, candidates.size());
        drawn.clear();
        drawn.addAll(candidates.subList(0, wanted));

        StringBuilder text = new StringBuilder();
        text.append(drawn.size()).append(drawn.size() == 1 ? " card" : " cards")
            .append(" from ").append(candidates.size()).append(" mods");
        if (low > 0 || high > 0) {
            text.append(" · popularity ").append(low > 0 ? FLOOR_NAMES[floor] : "any")
                .append(" to ").append(high > 0 ? CEILING_NAMES[ceiling].replace("\u2264", "") : "any");
        }
        status.setText(text.toString());
        Logs.d("random", "dealt " + drawn.size() + " of " + candidates.size() + " candidates");
        renderResults();
    }

    private boolean installed(Mod mod) {
        if (installedNames.contains(mod.name.toLowerCase(Locale.US))) return true;
        String folder = mod.repo != null && mod.repo.indexOf('/') >= 0
            ? mod.repo.substring(mod.repo.indexOf('/') + 1) : mod.name;
        return installedNames.contains(folder.toLowerCase(Locale.US));
    }

    // -------------------------------------------------------------- results

    private void renderResults() {
        results.removeAllViews();
        holders.clear();
        if (drawn.isEmpty()) return;

        TextView heading = skin.section("YOUR HAND");
        heading.setPadding(skin.dp(2), 0, 0, skin.dp(6));
        results.addView(heading);

        for (final Mod mod : drawn) {
            results.addView(card(mod));
        }

        TextView again = skin.pill("\u2684  DEAL AGAIN", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        again.setTextSize(9);
        again.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        again.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                draw();
            }
        });
        results.addView(again, top(4));
    }

    private View card(final Mod mod) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(10), skin.dp(9), skin.dp(10), skin.dp(10));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 3, Skin.INK));

        LinearLayout topRow = new LinearLayout(host);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        View stripe = new View(host);
        stripe.setLayoutParams(new LinearLayout.LayoutParams(skin.dp(5), skin.dp(52)));
        stripe.setBackground(skin.solid(skin.sourceTint(mod.source), 3, Skin.INK));

        ImageView thumb = new ImageView(host);
        LinearLayout.LayoutParams thumbParams = new LinearLayout.LayoutParams(skin.dp(48), skin.dp(48));
        thumbParams.setMargins(skin.dp(8), 0, 0, 0);
        thumb.setLayoutParams(thumbParams);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(skin.box(0xFF0E2A22, 0xFF08170F, 8, 2, Skin.INK));

        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(skin.dp(9), 0, skin.dp(4), 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = skin.text(mod.name.toUpperCase(Locale.US), 12, Skin.INK, true);
        name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        name.setMaxLines(2);

        TextView meta = skin.text(mod.metaLine(), 9.5f, Skin.META, false);
        meta.setMaxLines(1);

        StringBuilder stat = new StringBuilder();
        if (mod.stat != null && mod.stat.length() > 0) stat.append(mod.stat).append(" · ");
        stat.append(skin.sourceName(mod.source));
        TextView statView = skin.text(stat.toString(), 9, Skin.GOLD_DEEP, false);
        statView.setMaxLines(1);

        texts.addView(name);
        texts.addView(meta);
        texts.addView(statView);

        topRow.addView(stripe);
        topRow.addView(thumb);
        topRow.addView(texts);
        card.addView(topRow);

        LinearLayout actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, skin.dp(8), 0, 0);

        final Holder holder = new Holder();
        holder.mod = mod;
        holder.install = skin.pill(installed(mod) ? "REINSTALL" : "INSTALL", Skin.RED, Skin.RED_DEEP, Skin.CREAM);
        holder.install.setTextSize(8);
        holder.install.setPadding(skin.dp(9), skin.dp(7), skin.dp(9), skin.dp(7));
        holder.install.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                install(mod);
            }
        });
        actions.addView(holder.install);

        if (Features.on(host, Features.VERSIONS)) {
            actions.addView(pill("VERSIONS", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    VersionsDialog.show(host, mod, new VersionsDialog.Listener() {
                        @Override
                        public void install(Mod target, Versions.Release release) {
                            Downloads.enqueueMod(target, release);
                            host.toast("Installing " + target.name + " " + Versions.clean(release.label));
                        }
                    });
                }
            }), gap(6));
        }
        actions.addView(pill("INFO", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                info(mod);
            }
        }), gap(6));
        actions.addView(pill("\u21BB", Skin.PANEL, Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                draw();
            }
        }), gap(6));
        card.addView(actions);

        holders.add(holder);
        if (Features.on(host, Features.THUMBS)) {
            loadThumb(mod.thumbUrl, thumb);
        } else {
            thumb.setVisibility(View.GONE);
        }

        LinearLayout wrap = new LinearLayout(host);
        wrap.setPadding(0, 0, 0, skin.dp(9));
        wrap.addView(card, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private final class Holder {
        Mod mod;
        TextView install;
    }

    private void install(final Mod mod) {
        if (!host.ensureAccess()) return;
        Downloads.Task running = installs.get(mod.key);
        if (running != null && !running.finished()) {
            host.toast(mod.name + " is already installing");
            return;
        }
        installs.put(mod.key, Downloads.enqueueMod(mod));
        host.toast("Installing " + mod.name);
        Logs.d("random", "install " + mod.key + " · " + mod.name);
        paintInstalls();
    }

    private void info(final Mod mod) {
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

        AlertDialog.Builder builder = new AlertDialog.Builder(host)
            .setTitle(mod.name)
            .setMessage(body.toString())
            .setPositiveButton("Install", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    install(mod);
                }
            })
            .setNegativeButton("Close", null);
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

    private TextView pill(String label, int top, int bottom, int color, View.OnClickListener listener) {
        TextView view = skin.pill(label, top, bottom, color);
        view.setTextSize(8);
        view.setPadding(skin.dp(9), skin.dp(7), skin.dp(9), skin.dp(7));
        if (top == Skin.PANEL) view.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 8, 2, Skin.PANEL_EDGE));
        view.setOnClickListener(listener);
        return view;
    }

    // ------------------------------------------------------------ thumbnails

    private void loadThumb(final String url, final ImageView view) {
        if (url == null || url.length() == 0) {
            view.setVisibility(View.GONE);
            return;
        }
        view.setTag(url);
        Bitmap cached = thumbs.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        if (loadingThumbs.contains(url)) return;
        loadingThumbs.add(url);
        Work.io(new Runnable() {
            @Override
            public void run() {
                Bitmap bitmap = null;
                try {
                    byte[] data = Http.getBytes(url, "image/*");
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                    int longest = Math.max(bounds.outWidth, bounds.outHeight);
                    int sample = 1;
                    while (longest / (sample * 2) >= Math.max(48, skin.dp(56))) sample *= 2;
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = sample;
                    bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
                } catch (Exception error) {
                    Logs.d("random", "thumb failed " + url + " · " + error);
                }
                final Bitmap ready = bitmap;
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        loadingThumbs.remove(url);
                        if (ready == null) return;
                        if (thumbs.size() > 80) thumbs.clear();
                        thumbs.put(url, ready);
                        if (url.equals(view.getTag())) view.setImageBitmap(ready);
                    }
                });
            }
        });
    }

    // --------------------------------------------------------------- queue

    @Override
    public void downloadsChanged() {
        if (isShown()) paintInstalls();
    }

    private void paintInstalls() {
        for (Holder holder : holders) {
            if (holder.mod == null || holder.install == null) continue;
            Downloads.Task task = installs.get(holder.mod.key);
            if (task == null) {
                holder.install.setText(installed(holder.mod) ? "REINSTALL" : "INSTALL");
                continue;
            }
            switch (task.state) {
                case Downloads.QUEUED:
                    holder.install.setText("QUEUED");
                    break;
                case Downloads.RESOLVING:
                    holder.install.setText("LOOK UP");
                    break;
                case Downloads.DOWNLOADING:
                    holder.install.setText(task.percent > 0 ? task.percent + "%" : "GETTING");
                    break;
                case Downloads.INSTALLING:
                    holder.install.setText(task.percent > 0 ? "UNZIP " + task.percent + "%" : "UNZIP");
                    break;
                case Downloads.DONE:
                    installs.remove(holder.mod.key);
                    holder.install.setText("INSTALLED");
                    break;
                case Downloads.FAILED:
                case Downloads.CANCELLED:
                    installs.remove(holder.mod.key);
                    holder.install.setText("RETRY");
                    break;
                default:
                    holder.install.setText("INSTALL");
                    break;
            }
        }
    }
}
