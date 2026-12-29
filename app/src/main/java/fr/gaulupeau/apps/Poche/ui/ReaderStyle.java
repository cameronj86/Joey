package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.graphics.Color;
import android.webkit.WebView;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.MaterialColors;

import org.json.JSONObject;

import java.util.Locale;

import fr.gaulupeau.apps.InThePoche.R;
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

    /** The same colors as in the rest of the app, unless they are in the style sheet already. */
    private static String getColors(Context context) {
        String css = "";
        if (Themes.getCurrentTheme().hasPalette()) {
            int background = getColor(context, android.R.attr.colorBackground);
            int ink = getColor(context, R.attr.colorInk);
            css += "--background: " + toCss(background) + "; --ink: " + toCss(ink)
                    + "; --muted: " + toCss(getColor(context, R.attr.colorMuted))
                    + "; --rule: " + toCss(ColorUtils.blendARGB(background, ink, 0.4f))
                    + "; --line: " + toCss(getColor(context, R.attr.colorLine))
                    + "; --soft: " + toCss(getColor(context, R.attr.colorCard)) + ";";
        }
        if (Themes.hasAccent()) css += "--mark: " + toCss(getColor(context, R.attr.colorHighlight)) + ";";
        return css.isEmpty() ? "" : "body, body.night {" + css + "}";
    }

    private static int getColor(Context context, int attribute) {
        return MaterialColors.getColor(context, attribute, Color.GRAY);
    }

    private static String toCss(int color) {
        return String.format(Locale.US, "#%06x", color & 0xffffff);
    }

    private static String getCss(Context context) {
        Settings settings = App.getSettings();
        return getColors(context) + Fonts.getCss(context)
                + "#content {" + settings.getLineSpacing().css + "}"
                + settings.getMargins().css;
    }

}
