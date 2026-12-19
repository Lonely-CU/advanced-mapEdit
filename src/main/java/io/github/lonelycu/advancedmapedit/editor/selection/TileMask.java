package io.github.lonelycu.advancedmapedit.editor.selection;

import arc.func.Intc2;
import arc.math.geom.Bresenham2;
import arc.struct.IntSeq;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.world.Tile;
import mindustry.world.Tiles;

import java.util.BitSet;

public final class TileMask {
    public final int width, height;
    public final BitSet bits;

    public TileMask(int width, int height) {
        this.width = width;
        this.height = height;
        bits = new BitSet(width * height);
    }

    public void rectangle(int startX, int startY, int endX, int endY, boolean filled, Intc2 paint) {
        int left = Math.min(startX, endX), right = Math.max(startX, endX);
        int bottom = Math.min(startY, endY), top = Math.max(startY, endY);
        for (int row = bottom; row <= top; row++) {
            if (filled || row == bottom || row == top) {
                for (int column = left; column <= right; column++) paint.get(column, row);
            } else {
                paint.get(left, row);
                paint.get(right, row);
            }
        }
    }

    public void ellipse(int startX, int startY, int endX, int endY, boolean filled, Intc2 paint) {
        if (startX == endX || startY == endY) {
            Bresenham2.line(startX, startY, endX, endY, paint);
            return;
        }
        int left = Math.min(startX, endX), right = Math.max(startX, endX);
        int bottom = Math.min(startY, endY), top = Math.max(startY, endY);
        for (int row = bottom; row <= top; row++) {
            int inset = ellipseInset(row - bottom, top - bottom, right - left);
            if (filled) {
                for (int column = left + inset; column <= right - inset; column++) paint.get(column, row);
            } else {
                paint.get(left + inset, row);
                paint.get(right - inset, row);
            }
        }
        for (int column = left; column <= right; column++) {
            int inset = ellipseInset(column - left, right - left, top - bottom);
            paint.get(column, bottom + inset);
            paint.get(column, top - inset);
        }
    }

    private int ellipseInset(int position, int span, int crossSpan) {
        double distance = (2.0 * position - span) / span;
        return Math.min(crossSpan / 2, (int)Math.round(crossSpan * 0.5 * (1 - Math.sqrt(1 - distance * distance))));
    }

    public void brush(int centerX, int centerY, int radius, boolean square, boolean mirrorX, boolean mirrorY, int offset) {
        for (int row = -radius; row <= radius; row++) {
            int extent = square ? radius : (int)Math.sqrt(radius * (radius + 1) - row * row);
            span(centerX, centerY + row, extent, mirrorX, offset);
            if (mirrorY) span(centerX, height - 1 - offset - centerY - row, extent, mirrorX, offset);
        }
    }

    private void span(int center, int row, int extent, boolean mirror, int offset) {
        if (row < 0 || row >= height) return;
        int left = Math.max(0, center - extent), right = Math.min(width, center + extent + 1);
        if (left >= right) return;
        bits.set(row * width + left, row * width + right);
        if (mirror) bits.set(row * width + Math.max(0, width - right - offset), (row + 1) * width - left - offset);
    }

    public void matching(Tiles tiles, PaintLayer layer, int seed, boolean global, BitSet limit) {
        bits.clear();
        Tile origin = tiles.geti(seed);
        if (!layer.editable(origin) || (limit != null && !limit.get(seed))) return;
        if (global) {
            for (int position = 0; position < width * height; position++) {
                if (limit != null && !limit.get(position)) continue;
                Tile tile = tiles.geti(position);
                if (layer.matches(origin, tile)) bits.set(position);
            }
            return;
        }
        IntSeq pending = new IntSeq();
        pending.add(seed);
        BitSet visited = new BitSet(width * height);
        while (!pending.isEmpty()) {
            int position = pending.pop();
            if (visited.get(position) || (limit != null && !limit.get(position))) continue;
            visited.set(position);
            Tile tile = tiles.geti(position);
            if (!layer.matches(origin, tile)) continue;
            bits.set(position);
            if (tile.x > 0) pending.add(position - 1);
            if (tile.x + 1 < width) pending.add(position + 1);
            if (tile.y > 0) pending.add(position - width);
            if (tile.y + 1 < height) pending.add(position + width);
        }
    }
}
