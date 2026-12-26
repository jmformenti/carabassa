package org.atypical.carabassa.storage.fs.component;

import org.atypical.carabassa.core.model.StoredItemThumbnail;
import org.atypical.carabassa.core.model.enums.ItemType;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** What is shown for the photos and videos that have no thumbnail. It has no text, because the server may have no fonts. */
final class GenericThumbnail {

    private static final int WIDTH = 200;
    private static final int HEIGHT = 150;

    private GenericThumbnail() {
    }

    static byte[] of(ItemType type) throws IOException {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(new Color(0xE0E0E0));
        graphics.fillRect(0, 0, WIDTH, HEIGHT);
        graphics.setColor(new Color(0x9E9E9E));
        if (type == ItemType.VIDEO) {
            // the triangle of the play button
            graphics.fill(new Polygon(new int[] { 80, 80, 130 }, new int[] { 45, 105, 75 }, 3));
        } else {
            // the sun and two mountains
            graphics.fillOval(62, 40, 18, 18);
            graphics.fill(new Polygon(new int[] { 45, 80, 100, 122, 155 }, new int[] { 110, 70, 92, 55, 110 }, 5));
        }
        graphics.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, StoredItemThumbnail.THUMBNAIL_FORMAT, out);
        return out.toByteArray();
    }

}
