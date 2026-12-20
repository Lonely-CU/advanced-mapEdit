package io.github.lonelycu.advancedmapedit.editor.operations;

import arc.math.geom.Point2;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.content.Blocks;
import mindustry.graphics.Pal;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.blocks.logic.LogicBlock.LogicBuild;
import mindustry.world.blocks.logic.SwitchBlock;
import mindustry.world.blocks.power.LightBlock;

import java.util.BitSet;

public final class BuildingBrush {
    public final BitSet centers = new BitSet();
    public final BitSet area = new BitSet();

    public void clear() {
        centers.clear();
        area.clear();
    }

    public boolean canReserve(Tiles tiles, Tile center, BitSet limit, Block material) {
        return center != null && !area.get(center.array()) && fits(tiles, center, material, limit, area);
    }

    public void reserve(Tiles tiles, Tile center, Block material) {
        centers.set(center.array());
        mark(area, tiles.width, center, material);
    }

    public void plan(Tiles tiles, BitSet candidates, BitSet limit, Block material) {
        clear();
        for (int index = candidates.nextSetBit(0); index >= 0; index = candidates.nextSetBit(index + 1)) {
            Tile tile = tiles.geti(index);
            if (material == Blocks.air) {
                if (area.get(index) || tile.build == null || !PaintLayer.building.accepts(tile.block())) continue;
                Tile center = tile.build.tile;
                if (!inside(tiles, center, center.block(), limit)) continue;
                reserve(tiles, center, center.block());
            } else if (canReserve(tiles, tile, limit, material)) {
                reserve(tiles, tile, material);
            }
        }
    }

    public static boolean fits(Tiles tiles, Tile center, Block block, BitSet limit, BitSet reserved) {
        if (!inside(tiles, center, block, limit)) return false;
        if (!center.isCenter() || !PaintLayer.building.editable(center)) return false;
        if (center.build != null && center.block().size != block.size) return false;
        int left = center.x + block.sizeOffset;
        int bottom = center.y + block.sizeOffset;
        for (int row = bottom; row < bottom + block.size; row++) {
            for (int column = left; column < left + block.size; column++) {
                Tile part = tiles.getn(column, row);
                if (reserved != null && reserved.get(part.array())) return false;
                if (part.block() != Blocks.air && (center.build == null || part.build != center.build)) return false;
            }
        }
        return true;
    }

    public static boolean inside(Tiles tiles, Tile center, Block block, BitSet limit) {
        int left = center.x + block.sizeOffset;
        int bottom = center.y + block.sizeOffset;
        if (left < 0 || bottom < 0 || left + block.size > tiles.width || bottom + block.size > tiles.height) return false;
        if (limit != null) {
            for (int row = bottom; row < bottom + block.size; row++) {
                int start = row * tiles.width + left;
                if (limit.nextClearBit(start) < start + block.size) return false;
            }
        }
        return true;
    }

    public static void mark(BitSet mask, int width, Tile center, Block block) {
        mark(mask, width, center, block, true);
    }

    private static void mark(BitSet mask, int width, Tile center, Block block, boolean value) {
        int start = (center.y + block.sizeOffset) * width + center.x + block.sizeOffset;
        for (int row = 0; row < block.size; row++, start += width) mask.set(start, start + block.size, value);
    }

    public boolean hideProtected(Tiles tiles, Block block, int rotation) {
        boolean skipped = false;
        for (int index = centers.nextSetBit(0); index >= 0; index = centers.nextSetBit(index + 1)) {
            Tile tile = tiles.geti(index);
            if (!wouldLoseConfiguration(tile, block, rotation)) continue;
            skipped = true;
            centers.clear(index);
            mark(area, tiles.width, tile, tile.block(), false);
        }
        return skipped;
    }

    public static boolean wouldLoseConfiguration(Tile tile, Block block, int rotation) {
        return tile.build != null && (tile.block() != block || (block.rotate && tile.build.rotation != rotation))
            && hasConfiguration(tile);
    }

    public static boolean hasConfiguration(Tile tile) {
        if (tile.build == null) return false;
        if (tile.build instanceof LogicBuild logic) return !logic.code.isEmpty() || !logic.links.isEmpty();
        Object config = tile.build.config();
        if (config instanceof String text) return !text.isEmpty();
        if (config instanceof Point2 point) return point.x + tile.x != -1 || point.y + tile.y != -1;
        if (config instanceof Point2[] links) return links.length > 0;
        if (config instanceof Boolean enabled) return enabled != (tile.block() instanceof SwitchBlock);
        if (config instanceof Integer color && tile.block() instanceof LightBlock) return color != Pal.accent.rgba();
        if (config instanceof byte[] pixels) {
            for (byte pixel : pixels) if (pixel != 0) return true;
            return false;
        }
        return config != null;
    }
}
