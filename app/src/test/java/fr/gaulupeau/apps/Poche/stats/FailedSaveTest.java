package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import fr.gaulupeau.apps.Poche.data.Excerpts;
import fr.gaulupeau.apps.Poche.data.dao.entities.Article;
import fr.gaulupeau.apps.Poche.data.dao.entities.ArticleContent;
import fr.gaulupeau.apps.Poche.stats.FailedSave.Kind;

public class FailedSaveTest {

    @Test
    public void shortTextsNamedAfterTheirAddressAreSuspicious() {
        String url = "https://www.tideline.example/2026/late-light-4711?from=feed";
        String text = "<p>Subscribe to read the rest of this story.</p>";
        for (String title : new String[]{url, "tideline.example", "late-light-4711",
                "tideline.example/2026/late-light-4711"}) {
            assertTrue(title, FailedSave.isSuspicious(title, text, url, null));
            assertFalse(title, FailedSave.isSuspicious(title, LONG_TEXT, url, null));
        }
        assertFalse(FailedSave.isSuspicious("The late light", text, url, null));
        assertFalse(FailedSave.isSuspicious("About", text, "https://tideline.example/about"));
        assertFalse(FailedSave.isSuspicious("photo-1.jpg", "<img src=\"photo-1.jpg\">",
                "https://tideline.example/photo-1.jpg"));
        assertTrue(FailedSave.isSuspicious("The late light", "", url));
        assertTrue(FailedSave.isSuspicious("Just a moment...", "<p>Please wait</p>", url));
    }

    private static final String LONG_TEXT = "<p>"
            + "The security check at the harbour was a man and a dog. ".repeat(20) + "</p>";

    @Test
    public void wallabagsOwnMessage() {
        assertEquals(Kind.NOT_FETCHED, FailedSave.getKind("No title found",
                "wallabag can't retrieve contents for this article. Please <a href=\"https://doc.wallabag.org"
                        + "/en/user/errors_during_fetching.html\">troubleshoot this issue</a>."));
    }

    @Test
    public void captchaPages() {
        assertEquals(Kind.BLOCKED, FailedSave.getKind("Client Challenge",
                "<p>JavaScript is disabled in your browser.</p>"));
        assertEquals(Kind.BLOCKED, FailedSave.getKind("Just a moment...", "<p>Please wait</p>"));
        assertEquals(Kind.BLOCKED, FailedSave.getKind("tideline.example",
                "<p>Verify you are human by completing the action below.</p>"));
    }

    @Test
    public void moreCaptchaPages() {
        for (String title : new String[]{"Human Verification", "One moment, please...", "Please wait",
                "Too Many Requests", "Browser check", "Verify you're human", "429 Too Many Requests"}) {
            assertEquals(title, Kind.BLOCKED, FailedSave.getKind(title, "<p>A line of text.</p>"));
        }
        assertEquals(Kind.BLOCKED, FailedSave.getKind("tideline.example",
                "<p>Performance and security by Cloudflare Ray ID: 8a</p>"));
        assertNull(FailedSave.getKind("One moment", LONG_TEXT));
        assertNull(FailedSave.getKind("Please wait for the ferry", "<p>A line of text about it.</p>"));
    }

    @Test
    public void blockedPagesWithLongExcerpts() {
        String challenge = "Client Challenge JavaScript is disabled in your browser. Please enable JavaScript"
                + " to proceed. A required part of this site couldn't load. This may be due to a browser"
                + " extension, network issues, or browser settings. Please check your connection, disable any"
                + " ad blockers, or try using a different browser.";
        String cloudFront = "ERROR: The request could not be satisfied Request blocked. We can't connect to the"
                + " server for this app or website at this time. There might be too much traffic or a"
                + " configuration error. Try again later, or contact the app or website owner. If you provide"
                + " content to customers through CloudFront, you can find steps to troubleshoot.";

        assertTrue(isFailedInList("Client Challenge", challenge));
        assertTrue(isFailedInList("ERROR: The request could not be satisfied", cloudFront));
        assertTrue(isFailedInList("The request could not be satisfied", cloudFront));
        assertFalse(isFailedInList("Security check", LONG_TEXT));
        assertFalse(isFailedInList("The late light", LONG_TEXT));
    }

    private static boolean isFailedInList(String title, String text) {
        Article article = new Article();
        article.setTitle(title);
        article.setArticleContent(new ArticleContent(null, text));
        assertTrue(text.length() > Excerpts.TEXT_LENGTH - 10);
        return FailedSave.isFailed(article, text.substring(0, Math.min(text.length(), Excerpts.TEXT_LENGTH)));
    }

    @Test
    public void emptyPages() {
        assertEquals(Kind.EMPTY, FailedSave.getKind("The late light", "<p> </p>"));
        assertNull(FailedSave.getKind("One photo", "<p><img src=\"a.jpg\"/></p>"));
    }

    @Test
    public void realArticlesAreLeftAlone() {
        assertNull(FailedSave.getKind("Security check", LONG_TEXT));
        assertNull(FailedSave.getKind("Why captcha pages exist", "<p>A short note.</p>"));
        assertNull(FailedSave.getKind("A note", "<p>Two lines, and that is all of it.</p>"));
    }

}
