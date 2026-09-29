package com.pos.mobile;

import org.openqa.selenium.Dimension;
import org.openqa.selenium.Point;
import org.openqa.selenium.Rectangle;

/**
 * Compatibility fallback for the existing iPad split checkout layout.
 * These fractions preserve the proven targets; they are NOT universal iPadOS locators.
 * Replace with verified app accessibility IDs when the app exposes these controls.
 */
public final class IpadCheckoutLayout {
    private static final double PANEL_WIDTH = 0.61;
    private static final double FIRST_TILE_X = 0.325;

    private IpadCheckoutLayout() { }

    public static Point cashTile(Rectangle panel, Dimension window) {
        int width = Math.min(panel.getWidth(), panelWidth(window));
        return new Point(panel.getX() + (int) (width * FIRST_TILE_X),
                panel.getY() + (int) (panel.getHeight() * 0.46));
    }

    public static Point exactTotal(Dimension window) {
        return new Point((int) (panelWidth(window) * FIRST_TILE_X), (int) (window.getHeight() * 0.35));
    }

    public static Point done(Dimension window) {
        return new Point(panelWidth(window) / 2, (int) (window.getHeight() * 0.94));
    }

    public static Point cartHeader(Dimension window) {
        return new Point((int) (window.getWidth() * 0.80), Math.max(1, (int) (window.getHeight() * 0.10)));
    }

    private static int panelWidth(Dimension window) { return (int) (window.getWidth() * PANEL_WIDTH); }
}
