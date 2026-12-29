package fr.gaulupeau.apps.Poche.data;

import android.database.Cursor;
import android.text.Html;
import android.text.TextUtils;

import org.greenrobot.greendao.database.Database;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import fr.gaulupeau.apps.Poche.data.dao.ArticleContentDao;

/** The first words of articles, for lists. */
public class Excerpts {

    private static final int HTML_LENGTH = 6000;
    /** Anything shorter is all of the text. */
    public static final int TEXT_LENGTH = 300;

    private static final Pattern NOT_TEXT = Pattern.compile(
            "<!--.*?-->|<(figure|figcaption|script|style|table|h[1-6]|svg|picture)\\b.*?</\\1>"
                    + "|<(figure|script|style|svg)\\b(?!.*</\\2>).*$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern INLINE_TAG = Pattern.compile(
            "</?(a|abbr|b|code|em|font|i|mark|s|small|span|strong|sub|sup|u)\\b[^>]*>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("<[^>]*(>|$)");
    private static final Pattern SPACE = Pattern.compile("[\\s\\u00a0]+");
    private static final Pattern CUT_ENTITY = Pattern.compile("&#?\\w{0,8}$");

    private Excerpts() {}

    /** Reads only the start of each article, since a whole one can be megabytes long. */
    public static Map<Long, String> load(Database db, Collection<Long> ids) {
        Map<Long, String> result = new HashMap<>();
        if (ids.isEmpty()) return result;

        String sql = "SELECT " + ArticleContentDao.Properties.Id.columnName
                + ", substr(" + ArticleContentDao.Properties.Content.columnName + ", 1, " + HTML_LENGTH
                + ") FROM " + ArticleContentDao.TABLENAME
                + " WHERE " + ArticleContentDao.Properties.Id.columnName
                + " IN (" + TextUtils.join(",", ids) + ")";
        try (Cursor cursor = db.rawQuery(sql, null)) {
            while (cursor.moveToNext()) {
                result.put(cursor.getLong(0), fromHtml(cursor.getString(1)));
            }
        }
        return result;
    }

    @SuppressWarnings("deprecation") // the replacement needs API 24
    static String fromHtml(String html) {
        if (html == null) return "";

        String text = NOT_TEXT.matcher(html).replaceAll(" ");
        text = INLINE_TAG.matcher(text).replaceAll("");
        text = TAG.matcher(text).replaceAll(" ");
        text = SPACE.matcher(text).replaceAll(" ").trim();
        if (text.length() > TEXT_LENGTH) text = text.substring(0, TEXT_LENGTH);
        text = CUT_ENTITY.matcher(text).replaceAll("");
        return SPACE.matcher(Html.fromHtml(text).toString()).replaceAll(" ").trim();
    }

}
