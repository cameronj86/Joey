package fr.gaulupeau.apps.Poche.stats;

/**
 * Counts words in article HTML without building a DOM.
 * Languages written without spaces are undercounted.
 */
final class WordCounter {

    private WordCounter() {}

    static int count(String html) {
        if (html == null) return 0;

        int words = 0;
        boolean inWord = false;

        int length = html.length();
        int i = 0;
        while (i < length) {
            char c = html.charAt(i);

            if (c == '<' && isTagStart(html, i)) {
                i = skipTag(html, i);
                inWord = false;
                continue;
            }

            if (c == '&') {
                int end = entityEnd(html, i);
                if (end > 0) {
                    if (isSeparatorEntity(html.substring(i + 1, end))) inWord = false;
                    i = end + 1;
                    continue;
                }
            }

            if (Character.isLetterOrDigit(c)) {
                if (!inWord) words++;
                inWord = true;
            } else if (Character.isWhitespace(c) || Character.isSpaceChar(c)
                    || c == '\u2013' || c == '\u2014') {
                inWord = false;
            } // other punctuation doesn't split words: "don't", "well-known", "3.5"

            i++;
        }

        return words;
    }

    private static boolean isTagStart(String html, int i) {
        if (i + 1 >= html.length()) return false;

        char next = html.charAt(i + 1);
        return Character.isLetter(next) || next == '/' || next == '!' || next == '?';
    }

    private static int skipTag(String html, int start) {
        if (html.startsWith("<!--", start)) return skipPast(html, "-->", start + 4);

        int end = skipPast(html, ">", start);

        for (String name : new String[]{"script", "style"}) {
            if (html.regionMatches(true, start + 1, name, 0, name.length())) {
                int close = start;
                while (close < html.length()
                        && !html.regionMatches(true, close, "</" + name, 0, name.length() + 2)) {
                    close++;
                }
                return skipPast(html, ">", close);
            }
        }

        return end;
    }

    private static int skipPast(String html, String s, int from) {
        int i = html.indexOf(s, from);
        return i < 0 ? html.length() : i + s.length();
    }

    private static int entityEnd(String html, int start) {
        for (int i = start + 1; i < html.length() && i < start + 12; i++) {
            char c = html.charAt(i);
            if (c == ';') return i > start + 1 ? i : -1;
            if (c != '#' && !Character.isLetterOrDigit(c)) return -1;
        }
        return -1;
    }

    private static boolean isSeparatorEntity(String entity) {
        switch (entity) {
            case "nbsp":
            case "#160":
            case "ensp":
            case "emsp":
            case "thinsp":
            case "ndash":
            case "#8211":
            case "mdash":
            case "#8212":
                return true;
        }
        return false;
    }

}
