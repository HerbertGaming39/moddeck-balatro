package dev.moddeck.balatro;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** GameBanana, GitHub and Thunderstore catalogue access. Blocking: call from a worker thread. */
final class Sources {

    static final int GAME_ID = 21356;
    private static final int PER_PAGE = 50;
    private static final String THUNDERSTORE = "https://thunderstore.io/c/balatro";

    private Sources() {
    }

    static final class Page {
        final List<Mod> mods;
        final boolean complete;

        Page(List<Mod> mods, boolean complete) {
            this.mods = mods;
            this.complete = complete;
        }
    }

    static final class Download {
        final String url;
        final String filename;
        final String folderHint;
        final String pageUrl;

        Download(String url, String filename, String folderHint, String pageUrl) {
            this.url = url;
            this.filename = filename;
            this.folderHint = folderHint;
            this.pageUrl = pageUrl;
        }
    }

    // ---------------- GameBanana ----------------

    static Page gameBananaPage(int page) throws Exception {
        String url = "https://gamebanana.com/apiv11/Mod/Index?_nPage=" + page + "&_nPerpage=" + PER_PAGE
            + "&_aFilters%5BGeneric_Game%5D=" + GAME_ID;
        JSONObject root = new JSONObject(Http.getText(url));
        JSONArray records = root.optJSONArray("_aRecords");
        JSONObject metadata = root.optJSONObject("_aMetadata");
        int total = metadata == null ? 0 : metadata.optInt("_nRecordCount", 0);

        List<Mod> mods = new ArrayList<Mod>();
        if (records != null) {
            for (int i = 0; i < records.length(); i++) {
                JSONObject record = records.optJSONObject(i);
                if (record == null) continue;
                int id = record.optInt("_idRow", 0);

                String thumb = null;
                JSONObject media = record.optJSONObject("_aPreviewMedia");
                if (media != null) {
                    JSONArray images = media.optJSONArray("_aImages");
                    if (images != null && images.length() > 0) {
                        JSONObject image = images.optJSONObject(0);
                        if (image != null) {
                            String base = image.optString("_sBaseUrl", "");
                            String file = image.optString("_sFile220", image.optString("_sFile", ""));
                            if (base.length() > 0 && file.length() > 0) thumb = base + "/" + file;
                        }
                    }
                }

                JSONObject submitter = record.optJSONObject("_aSubmitter");
                JSONObject category = record.optJSONObject("_aRootCategory");
                int views = record.optInt("_nViewCount", 0);

                mods.add(new Mod(
                    Mod.SOURCE_GAMEBANANA,
                    "gb:" + id,
                    record.optString("_sName", "Unnamed mod"),
                    submitter == null ? "" : submitter.optString("_sName", ""),
                    category == null ? "" : category.optString("_sName", ""),
                    record.optString("_sVersion", ""),
                    views > 0 ? views + " views" : "",
                    "",
                    record.optString("_sProfileUrl", "https://gamebanana.com/mods/" + id),
                    thumb,
                    id,
                    null
                ));
            }
        }

        boolean complete = mods.size() < PER_PAGE || page * PER_PAGE >= total;
        return new Page(mods, complete);
    }

    static Download gameBananaDownload(int id) throws Exception {
        String url = "https://gamebanana.com/apiv11/Mod/" + id + "?_csvProperties=_aFiles,_sName,_sProfileUrl";
        JSONObject root = new JSONObject(Http.getText(url));
        JSONArray files = root.optJSONArray("_aFiles");
        JSONObject newest = null;
        long newestTime = -1;
        if (files != null) {
            for (int i = 0; i < files.length(); i++) {
                JSONObject file = files.optJSONObject(i);
                if (file == null) continue;
                long added = file.optLong("_tsDateAdded", 0);
                if (added > newestTime) {
                    newestTime = added;
                    newest = file;
                }
            }
        }
        if (newest == null) throw new IOException("This page has no downloadable file");
        String direct = newest.optString("_sDownloadUrl", "");
        if (direct.length() == 0) direct = "https://gamebanana.com/dl/" + newest.optInt("_idRow", 0);
        String name = root.optString("_sName", "mod-" + id);
        return new Download(direct, newest.optString("_sFile", name + ".zip"), name,
            root.optString("_sProfileUrl", "https://gamebanana.com/mods/" + id));
    }

    // ---------------- GitHub ----------------

    static List<Mod> githubSearch(String query) throws Exception {
        String term = query == null ? "" : query.trim();
        boolean specific = term.length() > 0;
        String search;
        if (!specific) {
            search = "balatro mod";
        } else if (term.toLowerCase().indexOf("balatro") >= 0) {
            search = term;
        } else {
            search = term + " balatro";
        }
        String url = "https://api.github.com/search/repositories?q=" + encode(search)
            + "&sort=stars&order=desc&per_page=40";
        JSONObject root = new JSONObject(Http.getText(url));
        JSONArray items = root.optJSONArray("items");

        List<Mod> mods = new ArrayList<Mod>();
        List<Mod> loose = new ArrayList<Mod>();
        if (items == null) return mods;
        for (int i = 0; i < items.length(); i++) {
            JSONObject repo = items.optJSONObject(i);
            if (repo == null) continue;
            String full = repo.optString("full_name", "");
            String description = repo.optString("description", "");
            String topics = join(repo.optJSONArray("topics"));
            String haystack = (full + " " + description + " " + topics).toLowerCase();
            String lower = description.toLowerCase();
            if (lower.indexOf("mod manager") >= 0 || lower.indexOf("mod index") >= 0) continue;
            // Browsing needs Balatro somewhere; a typed search keeps near misses, ranked last,
            // because plenty of mods only mention the game in their README or topics.
            boolean balatro = haystack.indexOf("balatro") >= 0;
            if (!balatro && !specific) continue;

            JSONObject owner = repo.optJSONObject("owner");
            String name = repo.optString("name", full).replace('-', ' ').replace('_', ' ');
            int stars = repo.optInt("stargazers_count", 0);
            Mod mod = new Mod(
                Mod.SOURCE_GITHUB,
                "gh:" + full,
                name,
                owner == null ? "" : owner.optString("login", ""),
                balatro ? "GitHub" : "GitHub · unconfirmed",
                "",
                "\u2605 " + stars,
                description,
                repo.optString("html_url", "https://github.com/" + full),
                null,
                0,
                full
            );
            if (balatro) mods.add(mod);
            else loose.add(mod);
        }
        mods.addAll(loose);
        return mods;
    }

    private static String join(JSONArray values) {
        if (values == null) return "";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < values.length(); i++) {
            if (text.length() > 0) text.append(' ');
            text.append(values.optString(i, ""));
        }
        return text.toString();
    }

    static Download githubDownload(String repo) throws Exception {
        String folder = repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo;
        try {
            JSONObject release = new JSONObject(Http.getText("https://api.github.com/repos/" + repo + "/releases/latest"));
            JSONArray assets = release.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.optJSONObject(i);
                    if (asset == null) continue;
                    String assetName = asset.optString("name", "");
                    if (assetName.toLowerCase().endsWith(".zip")) {
                        return new Download(asset.optString("browser_download_url", ""), assetName, folder,
                            release.optString("html_url", "https://github.com/" + repo + "/releases"));
                    }
                }
            }
            String zipball = release.optString("zipball_url", "");
            if (zipball.length() > 0) {
                return new Download(zipball, folder + "-" + release.optString("tag_name", "latest") + ".zip", folder,
                    release.optString("html_url", "https://github.com/" + repo + "/releases"));
            }
        } catch (Exception ignored) {
            // no releases: fall back to the source archive below
        }

        String branch = "main";
        try {
            JSONObject info = new JSONObject(Http.getText("https://api.github.com/repos/" + repo));
            branch = info.optString("default_branch", "main");
        } catch (Exception ignored) {
            // keep the default branch guess
        }
        return new Download("https://github.com/" + repo + "/archive/refs/heads/" + branch + ".zip",
            folder + ".zip", folder, "https://github.com/" + repo);
    }

    // ---------------- Thunderstore ----------------

    /** Whole Balatro package list in one call; the caller filters and caches it. */
    static List<Mod> thunderstoreList() throws Exception {
        JSONArray root = new JSONArray(Http.getText(THUNDERSTORE + "/api/v1/package/"));
        List<Mod> mods = new ArrayList<Mod>();
        for (int i = 0; i < root.length(); i++) {
            JSONObject pkg = root.optJSONObject(i);
            if (pkg == null || pkg.optBoolean("is_deprecated")) continue;
            JSONArray versions = pkg.optJSONArray("versions");
            if (versions == null || versions.length() == 0) continue;
            JSONObject newest = versions.optJSONObject(0);
            if (newest == null || !newest.optBoolean("is_active", true)) continue;

            String owner = pkg.optString("owner", "");
            String rawName = pkg.optString("name", "mod");
            String category = "";
            JSONArray categories = pkg.optJSONArray("categories");
            if (categories != null && categories.length() > 0) category = categories.optString(0, "");

            String stat = compactCount(newest.optInt("downloads", 0)) + " downloads";
            if (pkg.optBoolean("is_pinned")) stat = "PINNED · " + stat;

            mods.add(new Mod(
                Mod.SOURCE_THUNDERSTORE,
                "ts:" + owner + "/" + rawName,
                rawName.replace('_', ' '),
                owner,
                category,
                newest.optString("version_number", ""),
                stat,
                newest.optString("description", ""),
                pkg.optString("package_url", THUNDERSTORE + "/p/" + owner + "/" + rawName + "/"),
                newest.optString("icon", ""),
                0,
                owner + "/" + rawName
            ));
        }
        return mods;
    }

    static Download thunderstoreDownload(String ref, String version) throws Exception {
        int slash = ref == null ? -1 : ref.indexOf('/');
        if (slash <= 0 || slash >= ref.length() - 1) throw new IOException("Unknown Thunderstore package");
        String owner = ref.substring(0, slash);
        String name = ref.substring(slash + 1);
        if (version == null || version.length() == 0) throw new IOException("No version to download");
        String url = "https://thunderstore.io/package/download/" + owner + "/" + name + "/" + version + "/";
        return new Download(url, owner + "-" + name + "-" + version + ".zip", name,
            THUNDERSTORE + "/p/" + owner + "/" + name + "/");
    }

    private static String compactCount(int value) {
        if (value >= 1000000) return trimZero(value / 1000000.0) + "M";
        if (value >= 1000) return trimZero(value / 1000.0) + "k";
        return String.valueOf(value);
    }

    private static String trimZero(double value) {
        long rounded = Math.round(value * 10);
        return rounded % 10 == 0 ? String.valueOf(rounded / 10) : (rounded / 10) + "." + Math.abs(rounded % 10);
    }

    private static String encode(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_') {
                out.append(c);
            } else if (c == ' ') {
                out.append('+');
            } else {
                out.append('%');
                out.append(Integer.toHexString((c >> 4) & 0xF).toUpperCase());
                out.append(Integer.toHexString(c & 0xF).toUpperCase());
            }
        }
        return out.toString();
    }
}
