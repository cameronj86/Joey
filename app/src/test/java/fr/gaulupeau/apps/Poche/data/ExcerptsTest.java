package fr.gaulupeau.apps.Poche.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ExcerptsTest {

    @Test
    public void keepsOnlyTheText() {
        assertEquals("Salt & light, twice. Next one.", Excerpts.fromHtml(
                "<figure><img src='a.jpg'><figcaption>A caption</figcaption></figure><h2>Heading</h2>"
                        + "<p>Salt &amp; <a href='#'>li<b>ght</b></a>, twice.</p>\n<p>Next&nbsp;one.</p>"));
    }

    @Test
    public void copesWithACutEnd() {
        assertEquals("One", Excerpts.fromHtml("<p>One</p><img src=\"http://exam"));
        assertEquals("One", Excerpts.fromHtml("<p>One</p><figure><figcaption>Not th"));
        assertEquals("", Excerpts.fromHtml(null));
        assertTrue(Excerpts.fromHtml("<p>" + "word ".repeat(1000)).length() <= 300);
    }

}
