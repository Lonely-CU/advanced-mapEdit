package io.github.lonelycu.advancedmapedit.editor.tools;

public enum PixelTool {
    pencil, eraser, line, rectangle, ellipse, fill, replace, pick, select, wand, pan, paste;

    public boolean isBrush() {
        return this == pencil || this == line || this == rectangle || this == ellipse;
    }
}
