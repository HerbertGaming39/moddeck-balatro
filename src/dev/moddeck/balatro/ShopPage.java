package dev.moddeck.balatro;

import android.app.AlertDialog;
import android.app.ProgressDialog;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The shop: browse GameBanana, GitHub and Thunderstore, filter by category, install. */
final class ShopPage extends Page {

    private static final String ALL = "ALL";

    private final List<Mod> gbMods = new ArrayList<Mod>();
    private final List<Mod> ghMods = new ArrayList<Mod>();
    private final List<Mod> tsMods = new ArrayList<Mod>();
    private final List<Mod> shown = new ArrayList<Mod>();
    private final Map<String, Bitmap> thumbs = new LinkedHashMap<String, Bitmap>();
    private final Set<String> installedNames = new HashSet<String>();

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

    private final Runnable githubDebounce = new Runnable() {
        @Override
        public void run() {
            loadGithub(query);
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
                if (Mod.SOURCE_GITHUB.equals(source)) {
                    Work.cancel(githubDebounce);
                    Work.ui(githubDebounce, 600);
                } else {
                    refresh();
                }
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
        refreshTabs();
        if (gbMods.isEmpty() && !loading) {
            loadGameBanana(1);
        } else {
            refresh();
        }
    }

    @Override
    void refresh() {
        ModsTarget target = host.target();
        installedNames.clear();
        for (String name : target.mods()) {
            installedNames.add(name.toLowerCase(Locale.US));
        }

        shown.clear();
        List<Mod> pool = pool();
        String needle = query.toLowerCase(Locale.US);
        for (Mod mod : pool) {
            if (!ALL.equals(category) && !category.equalsIgnoreCase(mod.category)) continue;
            if (needle.length() > 0
                && !mod.name.toLowerCase(Locale.US).contains(needle)
                && !mod.author.toLowerCase(Locale.US).contains(needle)
                && !mod.category.toLowerCase(Locale.US).contains(needle)) continue;
            shown.add(mod);
        }
        adapter.notifyDataSetChanged();
        countLabel.setText(shown.size() + (shown.size() == 1 ? " MOD" : " MODS"));
        if (shown.isEmpty()) {
            if (Mod.SOURCE_GITHUB.equals(source)) {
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
        if (counts.size() < 2) {
            chipScroll.setVisibility(View.GONE);
            category = ALL;
            return;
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

        chipRow.removeAllViews();
        chipRow.addView(chip("ALL", ALL.equals(category)), chipParams(0));
        for (String name : names) {
            chipRow.addView(chip(name.toUpperCase(Locale.US), name.equalsIgnoreCase(category)),
                chipParams(6));
        }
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

    private void install(final Mod mod) {
        if (!host.ensureAccess()) return;

        final ProgressDialog progress = new ProgressDialog(host);
        progress.setMessage("Downloading " + mod.name + "\u2026");
        progress.setCancelable(false);
        progress.show();
        Logs.d("install", "begin " + mod.source + " " + mod.key);

        Work.io(new Runnable() {
            @Override
            public void run() {
                String success = null;
                String failure = null;
                Sources.Download target = null;
                long started = System.currentTimeMillis();
                try {
                    if (Mod.SOURCE_GAMEBANANA.equals(mod.source)) {
                        target = Sources.gameBananaDownload(mod.gbId);
                    } else if (Mod.SOURCE_THUNDERSTORE.equals(mod.source)) {
                        target = Sources.thunderstoreDownload(mod.repo, mod.version);
                    } else {
                        target = Sources.githubDownload(mod.repo);
                    }
                    Logs.d("install", "download " + target.url);
                    byte[] archive = Http.getBytes(target.url,
                        "application/zip, application/octet-stream, */*");
                    Logs.d("install", "got " + archive.length + " bytes in "
                        + (System.currentTimeMillis() - started) + "ms");
                    if (archive.length < 64) throw new Exception("The download was empty");
                    ModsTarget folder = host.target();
                    Installer.Result result = Installer.install(folder, archive, target.folderHint);
                    success = mod.name + " \u2192 Mods/" + result.folder;
                    Logs.d("install", "wrote " + result.files + " files into " + result.folder
                        + " (" + (System.currentTimeMillis() - started) + "ms)");
                } catch (Exception error) {
                    failure = error.getMessage() == null ? error.toString() : error.getMessage();
                    Logs.e("install", "failed " + mod.name, error);
                }

                final String ok = success;
                final String bad = failure;
                final Sources.Download used = target;
                Work.ui(new Runnable() {
                    @Override
                    public void run() {
                        progress.dismiss();
                        if (bad == null) {
                            host.toast(ok + "\nRestart Balatro to load it.");
                            host.modsChanged();
                            refresh();
                        } else {
                            failureDialog(mod, bad, used);
                        }
                    }
                });
            }
        });
    }

    private void failureDialog(final Mod mod, String reason, final Sources.Download target) {
        AlertDialog.Builder builder = new AlertDialog.Builder(host);
        builder.setTitle("Install failed");
        final boolean storage = looksLikeStorageProblem(reason);
        builder.setMessage(mod.name + "\n\n" + reason + (storage ? "\n\n" + ModsTarget.guidance() : ""));
        if (storage) {
            builder.setPositiveButton("Folder setup", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    host.show("setup");
                }
            });
        } else {
            builder.setPositiveButton("Close", null);
        }
        builder.setNegativeButton("Report", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                Report.send(host, "install", "Installing " + mod.name + " (" + mod.source + ") failed.\n"
                    + "Page: " + mod.pageUrl, new Report.Listener() {
                    @Override
                    public void done(boolean posted, String message) {
                        host.toast(message);
                    }
                });
            }
        });
        if (mod.pageUrl != null && mod.pageUrl.startsWith("http")) {
            builder.setNeutralButton("Open page", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    host.openUrl(target != null && target.pageUrl != null ? target.pageUrl : mod.pageUrl);
                }
            });
        }
        builder.show();
    }

    private static boolean looksLikeStorageProblem(String reason) {
        if (reason == null) return false;
        String lower = reason.toLowerCase(Locale.US);
        return lower.contains("could not create")
            || lower.contains("nothing could be written")
            || lower.contains("read-only")
            || lower.contains("permission denied")
            || lower.contains("access denied")
            || lower.contains("eacces")
            || lower.contains("android/data");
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
        ImageView thumb;
        TextView name;
        TextView meta;
        TextView stat;
        TextView install;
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

        TextView install = skin.pill("INSTALL", Skin.RED, Skin.RED_DEEP, Skin.CREAM);
        install.setTextSize(8.5f);
        install.setPadding(skin.dp(9), skin.dp(8), skin.dp(9), skin.dp(8));

        card.addView(stripe);
        card.addView(thumb);
        card.addView(texts);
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

            holder.name.setText(mod.name.toUpperCase(Locale.US));
            holder.meta.setText(mod.metaLine());
            int tint = skin.sourceTint(mod.source);
            holder.stripe.setBackground(skin.solid(tint, 3, Skin.INK));

            boolean installed = installedNames.contains(mod.name.toLowerCase(Locale.US))
                || installedNames.contains(folderHint(mod).toLowerCase(Locale.US));
            StringBuilder stat = new StringBuilder();
            if (mod.stat != null && mod.stat.length() > 0) stat.append(mod.stat).append(" · ");
            stat.append(skin.sourceName(mod.source));
            if (installed) stat.append(" · \u2713 INSTALLED");
            holder.stat.setText(stat.toString());
            holder.install.setText(installed ? "REINSTALL" : "INSTALL");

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

    private void loadThumb(final String url, final ImageView view) {
        Bitmap cached = thumbs.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageBitmap(null);
        Work.io(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] data = Http.getBytes(url, "image/*");
                    final Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (bitmap == null) return;
                    Work.ui(new Runnable() {
                        @Override
                        public void run() {
                            if (thumbs.size() > 160) thumbs.clear();
                            thumbs.put(url, bitmap);
                            adapter.notifyDataSetChanged();
                        }
                    });
                } catch (Exception error) {
                    Logs.d("thumb", "failed " + url + " · " + error);
                }
            }
        });
    }
}
