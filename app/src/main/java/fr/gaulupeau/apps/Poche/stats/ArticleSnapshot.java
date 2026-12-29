package fr.gaulupeau.apps.Poche.stats;

import android.content.ContentValues;

import java.util.Date;

import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.Tag;

/**
 * A copy of the article's details to keep with each log entry,
 * so the history doesn't depend on the article still being there.
 */
final class ArticleSnapshot {

    static final String COLUMNS = "article_id INTEGER, url TEXT, title TEXT, domain TEXT,"
            + " authors TEXT, tags TEXT, saved_at INTEGER, words INTEGER NOT NULL";

    /** The server estimates reading time with this speed. */
    private static final int SERVER_WORDS_PER_MINUTE = 200;

    private final ContentValues values = new ContentValues();
    private final String content;
    private final int estimatedWords;

    private Integer words;

    ArticleSnapshot(Article article) {
        values.put("article_id", article.getArticleId());
        values.put("url", article.getUrl());
        values.put("title", article.getTitle());
        values.put("domain", article.getDomain());
        values.put("authors", article.getAuthors());
        values.put("tags", joinTags(article));

        Date savedAt = article.getCreationDate();
        values.put("saved_at", savedAt != null ? savedAt.getTime() : null);

        content = article.getContent();
        estimatedWords = article.getEstimatedReadingTime() * SERVER_WORDS_PER_MINUTE;
    }

    /** Goes through the whole article the first time, so keep it off the main thread. */
    synchronized int getWords() {
        if (words == null) words = content != null ? WordCounter.count(content) : estimatedWords;
        return words;
    }

    Integer getArticleId() {
        return values.getAsInteger("article_id");
    }

    ContentValues toValues() {
        ContentValues result = new ContentValues(values);
        result.put("words", getWords());
        return result;
    }

    /** One tag per line: labels can contain commas. */
    private static String joinTags(Article article) {
        StringBuilder sb = new StringBuilder();
        for (Tag tag : article.getTags()) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(tag.getLabel());
        }
        return sb.toString();
    }

}
