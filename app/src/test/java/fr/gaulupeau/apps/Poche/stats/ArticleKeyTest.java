package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** The same cases as in FeedFlow's ArticleKeyTest.kt, apart from the exact keys. */
public class ArticleKeyTest {

    @Test
    public void linksToTheSameArticleAreEqualWhereverTheyCameFrom() {
        for (String url : new String[] {
                "https://example.com/2026/Story",
                "http://www.example.com/2026/Story/",
                " https://EXAMPLE.com/2026/Story#comments",
                "https://example.com/2026/Story?utm_source=rss&utm_medium=feed",
                "https://example.com/2026/Story/?fbclid=abc#top"}) {
            assertEquals(url, "example.com/2026/Story", ArticleKey.fromUrl(url));
        }
    }

    @Test
    public void parametersThatPickTheArticleAreKept() {
        assertEquals("news.ycombinator.com/item?id=1",
                ArticleKey.fromUrl("https://news.ycombinator.com/item?utm_term=a&id=1"));
        assertEquals("example.com/?a=1&b=2", ArticleKey.fromUrl("https://example.com?a=1&&b=2"));
        assertNotEquals(ArticleKey.fromUrl("https://news.ycombinator.com/item?id=1"),
                ArticleKey.fromUrl("https://news.ycombinator.com/item?id=2"));
        assertNotEquals(ArticleKey.fromUrl("https://example.com/Story"),
                ArticleKey.fromUrl("https://example.com/story"));
    }

    @Test
    public void noUrlIsNoKey() {
        for (String url : new String[] {null, "", " ", "https://"}) assertNull(ArticleKey.fromUrl(url));
    }

}
