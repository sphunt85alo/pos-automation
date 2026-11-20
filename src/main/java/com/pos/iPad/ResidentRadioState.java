package com.pos.mobile;

import org.openqa.selenium.Dimension;
import org.openqa.selenium.Rectangle;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Visual fallback for the observed Local Resident button, whose radio icon is at its left edge. */
public final class ResidentRadioState {
    private ResidentRadioState() { }

    public static boolean selected(byte[] screenshot, Rectangle button, Dimension viewport) {
        try {
            var image = ImageIO.read(new ByteArrayInputStream(screenshot));
            if (image == null || viewport.width <= 0 || viewport.height <= 0
                    || button.height < 8 || button.width < button.height * 2)
                throw new IllegalStateException("Local Resident radio geometry is not readable");
            double sx = (double) image.getWidth() / viewport.width;
            double sy = (double) image.getHeight() / viewport.height;
            int left = (int) Math.round((button.x + button.height * .25) * sx);
            int right = (int) Math.round((button.x + button.height * .75) * sx);
            int top = (int) Math.round((button.y + button.height * .25) * sy);
            int bottom = (int) Math.round((button.y + button.height * .75) * sy);
            if (left < 0 || top < 0 || right > image.getWidth() || bottom > image.getHeight()
                    || left >= right || top >= bottom)
                throw new IllegalStateException("Local Resident radio is outside the captured viewport");
            int dark = 0;
            for (int y = top; y < bottom; y++) for (int x = left; x < right; x++) {
                int rgb = image.getRGB(x, y);
                if (((rgb >> 16) & 255) < 128 && ((rgb >> 8) & 255) < 128 && (rgb & 255) < 128) dark++;
            }
            double fraction = (double) dark / ((right - left) * (bottom - top));
            // Saved device captures: unchecked .083, checked .845. Reject ambiguous images.
            if (fraction >= .6) return true;
            if (fraction <= .2) return false;
            throw new IllegalStateException("Local Resident radio selection is visually ambiguous");
        } catch (IOException error) {
            throw new IllegalStateException("Unable to decode Local Resident screenshot", error);
        }
    }
}
