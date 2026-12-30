package fr.gaulupeau.apps.Poche.stats;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What makes two log entries the same article. Article IDs differ between apps, so it is the URL
 * without the parts that depend on where the link came from.
 * FeedFlow has the same rules in ArticleKey.kt: change both or articles count twice.
 */
final class ArticleKey {

    private static final String[] TRACKING_PREFIXES = {"utm_", "at_", "mc_", "_hs", "pk_", "mtm_"};

    // "ref" and "source" are missing on purpose: some sites use them to pick the page
    private static final Set<String> TRACKING_PARAMETERS = new HashSet<>(Arrays.asList(
            "fbclid", "gclid", "dclid", "msclkid", "yclid", "twclid", "igshid", "igsh",
            "mkt_tok", "cmpid", "guccounter"));

    private ArticleKey() {}

    /** @return null if there is no address in the URL */
    static String fromUrl(String url) {
        if (url == null) return null;

        String address = before(url.trim(), '#');
        int scheme = address.indexOf("://");
        if (scheme >= 0) address = address.substring(scheme + 3);

        String page = before(address, '?');
        while (page.endsWith("/")) page = page.substring(0, page.length() - 1);
        if (page.isEmpty()) return null;

        String host = before(page, '/').toLowerCase(Locale.ROOT);
        String path = page.substring(Math.min(page.length(), host.length() + 1));
        if (host.startsWith("www.")) host = host.substring(4);

        StringBuilder key = new StringBuilder(host).append('/').append(path);
        char separator = '?';
        int query = address.indexOf('?');
        if (query >= 0) {
            for (String parameter : address.substring(query + 1).split("&")) {
                if (parameter.isEmpty()
                        || isTracking(before(parameter, '=').toLowerCase(Locale.ROOT))) continue;
                key.append(separator).append(parameter);
                separator = '&';
            }
        }
        return key.toString();
    }

    private static boolean isTracking(String parameter) {
        if (TRACKING_PARAMETERS.contains(parameter)) return true;
        for (String prefix : TRACKING_PREFIXES) {
            if (parameter.startsWith(prefix)) return true;
        }
        return false;
    }

    private static String before(String s, char c) {
        int index = s.indexOf(c);
        return index < 0 ? s : s.substring(0, index);
    }

}
