package fr.gaulupeau.apps.Poche.ui;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

import fr.gaulupeau.apps.InThePoche.R;
import fr.gaulupeau.apps.Poche.App;

/** Fonts for article titles and article text. The rest of the interface uses the theme's font. */
public class Fonts {

    private static final String TAG = Fonts.class.getSimpleName();

    private static final String ASSETS_DIR = "fonts/";
    private static final int CUSTOM_FONT_MAX_SIZE = 20 * 1024 * 1024;

    public enum Font {
        CASLON("Libre Caslon Condensed", "LibreCaslonCondensed-SemiBold", null),
        FRANKLIN("Libre Franklin", "LibreFranklin-Medium", null),
        FRANK_RUHL("Frank Ruhl Libre", "FrankRuhlLibre-Medium", null),
        BODONI("Libre Bodoni", "LibreBodoni-Medium", null),
        SOURCE_SERIF("Source Serif", "SourceSerif4-Bold", "SourceSerif4"),
        GELASIO("Gelasio", "Gelasio-Bold", "Gelasio"),
        VOLLKORN("Vollkorn", null, "Vollkorn"),
        CHARIS("Charis SIL", null, "CharisSIL"),
        LITERATA("Literata", null, "Literata"),
        QUATTRO("iA Writer Quattro", null, "iAWriterQuattro"),
        SYSTEM_SERIF(null, null, null),
        SYSTEM_SANS(null, null, null),
        CUSTOM(null, null, null);

        private final String name;
        private final String titleFile;
        private final String textFile;

        Font(String name, String titleFile, String textFile) {
            this.name = name;
            this.titleFile = titleFile;
            this.textFile = textFile;
        }
    }

    private static Font titleTypefaceFont;
    private static Typeface titleTypeface;

    private Fonts() {}

    public static List<Font> getTitleFonts() {
        List<Font> fonts = new ArrayList<>();
        for (Font font : Font.values()) {
            if (font.titleFile != null || isAlwaysListed(font)) fonts.add(font);
        }
        return fonts;
    }

    public static List<Font> getBodyFonts() {
        List<Font> fonts = new ArrayList<>();
        for (Font font : Font.values()) {
            if (font.textFile != null || isAlwaysListed(font)) fonts.add(font);
        }
        return fonts;
    }

    private static boolean isAlwaysListed(Font font) {
        return font == Font.SYSTEM_SERIF || font == Font.SYSTEM_SANS
                || font == Font.CUSTOM && App.getSettings().getCustomFontName() != null;
    }

    public static String getName(Context context, Font font) {
        switch (font) {
            case SYSTEM_SERIF:
                return context.getString(R.string.font_systemSerif);
            case SYSTEM_SANS:
                return context.getString(R.string.font_systemSans);
            case CUSTOM:
                return context.getString(R.string.customFont_name,
                        App.getSettings().getCustomFontName());
            default:
                return font.name;
        }
    }

    public static Typeface getTitleTypeface(Context context) {
        Font font = App.getSettings().getTitleFont();
        if (font != titleTypefaceFont) {
            titleTypeface = loadTitleTypeface(context, font);
            titleTypefaceFont = font;
        }
        return titleTypeface;
    }

    private static Typeface loadTitleTypeface(Context context, Font font) {
        try {
            if (font.titleFile != null) {
                return Typeface.createFromAsset(context.getAssets(),
                        ASSETS_DIR + font.titleFile + ".ttf");
            }
            if (font == Font.CUSTOM) {
                return Typeface.createFromFile(getCustomFontFile(context));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "loadTitleTypeface() couldn't load " + font, e);
        }
        return Typeface.create(font == Font.SYSTEM_SANS
                ? Typeface.SANS_SERIF : Typeface.SERIF, Typeface.BOLD);
    }

    /** The style element that puts the chosen fonts into the article page. */
    public static String getHtmlStyle(Context context) {
        Font title = App.getSettings().getTitleFont();
        Font text = App.getSettings().getBodyFont();

        StringBuilder sb = new StringBuilder("\n\t\t<style>");
        if (title.titleFile != null) {
            appendFontFace(sb, "Title Font", "100 900", "normal", getAssetUrl(title.titleFile));
        }
        if (text.textFile != null) {
            appendFontFace(sb, "Text Font", "400", "normal", getAssetUrl(text.textFile + "-Regular"));
            appendFontFace(sb, "Text Font", "400", "italic", getAssetUrl(text.textFile + "-Italic"));
            appendFontFace(sb, "Text Font", "700", "normal", getAssetUrl(text.textFile + "-Bold"));
        }
        if (title == Font.CUSTOM || text == Font.CUSTOM) {
            // WebView may not be allowed to read the app's files, so the font is part of the page
            String url = getCustomFontDataUrl(context);
            if (url != null) {
                if (title == Font.CUSTOM) appendFontFace(sb, "Title Font", "100 900", "normal", url);
                if (text == Font.CUSTOM) appendFontFace(sb, "Text Font", "400", "normal", url);
            }
        }
        sb.append("body {font-family: 'Text Font', ").append(getFallback(text)).append(";}")
                .append("header.mbm h1 {font-family: 'Title Font', ").append(getFallback(title)).append(";}")
                .append("</style>");

        return sb.toString();
    }

    private static String getFallback(Font font) {
        return font == Font.SYSTEM_SANS || font == Font.FRANKLIN ? "sans-serif" : "serif";
    }

    private static String getAssetUrl(String file) {
        return ASSETS_DIR + file + ".ttf";
    }

    private static void appendFontFace(StringBuilder sb, String family,
                                       String weight, String style, String url) {
        sb.append("@font-face {font-family: '").append(family)
                .append("'; font-weight: ").append(weight)
                .append("; font-style: ").append(style)
                .append("; src: url('").append(url).append("');}");
    }

    private static File getCustomFontFile(Context context) {
        return new File(context.getFilesDir(), "custom_font");
    }

    private static String getCustomFontDataUrl(Context context) {
        try (InputStream in = new FileInputStream(getCustomFontFile(context))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(in, out);
            return "data:font/ttf;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (IOException e) {
            Log.w(TAG, "getCustomFontDataUrl()", e);
            return null;
        }
    }

    /** Keeps a copy of the font file. Returns false if Android can't use it. */
    public static boolean addCustomFont(Context context, Uri uri) {
        File file = getCustomFontFile(context);
        File newFile = new File(file.getPath() + ".new");

        try (InputStream in = context.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(newFile)) {
            if (in == null) return false;
            copy(in, out);
        } catch (IOException | SecurityException e) {
            Log.w(TAG, "addCustomFont()", e);
            newFile.delete();
            return false;
        }

        if (!isFont(newFile) || !newFile.renameTo(file)) {
            newFile.delete();
            return false;
        }

        App.getSettings().setCustomFontName(getFileName(context, uri));
        titleTypefaceFont = null;
        return true;
    }

    private static boolean isFont(File file) {
        // createFromFile() falls back to the default font for some bad files, so check the header too
        byte[] header = new byte[4];
        try (InputStream in = new FileInputStream(file)) {
            if (in.read(header) != header.length) return false;
        } catch (IOException e) {
            return false;
        }
        int tag = (header[0] & 0xff) << 24 | (header[1] & 0xff) << 16
                | (header[2] & 0xff) << 8 | header[3] & 0xff;
        if (tag != 0x00010000 && tag != 0x4f54544f && tag != 0x74727565) return false; // OTTO, true

        try {
            return Typeface.createFromFile(file) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String getFileName(Context context, Uri uri) {
        String name = null;
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "getFileName()", e);
        }
        if (name == null) name = uri.getLastPathSegment();
        return name == null ? "" : name.replaceFirst("\\.[A-Za-z0-9]+$", "");
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[8192];
        int total = 0;
        for (int n; (n = in.read(buffer)) != -1; ) {
            total += n;
            if (total > CUSTOM_FONT_MAX_SIZE) throw new IOException("The file is too big");
            out.write(buffer, 0, n);
        }
    }

}
