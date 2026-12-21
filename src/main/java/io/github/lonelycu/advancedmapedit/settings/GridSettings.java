package io.github.lonelycu.advancedmapedit.settings;

import arc.Core;
import arc.math.Mathf;

/** Local editor preferences. Layout distances use tiles, stroke widths use screen pixels. */
public final class GridSettings {
    public static final int maxSpacing = 1024;

    public enum Preset { full, guides, custom }

    public Preset preset = Preset.full;
    public int spacingX = 8, spacingY = 8;
    public boolean cells = true, center = true, quarters, diagonals;
    public Stroke cellStyle = new Stroke();
    public Stroke guideStyle = new Stroke(0xffd37fff, 75, 2f, 0x00000099);

    public static final class Stroke {
        public int color = 0x000000ff, opacity = 32;
        public float width = 1f, outline;
        public int outlineColor = 0xffffff80;

        public Stroke() { }

        private Stroke(int color, int opacity, float width, int outlineColor) {
            this.color = color;
            this.opacity = opacity;
            this.width = width;
            this.outlineColor = outlineColor;
        }

        private void validate() {
            opacity = Mathf.clamp(opacity, 1, 100);
            width = Float.isFinite(width) ? Mathf.clamp(width, 1f, 5f) : 1f;
            outline = Float.isFinite(outline) ? Mathf.clamp(outline, 0f, 3f) : 0f;
        }
    }

    public boolean showCells() {
        return preset != Preset.custom || cells;
    }

    public int stepX() {
        return preset == Preset.custom ? spacingX : 1;
    }

    public int stepY() {
        return preset == Preset.custom ? spacingY : 1;
    }

    public boolean showGuides() {
        return preset == Preset.guides || (preset == Preset.custom && (center || quarters || diagonals));
    }

    public static GridSettings load(String prefix) {
        GridSettings settings = Core.settings.getJson(prefix + "grid-settings", GridSettings.class, GridSettings::new);
        if (settings == null || settings.preset == null || settings.cellStyle == null || settings.guideStyle == null) {
            return new GridSettings();
        }
        settings.spacingX = Mathf.clamp(settings.spacingX, 1, maxSpacing);
        settings.spacingY = Mathf.clamp(settings.spacingY, 1, maxSpacing);
        if (!settings.showCells() && !settings.showGuides()) settings.cells = true;
        settings.cellStyle.validate();
        settings.guideStyle.validate();
        return settings;
    }

    public void save(String prefix) {
        Core.settings.putJson(prefix + "grid-settings", this);
    }
}
