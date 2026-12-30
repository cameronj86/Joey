package fr.gaulupeau.apps.Poche.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;

import java.util.Random;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.stats.FailedSave;

import static android.text.Html.escapeHtml;

/** What the reader shows instead of an article that wallabag couldn't get. */
class FailedSavePage {

    static final String URL_OPEN_HERE = "failed-save://open-here";
    static final String URL_OPEN_IN_BROWSER = "failed-save://open-in-browser";
    static final String URL_SHOW_SAVED = "failed-save://show-saved";

    private static final String CSS = "#content header.mbm {display: none;}"
            + ".failed {max-width: 30em; margin: 0 auto; padding: 8vh 0 2em; text-align: center;}"
            + "#content .failed img {width: 100%; max-width: 25em; height: auto; border-radius: 0;}"
            + "#content .failed h2 {font-family: 'Title Font', serif; font-size: 1.8em; font-weight: 600;"
            + " line-height: 1.15; margin: 1em 0 0.4em; text-wrap: balance;}"
            + "#content .failed .source {opacity: 0.65; font-size: 0.85em; overflow-wrap: anywhere;}"
            + "#content .failed a.button {display: block; max-width: 18em; margin: 0.7em auto 0;"
            + " padding: 0.7em 1em; border: 1px solid currentColor; border-radius: 2em;"
            + " text-decoration: none;}"
            + "#content .failed a.saved {display: inline-block; margin-top: 1.4em; padding: 0.5em;"
            + " opacity: 0.65; font-size: 0.85em;}";

    /** Each has a picture in the assets, and a joke in the string array at the same position. */
    private static final String[] PICTURES = {"computer", "printer", "cable"};
    /** Two of them in a bare room: one asks questions, the other is part machine. */
    private static final String PICTURE_BLOCKED = "interview";

    private static final Random RANDOM = new Random();
    private static int lastPicture = -1;

    private FailedSavePage() {}

    static String getHtml(Context context, Article article, FailedSave.Kind kind) {
        // a different one each time
        lastPicture = lastPicture < 0 ? RANDOM.nextInt(PICTURES.length)
                : (lastPicture + 1 + RANDOM.nextInt(PICTURES.length - 1)) % PICTURES.length;

        String picture = PICTURES[lastPicture];
        String headline = context.getResources()
                .getStringArray(R.array.failedSave_headlines)[lastPicture];
        if (kind == FailedSave.Kind.BLOCKED && RANDOM.nextBoolean()) {
            picture = PICTURE_BLOCKED;
            headline = context.getString(R.string.failedSave_headline_blocked);
        }

        String site = article.getDomain();
        if (TextUtils.isEmpty(site)) site = context.getString(R.string.failedSave_site);

        int reason;
        switch (kind) {
            case BLOCKED:
                reason = R.string.failedSave_blocked;
                break;
            case EMPTY:
                reason = R.string.failedSave_empty;
                break;
            default:
                reason = R.string.failedSave_notFetched;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("<style>").append(CSS).append("</style><div class=\"failed\">")
                .append("<img alt=\"\" src=\"failed-save/").append(picture).append(".svg\">")
                .append("<h2>").append(escapeHtml(headline)).append("</h2>")
                .append("<p>").append(escapeHtml(context.getString(reason, site))).append("</p>")
                .append("<p class=\"source\">").append(escapeHtml(article.getUrl())).append("</p>");
        appendLink(sb, "button", URL_OPEN_HERE, context.getString(R.string.failedSave_openHere));
        appendLink(sb, "button", URL_OPEN_IN_BROWSER, context.getString(R.string.d_urlAction_openInBrowser));
        if (kind != FailedSave.Kind.EMPTY || FailedSave.hasText(article)) {
            appendLink(sb, "saved", URL_SHOW_SAVED, context.getString(R.string.failedSave_showSaved));
        }
        return sb.append("</div>").toString();
    }

    private static void appendLink(StringBuilder sb, String cssClass, String url, String text) {
        sb.append("<a class=\"").append(cssClass).append("\" href=\"").append(url).append("\">")
                .append(escapeHtml(text)).append("</a>");
    }

    /**
     * Opens the page over the app, in the browser's own tab (a "custom tab"), so that its logins
     * and ad blocking work. Browsers without that feature open it the usual way.
     *
     * @return false if there is no browser
     */
    static boolean openHere(Context context, String url) {
        Bundle session = new Bundle();
        session.putBinder("android.support.customtabs.extra.SESSION", null);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .putExtras(session)
                .putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1);
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

}
