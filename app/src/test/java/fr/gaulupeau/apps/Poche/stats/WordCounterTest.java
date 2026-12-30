package fr.gaulupeau.apps.Poche.stats;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WordCounterTest {

    @Test
    public void countsWordsBetweenTags() {
        assertEquals(5, WordCounter.count("<h1>Two words</h1><p>and <b>three</b> more</p>"));
        assertEquals(2, WordCounter.count("<p>one</p><p>two</p>"));
    }

    @Test
    public void keepsPunctuatedWordsWhole() {
        assertEquals(3, WordCounter.count("don't well-known 3.5"));
        assertEquals(1, WordCounter.count("don&#39;t"));
        assertEquals(2, WordCounter.count("one \u2014 two"));
        assertEquals(4, WordCounter.count("one\u2014two&nbsp;three&mdash;four"));
    }

    @Test
    public void ignoresMarkupThatIsNotText() {
        assertEquals(1, WordCounter.count("<style>p { color: red }</style>word"));
        assertEquals(1, WordCounter.count("<script>if (a < b) run()</script>word"));
        assertEquals(1, WordCounter.count("<!-- a <b>hidden</b> note -->word"));
        assertEquals(1, WordCounter.count("<img alt=\"a picture\">word"));
    }

    @Test
    public void copesWithBrokenHtml() {
        assertEquals(0, WordCounter.count(null));
        assertEquals(0, WordCounter.count(""));
        assertEquals(2, WordCounter.count("AT&T 5 < &"));
        assertEquals(1, WordCounter.count("word <b"));
        assertEquals(1, WordCounter.count("word <script>never closed"));
    }

}
