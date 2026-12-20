package io.github.lonelycu.advancedmapedit.editor.selection;

import arc.func.Boolf;
import arc.func.Intc2;
import arc.math.Mathf;
import arc.math.geom.Bresenham2;
import arc.struct.IntSeq;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.world.Block;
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

    public void buildingShape(int startX, int startY, int endX, int endY, Block block,
                              boolean oval, boolean filled, Intc2 paint) {
        int first = -block.sizeOffset;
        int maxX = width - block.size + first, maxY = height - block.size + first;
        if (maxX < first || maxY < first) return;
        if (Math.max(startX, endX) < first || Math.min(startX, endX) > maxX) return;
        if (Math.max(startY, endY) < first || Math.min(startY, endY) > maxY) return;

        // Rasterize in whole footprints, anchored to the first center in the drag direction.
        int x = Mathf.clamp(startX, first, maxX), y = Mathf.clamp(startY, first, maxY);
        int columns = (Mathf.clamp(endX, first, maxX) - x) / block.size;
        int rows = (Mathf.clamp(endY, first, maxY) - y) / block.size;
        if (Math.abs(endX - startX) == Math.abs(endY - startY)) {
            int side = Math.min(Math.abs(columns), Math.abs(rows));
            columns = Integer.signum(columns) * side;
            rows = Integer.signum(rows) * side;
        }
        Intc2 center = (column, row) -> paint.get(x + column * block.size, y + row * block.size);
        if (oval) ellipse(0, 0, columns, rows, filled, center);
        else rectangle(0, 0, columns, rows, filled, center);
    }

    public void brush(int centerX, int centerY, int radius, boolean square, boolean mirrorX, boolean mirrorY, Block footprint) {
        int size = footprint == null ? 1 : footprint.size;
        int offset = footprint == null ? 0 : footprint.sizeOffset;
        for (int row = -radius; row <= radius; row++) {
            int extent = brushExtent(radius, row, square) * size;
            int left = Math.max(0, centerX + offset - extent);
            int right = Math.min(width, centerX + offset + extent + size);
            if (left >= right) continue;
            int bottom = centerY + offset + row * size;
            for (int y = Math.max(0, bottom); y < Math.min(height, bottom + size); y++) {
                span(left, right, y, mirrorX);
                if (mirrorY) span(left, right, height - 1 - y, mirrorX);
            }
        }
    }

    private int brushExtent(int radius, int row, boolean square) {
        return square ? radius : (int)Math.sqrt(radius * (radius + 1) - row * row);
    }

    public void buildingBrush(int centerX, int centerY, int radius, boolean square, boolean mirrorX, boolean mirrorY,
                              int size, Intc2 visit) {
        int offset = size % 2 == 0 ? 1 : 0;
        for (int row = -radius; row <= radius; row++) {
            int extent = brushExtent(radius, row, square);
            int y = centerY + row * size;
            int otherY = height - 1 - offset - y;
            for (int column = -extent; column <= extent; column++) {
                int x = centerX + column * size;
                int otherX = width - 1 - offset - x;
                visit.get(x, y);
                if (mirrorX) visit.get(otherX, y);
                if (mirrorY) visit.get(x, otherY);
                if (mirrorX && mirrorY) visit.get(otherX, otherY);
            }
        }
    }

    private void span(int left, int right, int row, boolean mirror) {
        bits.set(row * width + left, row * width + right);
        if (mirror) bits.set((row + 1) * width - right, (row + 1) * width - left);
    }

    public void matching(Tiles tiles, PaintLayer layer, int seed, boolean global, BitSet limit, Boolf<Tile> eligible) {
        bits.clear();
        Tile origin = tiles.geti(seed);
        if (!layer.editable(origin) || (limit != null && !limit.get(seed)) || !eligible.get(origin)) return;
        if (global) {
            for (int position = 0; position < width * height; position++) {
                if (limit != null && !limit.get(position)) continue;
                Tile tile = tiles.geti(position);
                if (layer.matches(origin, tile) && eligible.get(tile)) bits.set(position);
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
            if (!layer.matches(origin, tile) || !eligible.get(tile)) continue;
            bits.set(position);
            if (tile.x > 0) pending.add(position - 1);
            if (tile.x + 1 < width) pending.add(position + 1);
            if (tile.y > 0) pending.add(position - width);
            if (tile.y + 1 < height) pending.add(position + width);
        }
    }
}
