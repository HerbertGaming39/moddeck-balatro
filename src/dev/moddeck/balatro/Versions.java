package dev.moddeck.balatro;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Every version a mod has published, so a mod can be pinned to an older build instead of
 * always taking the newest file.
 *
 * GameBanana lists its files on the submission, GitHub keeps releases, Thunderstore keeps
 * every uploaded version. Blocking: call from a worker thread.
 */
final class Versions {

    /** One downloadable version of one mod. */
    static final class Release {
        final String label;
        final String url;
        final String filename;
        final String note;
        final long size;
        final long time;

        Release(String label, String url, String filename, String note, long size, long time) {
            this.label = label == null || label.trim().length() == 0 ? "version" : label.trim();
            this.url = url;
            this.filename = filename == null || filename.length() == 0 ? "mod.zip" : filename;
            this.note = note == null ? "" : note;
            this.size = size;
            this.time = time;
        }

        /** "14 May 2025 · 2.1 MB · pre-release" for the chooser. */
        String meta() {
            StringBuilder text = new StringBuilder();
            if (time > 0) text.append(day(time));
            if (size > 0) {
                if (text.length() > 0) text.append(" · ");
                text.append(Downloads.size(size));
            }
            if (note.length() > 0) {
                if (text.length() > 0) text.append(" · ");
                text.append(note);
            }
            return text.length() == 0 ? filename : text.toString();
        }
    }

    private Versions() {
    }

    /** Blocking: all published versions of this mod, newest first. */
    static List<Release> fetch(Mod mod) throws Exception {
        if (mod == null) throw new IOException("No mod to look up");
        if (Mod.SOURCE_GITHUB.equals(mod.source)) return github(mod.repo);
        if (Mod.SOURCE_THUNDERSTORE.equals(mod.source)) return thunderstore(mod.repo);
        if (mod.gbId > 0) return gameBanana(mod.gbId);
        throw new IOException("This mod has no page to read versions from");
    }

    // --------------------------------------------------------------- GitHub

    static List<Release> github(String repo) throws Exception {
        if (repo == null || repo.indexOf('/') <= 0) {
            throw new IOException("That mod has no GitHub repository to ask");
        }
        List<Release> found = new ArrayList<Release>();
        try {
            JSONArray releases = new JSONArray(
                Http.getText("https://api.github.com/repos/" + repo + "/releases?per_page=40"));
            for (int i = 0; i < releases.length(); i++) {
                JSONObject release = releases.optJSONObject(i);
                if (release == null || release.optBoolean("draft")) continue;
                String tag = release.optString("tag_name", release.optString("name", "release"));
                String url = null;
                String file = null;
                long size = 0;
                JSONArray assets = release.optJSONArray("assets");
                for (int a = 0; assets != null && a < assets.length(); a++) {
                    JSONObject asset = assets.optJSONObject(a);
                    if (asset == null) continue;
                    String name = asset.optString("name", "");
                    if (!name.toLowerCase(Locale.US).endsWith(".zip")) continue;
                    url = asset.optString("browser_download_url", null);
                    file = name;
                    size = asset.optLong("size", 0);
                    break;
                }
                if (url == null || url.length() == 0) {
                    url = release.optString("zipball_url", "");
                    int slash = repo.indexOf('/');
                    file = repo.substring(slash + 1) + "-" + tag + ".zip";
                }
                if (url == null || url.length() == 0) continue;
                found.add(new Release(tag, url, file,
                    release.optBoolean("prerelease") ? "pre-release" : "",
                    size, date(release.optString("published_at", release.optString("created_at", "")))));
            }
        } catch (Exception error) {
            Logs.d("versions", "no GitHub releases for " + repo + " · " + error.getMessage());
        }
        if (found.isEmpty()) {
            // No releases at all: the repository's source archive is the only version there is.
            Sources.Download latest = Sources.githubDownload(repo);
            found.add(new Release("source archive", latest.url, latest.filename, "default branch", 0, 0));
        }
        return newestFirst(found);
    }

    // ---------------------------------------------------------- Thunderstore

    static List<Release> thunderstore(String ref) throws Exception {
        int slash = ref == null ? -1 : ref.indexOf('/');
        if (slash <= 0 || slash >= ref.length() - 1) {
            throw new IOException("Unknown Thunderstore package");
        }
        String owner = ref.substring(0, slash);
        String name = ref.substring(slash + 1);
        JSONObject pkg = new JSONObject(Http.getText(
            "https://thunderstore.io/c/balatro/api/v1/package/" + owner + "/" + name + "/"));
        JSONArray versions = pkg.optJSONArray("versions");
        List<Release> found = new ArrayList<Release>();
        for (int i = 0; versions != null && i < versions.length(); i++) {
            JSONObject version = versions.optJSONObject(i);
            if (version == null) continue;
            String number = version.optString("version_number", "");
            String url = version.optString("download_url", "");
            if (url.length() == 0) continue;
            found.add(new Release(number, url,
                owner + "-" + name + "-" + number + ".zip",
                version.optBoolean("is_active", true) ? "" : "deprecated",
                version.optLong("file_size", 0),
                date(version.optString("date_created", ""))));
        }
        if (found.isEmpty()) throw new IOException("Thunderstore lists no downloadable versions");
        return newestFirst(found);
    }

    // ------------------------------------------------------------- GameBanana

    static List<Release> gameBanana(int id) throws Exception {
        JSONObject root = new JSONObject(Http.getText(
            "https://gamebanana.com/apiv11/Mod/" + id + "?_csvProperties=_aFiles,_sName"));
        JSONArray files = root.optJSONArray("_aFiles");
        List<Release> found = new ArrayList<Release>();
        for (int i = 0; files != null && i < files.length(); i++) {
            JSONObject file = files.optJSONObject(i);
            if (file == null) continue;
            String name = file.optString("_sFile", "");
            String url = file.optString("_sDownloadUrl", "");
            if (url.length() == 0) {
                int row = file.optInt("_idRow", 0);
                if (row > 0) url = "https://gamebanana.com/dl/" + row;
            }
            if (url.length() == 0) continue;
            String label = file.optString("_sVersion", "");
            if (label.trim().length() == 0) {
                label = name.replaceAll("(?i)\\.zip$", "");
            }
            String note = file.optString("_sDescription", "");
            if (note.length() > 60) note = note.substring(0, 60).trim() + "…";
            found.add(new Release(label, url, name, note,
                (long) file.optDouble("_nFilesize", 0), file.optLong("_tsDateAdded", 0) * 1000L));
        }
        if (found.isEmpty()) {
            // The page carries no file list: fall back to its single newest download.
            Sources.Download download = Sources.gameBananaDownload(id);
            found.add(new Release("newest file", download.url, download.filename, "", 0, 0));
        }
        return newestFirst(found);
    }

    // ----------------------------------------------------------------- dates

    private static List<Release> newestFirst(List<Release> found) {
        Collections.sort(found, new Comparator<Release>() {
            @Override
            public int compare(Release left, Release right) {
                if (left.time == right.time) return 0;
                return left.time > right.time ? -1 : 1;
            }
        });
        return found;
    }

    private static final String[] DATE_PATTERNS = {
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd HH:mm:ss",
    };

    static long date(String value) {
        if (value == null || value.length() < 10) return 0;
        for (String pattern : DATE_PATTERNS) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
                format.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date parsed = format.parse(value);
                if (parsed != null) return parsed.getTime();
            } catch (Exception ignored) {
                // try the next shape
            }
        }
        return 0;
    }

    static String day(long millis) {
        try {
            return new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date(millis));
        } catch (Exception error) {
            return "";
        }
    }

    /** Strips a leading v so "v1.2.3" and "1.2.3" can be compared or shown alike. */
    static String clean(String label) {
        String value = label == null ? "" : label.trim();
        while (value.length() > 1 && (value.charAt(0) == 'v' || value.charAt(0) == 'V')
            && Character.isDigit(value.charAt(1))) {
            value = value.substring(1);
        }
        return value;
    }
}
