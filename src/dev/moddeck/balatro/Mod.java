package dev.moddeck.balatro;

/** One mod as it appears in the list. */
final class Mod {

    static final String SOURCE_GAMEBANANA = "gamebanana";
    static final String SOURCE_GITHUB = "github";
    static final String SOURCE_THUNDERSTORE = "thunderstore";

    final String source;
    final String key;
    final String name;
    final String author;
    final String category;
    final String version;
    final String stat;
    final String description;
    final String pageUrl;
    final String thumbUrl;
    final int gbId;
    /** GitHub "owner/name" or Thunderstore "owner/name". */
    final String repo;

    Mod(String source, String key, String name, String author, String category, String version, String stat,
        String description, String pageUrl, String thumbUrl, int gbId, String repo) {
        this.source = source;
        this.key = key;
        this.name = name;
        this.author = author;
        this.category = category;
        this.version = version;
        this.stat = stat;
        this.description = description;
        this.pageUrl = pageUrl;
        this.thumbUrl = thumbUrl;
        this.gbId = gbId;
        this.repo = repo;
    }

    String metaLine() {
        StringBuilder builder = new StringBuilder();
        if (author != null && author.length() > 0) builder.append(author);
        if (category != null && category.length() > 0) {
            if (builder.length() > 0) builder.append(" · ");
            builder.append(category);
        }
        if (version != null && version.length() > 0) {
            if (builder.length() > 0) builder.append(" · ");
            builder.append("v").append(version);
        }
        return builder.toString();
    }
}
