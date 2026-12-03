package dev.moddeck.balatro;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /**
     * Rough popularity for the random draw's min/max limits: views on GameBanana, stars on
     * GitHub, downloads on Thunderstore — whatever the source put in the stat line.
     */
    int popularity() {
        if (stat == null || stat.length() == 0) return 0;
        Matcher matcher = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*([kKmM]?)").matcher(stat);
        int best = 0;
        while (matcher.find()) {
            double value;
            try {
                value = Double.parseDouble(matcher.group(1));
            } catch (Exception error) {
                continue;
            }
            String suffix = matcher.group(2).toLowerCase(Locale.US);
            if ("k".equals(suffix)) value *= 1000;
            else if ("m".equals(suffix)) value *= 1000000;
            if (value > best) best = (int) Math.min(Integer.MAX_VALUE, value);
        }
        return best;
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
