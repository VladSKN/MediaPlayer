package org.mediaplayer.view;

import org.junit.jupiter.api.Test;

import javax.swing.Icon;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerIconsTest {
    @Test
    void everyIconPaintsVisiblePixels() {
        List<Icon> icons = List.of(
                PlayerIcons.play(24, Color.BLACK),
                PlayerIcons.pause(24, Color.BLACK),
                PlayerIcons.stop(24, Color.BLACK),
                PlayerIcons.previous(24, Color.BLACK),
                PlayerIcons.next(24, Color.BLACK),
                PlayerIcons.volume(24, Color.BLACK),
                PlayerIcons.folder(24, Color.BLACK),
                PlayerIcons.plus(24, Color.BLACK),
                PlayerIcons.repeat(24, Color.BLACK),
                PlayerIcons.shuffle(24, Color.BLACK));

        for (Icon icon : icons) {
            BufferedImage image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            icon.paintIcon(null, graphics, 0, 0);
            graphics.dispose();

            int painted = 0;
            for (int x = 0; x < 24; x++) {
                for (int y = 0; y < 24; y++) {
                    if ((image.getRGB(x, y) >>> 24) > 0) {
                        painted++;
                    }
                }
            }
            assertTrue(painted > 20, "icon left the image blank");
        }
    }

    @Test
    void reportsRequestedIconSize() {
        Icon icon = PlayerIcons.play(26, Color.BLACK);

        assertEquals(26, icon.getIconWidth());
        assertEquals(26, icon.getIconHeight());
    }

    @Test
    void appImageHasTransparentCornersAndOpaqueCentre() {
        BufferedImage image = PlayerIcons.appImage(64);

        assertEquals(0, image.getRGB(0, 0) >>> 24);
        assertEquals(255, image.getRGB(32, 32) >>> 24);
    }
}
