package dev.moddeck.balatro;

import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The queue: every download and install, with live progress and per-task controls. */
final class DownloadsPage extends Page implements Downloads.Listener {

    private LinearLayout list;
    private TextView summary;
    private TextView empty;
    private final Map<Integer, Row> rows = new LinkedHashMap<Integer, Row>();
    private String signature = "";

    private final class Row {
        LinearLayout root;
        LinearLayout actions;
        TextView title;
        TextView state;
        TextView detail;
        ProgressBar bar;
        int lastState = -1;
    }

    DownloadsPage(MainActivity host) {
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
        titles.addView(skin.title("DOWNLOADS"));
        titles.addView(skin.section("\u2665 QUEUE"));
        header.addView(titles);

        TextView fromFile = skin.pill("FROM FILE", Skin.GOLD, Skin.GOLD_DEEP, Skin.INK);
        fromFile.setTextSize(8.5f);
        fromFile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.pickArchive();
            }
        });
        LinearLayout.LayoutParams fromParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fromParams.setMargins(0, 0, skin.dp(6), 0);
        header.addView(fromFile, fromParams);

        TextView clear = skin.pill("CLEAR DONE", Skin.PANEL, Skin.PANEL, Skin.CREAM);
        clear.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        clear.setTextSize(8.5f);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Downloads.clearFinished();
            }
        });
        header.addView(clear);
        root.addView(header);

        summary = skin.text("", 9.5f, Skin.MUTED, false);
        summary.setPadding(0, skin.dp(8), 0, skin.dp(6));
        root.addView(summary);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, skin.dp(18));
        scroll.addView(list, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        empty = skin.body("Nothing in the queue.\n\nTap INSTALL on any mod in SHOP — several at once "
            + "is fine, they line up here — or tap FROM FILE to install a zip already on your phone.");
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(skin.dp(20), skin.dp(30), skin.dp(20), skin.dp(30));
        root.addView(empty);

        addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    void onShow() {
        Downloads.listen(this);
        rows.clear();
        signature = "";
        list.removeAllViews();
        render();
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Downloads.forget(this);
    }

    @Override
    public void downloadsChanged() {
        if (isShown()) render();
    }

    private void render() {
        List<Downloads.Task> tasks = Downloads.tasks();
        StringBuilder now = new StringBuilder();
        for (Downloads.Task task : tasks) now.append(task.id).append(',');
        String current = now.toString();
        if (!current.equals(signature)) {
            signature = current;
            rebuild(tasks);
        }
        update(tasks);

        int busy = 0;
        for (Downloads.Task task : tasks) {
            if (!task.finished()) busy++;
        }
        summary.setText(tasks.isEmpty()
            ? "queue empty"
            : busy + " active · " + tasks.size() + " in the list");
        empty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
        list.setVisibility(tasks.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void rebuild(List<Downloads.Task> tasks) {
        rows.clear();
        list.removeAllViews();
        for (Downloads.Task task : tasks) {
            Row row = row(task);
            rows.put(task.id, row);
            list.addView(row.root, block());
        }
    }

    private void update(List<Downloads.Task> tasks) {
        for (Downloads.Task task : tasks) {
            Row row = rows.get(task.id);
            if (row == null) continue;
            row.title.setText(task.title.toUpperCase());
            row.state.setText(task.stateLabel());
            row.state.setTextColor(stateColor(task.state));
            String detail = task.detail == null ? "" : task.detail;
            if (task.total > 0 && (task.state == Downloads.DOWNLOADING)) {
                detail = detail + "\n" + Downloads.size(task.bytes) + " / " + Downloads.size(task.total);
                if (Features.on(host, Features.ETA)) {
                    if (task.speed > 0) detail += " · " + Downloads.size(task.speed) + "/s";
                    long eta = task.etaSeconds();
                    if (eta >= 0) detail += " · " + Downloads.time(eta) + " left";
                }
            }
            row.detail.setText(detail);
            row.bar.setProgress(task.state == Downloads.DONE ? 100 : Math.max(0, task.percent));
            row.bar.setVisibility(task.state == Downloads.QUEUED ? View.INVISIBLE : View.VISIBLE);
            if (row.lastState != task.state) {
                row.lastState = task.state;
                actions(row.actions, task);
            }
        }
    }

    private int stateColor(int state) {
        if (state == Downloads.DONE) return Skin.GOOD;
        if (state == Downloads.FAILED) return Skin.RED;
        if (state == Downloads.CANCELLED) return Skin.MUTED;
        if (state == Downloads.QUEUED) return Skin.GOLD_DEEP;
        return Skin.CREAM;
    }

    private void actions(LinearLayout actions, final Downloads.Task task) {
        actions.removeAllViews();
        if (!task.finished()) {
            actions.addView(button("CANCEL", Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Downloads.cancel(task);
                }
            }));
            return;
        }
        if (task.state == Downloads.DONE && task.apkFile != null) {
            actions.addView(button("INSTALL", Skin.GOLD, Skin.INK, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Update.install(host, task.apkFile);
                }
            }));
            return;
        }
        if (task.state == Downloads.FAILED) {
            actions.addView(button("RETRY", Skin.RED, Skin.CREAM, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (task.update != null) Downloads.enqueueUpdate(task.update);
                    else if (task.mod != null) Downloads.enqueueMod(task.mod, task.release);
                    else if (task.archive != null) Downloads.enqueueArchive(task.archive, task.title);
                }
            }));
            if (task.message != null && task.message.length() > 0) {
                actions.addView(button("REPORT", Skin.PANEL, Skin.CREAM, new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        Report.send(host, "install", "Installing " + task.title + " failed.\n"
                            + task.detail, new Report.Listener() {
                            @Override
                            public void done(boolean posted, String message) {
                                host.toast(message);
                            }
                        });
                    }
                }), spaced());
            }
        }
    }

    private Row row(final Downloads.Task task) {
        Row row = new Row();
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(skin.dp(12), skin.dp(10), skin.dp(12), skin.dp(11));
        card.setBackground(skin.box(Skin.CARD_TOP, Skin.CREAM, 12, 3, Skin.INK));

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        row.title = skin.text("", 11.5f, Skin.INK, true);
        row.title.setTypeface(Skin.CONDENSED);
        row.title.setMaxLines(1);
        row.title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.state = skin.text("", 8.5f, Skin.META, true);
        row.state.setLetterSpacing(0.06f);
        top.addView(row.title);
        top.addView(row.state);
        card.addView(top);

        row.detail = skin.text("", 9, Skin.META, false);
        row.detail.setPadding(0, skin.dp(3), 0, skin.dp(6));
        card.addView(row.detail);

        row.bar = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        row.bar.setMax(100);
        row.bar.setProgress(0);
        try {
            row.bar.getProgressDrawable().setColorFilter(Skin.RED, PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) {
            // older drawables ignore the filter
        }
        card.addView(row.bar, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, skin.dp(9)));

        row.actions = new LinearLayout(host);
        row.actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.setMargins(0, skin.dp(8), 0, 0);
        card.addView(row.actions, actionParams);

        row.root = card;
        return row;
    }

    private TextView button(String label, int fill, int color, View.OnClickListener listener) {
        TextView view = skin.pill(label, fill, fill, color);
        view.setTextSize(8.5f);
        if (fill == Skin.PANEL) view.setBackground(skin.box(Skin.PANEL, Skin.PANEL, 9, 2, Skin.PANEL_EDGE));
        view.setOnClickListener(listener);
        return view;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(skin.dp(7), 0, 0, 0);
        return params;
    }

    private LinearLayout.LayoutParams block() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, skin.dp(9));
        return params;
    }

    @Override
    void refresh() {
        if (isShown()) render();
    }

    /** Used by MainActivity to describe the queue in one line. */
    static String shortSummary(List<Downloads.Task> tasks) {
        List<Downloads.Task> open = new ArrayList<Downloads.Task>();
        for (Downloads.Task task : tasks) {
            if (!task.finished()) open.add(task);
        }
        if (open.isEmpty()) return "";
        Downloads.Task first = open.get(0);
        return first.title + " · " + first.stateLabel();
    }
}
