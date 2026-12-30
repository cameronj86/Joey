package fr.gaulupeau.apps.Poche.stats;

import android.text.TextUtils;
import android.util.Log;

import java.util.List;
import java.util.regex.Pattern;

import fr.gaulupeau.apps.Poche.data.Excerpts;
import fr.gaulupeau.apps.Poche.data.dao.ArticleDao;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;

/** Recognizes articles whose text wallabag couldn't get. */
public class FailedSave {

    public enum Kind {
        /** wallabag says so */
        NOT_FETCHED,
        /** the site showed something else, such as a captcha. This is a guess */
        BLOCKED,
        /** there is nothing in it */
        EMPTY
    }

    private static final String TAG = FailedSave.class.getSimpleName();

    /** Pages that ask for a proof of being human are short. Articles about them aren't. */
    private static final int BLOCKED_MAX_WORDS = 120;

    /** Fewer are what is left of a page, such as "Loading". Short posts can be very short. */
    private static final int MIN_WORDS = 5;

    /** The default of wallabag.fetching_error_message, and the address it links to. */
    private static final Pattern NOT_FETCHED = Pattern.compile(
            "wallabag can.{1,8}t retrieve contents for this article|errors_during_fetching",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BLOCKED_TITLE = Pattern.compile("^\\W*(client challenge"
            + "|just a moment|attention required|access denied|access to this page has been denied"
            + "|are you a robot|robot or human|security check|vercel security checkpoint"
            + "|human verification|verify(ing)? (that )?you are (a )?human|bot verification"
            + "|pardon our interruption|ddos-guard|403 forbidden|request blocked|captcha\\W*$"
            + "|one moment|please wait\\W*$|checking your browser|you have been blocked|are you human"
            + "|(please )?(verify|confirm) (that )?you('|’| a)re (a )?human"
            + "|performing security verification|too many requests|429\\b|bot check|challenge validation"
            + "|(human|captcha|browser|security) (challenge|verification|check)\\W*$)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BLOCKED_TEXT = Pattern.compile(
            "enable javascript and cookies to continue|verify (that )?you('|’| a)re (a )?human"
            + "|(are|you're|you’re) not a robot|unusual traffic from your|checking your browser"
            + "|please enable js and disable any ad blocker|(solve|complete) (the|this) captcha"
            + "|press (and|&) hold to confirm|performing security verification|incapsula incident"
            + "|cloudflare ray id|javascript is (disabled|not available)|please enable cookies"
            + "|automated (access|requests|traffic)|prove (that )?you('|’| a)re (a )?human",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern MEDIA = Pattern.compile("<(img|video|audio|iframe|embed|object|picture|svg)\\b",
            Pattern.CASE_INSENSITIVE);

    private FailedSave() {}

    /** Faster than {@link #getKind(Article)} for many articles, because it doesn't look into long ones. */
    public static boolean isShortAndFailed(Article article) {
        return article.getEstimatedReadingTime() <= 1 && getKind(article) != null;
    }

    /** @return null if the article looks fine */
    public static Kind getKind(Article article) {
        String content = article.getContent();
        // null: too long to load, so there is something
        if (content == null) return null;

        Kind kind = getKind(article.getTitle(), content);
        return kind == null && WordCounter.count(content) < MIN_WORDS && !MEDIA.matcher(content).find()
                ? Kind.EMPTY : kind;
    }

    public static boolean hasText(Article article) {
        String content = article.getContent();
        return content == null || WordCounter.count(content) > 0;
    }

    /** For lists: cheaper, but articles with pictures only are not checked. */
    public static boolean isFailed(Article article, String excerpt) {
        return !TextUtils.isEmpty(excerpt) && excerpt.length() < Excerpts.TEXT_LENGTH - 10
                && getKind(article.getTitle(), excerpt) != null;
    }

    static Kind getKind(String title, String html) {
        int words = WordCounter.count(html);
        if (words == 0) return MEDIA.matcher(html).find() ? null : Kind.EMPTY;
        if (words > BLOCKED_MAX_WORDS) return null;

        if (NOT_FETCHED.matcher(html).find()) return Kind.NOT_FETCHED;

        return title != null && BLOCKED_TITLE.matcher(title).find()
                || BLOCKED_TEXT.matcher(html).find() ? Kind.BLOCKED : null;
    }

    /** Remembers the failed saves of all articles, once each. */
    public static void log(ArticleDao articleDao) {
        try {
            // the server's estimate for the texts in question is 0 or 1 minute
            List<Article> articles = articleDao.queryBuilder()
                    .where(ArticleDao.Properties.ArticleId.isNotNull(),
                            ArticleDao.Properties.EstimatedReadingTime.le(1))
                    .list();
            for (Article article : articles) {
                if (getKind(article) != null) ReadingLog.getInstance().addFailedSave(article);
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "log() failed", e);
        }
    }

}
