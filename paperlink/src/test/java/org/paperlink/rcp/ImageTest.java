package org.paperlink.rcp;

import org.junit.jupiter.api.Test;
import org.paperlink.rcp.image.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

class ImageTest {
    @Test void correctSizeOrientationAndColor() throws Exception {
        for (TagProfile profile : TagProfile.PROFILES.values()) {
            var source = new BufferedImage(profile.width(), profile.height(), BufferedImage.TYPE_INT_RGB);
            var g = source.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0,0,profile.width(), profile.height());
            g.setColor(Color.RED);
            g.fillRect(0,0,profile.width()/2,profile.height()/2);
            g.setColor(Color.BLACK);
            g.fillRect(profile.width()/2,profile.height()/2,profile.width()/2,profile.height()/2);
            g.dispose();
            var color = ImageEncoder.encode(source, profile, true);
            var mono = ImageEncoder.encode(source, profile, false);
            int planeSize = profile.width() * profile.height() / 8;
            assertEquals(2*planeSize, color.data().length);
            assertEquals(planeSize, mono.data().length);
            BufferedImage preview = ImageIO.read(new ByteArrayInputStream(color.preview()));
            assertEquals(profile.width(), preview.getWidth());
            assertEquals(profile.height(), preview.getHeight());
            assertEquals(Color.RED.getRGB(), preview.getRGB(1,1));
            assertEquals(Color.BLACK.getRGB(), preview.getRGB(profile.width()-1,profile.height()-1));
            assertEquals(Color.WHITE.getRGB(), preview.getRGB(profile.width()-1,0));
            // Original top-left red pixel is the rightmost pixel on framebuffer row zero.
            int offset = profile.framebufferWidth() - 1;
            assertNotEquals(0, color.data()[planeSize + offset/8] & (0x80 >>> (offset%8)));
        }
    }

    @Test void rejectsBadImagesAndGeometry() {
        assertThrows(IllegalArgumentException.class, () -> ImageEncoder.prepare(new byte[]{1,2,3}, TagProfile.PROFILES.get(4), false));
        assertThrows(IllegalArgumentException.class, () -> new TagProfile("bad", 200, 101, 270));
    }
}
