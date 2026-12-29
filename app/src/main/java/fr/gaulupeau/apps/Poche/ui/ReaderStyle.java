package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.webkit.WebView;

import org.json.JSONObject;

import fr.gaulupeau.apps.Poche.App;
import fr.gaulupeau.apps.Poche.data.Settings;

/** The part of the article page's style that the reader's layout panel changes. */
public class ReaderStyle {

    public enum Spacing {
        TIGHT("line-height: 1.38;"), NORMAL(""), LOOSE("line-height: 1.85;");

        private final String css;

        Spacing(String css) {
            this.css = css;
        }
    }

    public enum Margins {
        NARROW(0.4, 50), NORMAL(1, 0), WIDE(1.9, 40);

        private final String css;

        /** @param maxWidth only for screens as wide as a tablet on its side, in em */
        Margins(double scale, int maxWidth) {
            css = scale == 1 ? "" : "#content {--side-scale: " + scale + ";"
                    + " padding-left: calc(var(--side, 1em) * " + scale + ");"
                    + " padding-right: calc(var(--side, 1em) * " + scale + ");}"
                    + "@media (min-width: 1000px) {#content {max-width: " + maxWidth + "em;}}";
        }
    }

    private static final String ELEMENT_ID = "reader-style";

    private ReaderStyle() {}

    static String getHtml(Context context) {
        return "\n\t\t<style id=\"" + ELEMENT_ID + "\">" + getCss(context) + "</style>";
    }

    /** Applies changed settings to a page that is already loaded. */
    static void apply(WebView webView) {
        webView.evaluateJavascript("document.getElementById('" + ELEMENT_ID + "').textContent = "
                + JSONObject.quote(getCss(webView.getContext())), null);
    }

    private static String getCss(Context context) {
        Settings settings = App.getSettings();
        return Fonts.getCss(context)
                + "#content {" + settings.getLineSpacing().css + "}"
                + settings.getMargins().css;
    }

}
