package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import fr.gaulupeau.apps.Poche.stats.FailedSave.Kind;

public class FailedSaveTest {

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
