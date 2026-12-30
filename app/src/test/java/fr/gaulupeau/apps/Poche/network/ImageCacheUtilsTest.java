package fr.gaulupeau.apps.Poche.network;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class ImageCacheUtilsTest {

    @Test
    public void imagesWithoutPlainExtensionAreCachedToo() {
        String plain = ImageCacheUtils.getCacheImageName("https://site.example/a.jpg");
        assertTrue(plain.endsWith(".jpg"));

        String small = ImageCacheUtils.getCacheImageName("https://site.example/a.jpg?w=600");
        assertTrue(small.matches("[0-9a-f]+"));
        assertNotEquals(small, ImageCacheUtils.getCacheImageName("https://site.example/a.jpg?w=1200"));
        assertTrue(ImageCacheUtils.getCacheImageName("https://site.example/image").matches("[0-9a-f]+"));
    }

    @Test
    public void inlineImagesAreNotCached() {
        assertNull(ImageCacheUtils.getCacheImageName("data:image/png;base64,AAAA"));
    }

}
