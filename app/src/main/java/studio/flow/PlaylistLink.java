package studio.flow;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure helpers for accepting the many shapes of a NetEase playlist share link. */
final class PlaylistLink {
    private static final Pattern URL_ID = Pattern.compile("(?i)(?:[?&]id=|/playlist/)(\\d{4,})");
    private static final Pattern DIGITS = Pattern.compile("\\d{4,}");

    private PlaylistLink() {}

    static long playlistId(String input) {
        if (input == null) return -1;
        String text = input.trim();
        if (text.isEmpty()) return -1;
        Matcher m = URL_ID.matcher(text);
        if (m.find()) return number(m.group(1));
        if (DIGITS.matcher(text).matches()) return number(text);
        return -1;
    }

    static String cookie(String input) {
        if (input == null) return "";
        String value = input.trim();
        if (value.regionMatches(true, 0, "cookie:", 0, 7)) value = value.substring(7).trim();
        value = value.replaceAll("[\\r\\n]+", "; ");
        if (value.isEmpty()) return "";
        if (value.indexOf('=') < 0) value = "MUSIC_U=" + value;
        return value;
    }

    private static long number(String text) {
        try {
            long id = Long.parseLong(text);
            return id > 0 ? id : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
