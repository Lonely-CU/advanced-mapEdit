package io.github.lonelycu.advancedmapedit.editor.selection;

import io.github.lonelycu.advancedmapedit.editor.operations.BuildingBrush;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.content.Blocks;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.CharOverlayData;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.blocks.environment.CharacterOverlay;
import mindustry.world.blocks.environment.Floor;

import java.util.BitSet;

public final class TileStamp {
    public enum Transform { rotate, flipX, flipY }
    public record Copy(TileStamp stamp, boolean protectedBuilding) { }

    public interface Visitor {
        void accept(Tile tile, PaintLayer layer, Block block, int data);
    }

    public final int width, height;
    public final PaintLayer layer;
    private final Part[] parts;

    private TileStamp(PaintLayer layer, int width, int height) {
        this.layer = layer;
        this.width = width;
        this.height = height;
        PaintLayer[] targets = switch (layer) {
            case all -> new PaintLayer[]{PaintLayer.floor, PaintLayer.wall, PaintLayer.building, PaintLayer.overlay};
            case blocks -> new PaintLayer[]{PaintLayer.wall, PaintLayer.building};
            default -> new PaintLayer[]{layer};
        };
        parts = new Part[targets.length];
        for (int index = 0; index < targets.length; index++) parts[index] = new Part(targets[index], width * height);
    }

    public static Copy copy(Tiles tiles, PaintLayer layer, BitSet selection) {
        int left = tiles.width, bottom = tiles.height, right = -1, top = -1;
        for (int index = selection.nextSetBit(0); index >= 0; index = selection.nextSetBit(index + 1)) {
            Tile tile = tiles.geti(index);
            if (!layer.editable(tile)) continue;
            left = Math.min(left, tile.x);
            right = Math.max(right, tile.x);
            bottom = Math.min(bottom, tile.y);
            top = Math.max(top, tile.y);
        }
        if (right < left) return new Copy(null, false);
        TileStamp stamp = new TileStamp(layer, right - left + 1, top - bottom + 1);
        boolean copied = false, protectedBuilding = false;
        for (int index = selection.nextSetBit(0); index >= 0; index = selection.nextSetBit(index + 1)) {
            Tile tile = tiles.geti(index);
            if (!layer.editable(tile)) continue;
            int local = (tile.y - bottom) * stamp.width + tile.x - left;
            for (Part part : stamp.parts) {
                if (!part.layer.editable(tile)) continue;
                Block block = part.layer.read(tile);
                if (block == Blocks.air && (stamp.parts.length > 1 || layer == PaintLayer.building)) continue;
                if (part.layer == PaintLayer.building) {
                    if (!tile.isCenter() || !BuildingBrush.inside(tiles, tile, block, selection)) continue;
                    if (BuildingBrush.hasConfiguration(tile)) {
                        protectedBuilding = true;
                        continue;
                    }
                    part.data[local] = tile.build.team.id | (tile.build.rotation << 8);
                } else if (part.layer == PaintLayer.team) {
                    part.data[local] = tile.team().id;
                } else if (block.getConfig(tile) instanceof Number config) {
                    part.data[local] = config.intValue();
                }
                part.blocks[local] = block;
                if (block != Blocks.air) copied = true;
            }
        }
        return new Copy(copied ? stamp : null, protectedBuilding);
    }

    public TileStamp transform(Transform action) {
        boolean rotate = action == Transform.rotate;
        TileStamp result = new TileStamp(layer, rotate ? height : width, rotate ? width : height);
        BuildPlan plan = new BuildPlan();
        for (int partIndex = 0; partIndex < parts.length; partIndex++) {
            Part part = parts[partIndex], output = result.parts[partIndex];
            for (int index = 0; index < part.blocks.length; index++) {
                Block block = part.blocks[index];
                if (block == null) continue;
                int column = index % width, row = index / width;
                int shift = part.layer == PaintLayer.building && block.size % 2 == 0 ? 1 : 0;
                int target = switch (action) {
                    case rotate -> (width - 1 - column - shift) * height + row;
                    case flipX -> row * width + width - 1 - column - shift;
                    case flipY -> (height - 1 - row - shift) * width + column;
                };
                int data = part.data[index];
                if (part.layer == PaintLayer.building && block.rotate) {
                    plan.set(0, 0, data >>> 8, block);
                    if (rotate) plan.rotation = (plan.rotation + 3) % 4;
                    else block.flipRotation(plan, action == Transform.flipX);
                    data = (data & 255) | (plan.rotation << 8);
                } else if (rotate && block instanceof CharacterOverlay) {
                    data = CharOverlayData.rotation((byte)data, (byte)((CharOverlayData.rotation((byte)data) + 3) % 4));
                }
                output.blocks[target] = block;
                output.data[target] = data;
            }
        }
        return result;
    }

    public boolean visit(Tiles tiles, int left, int bottom, Visitor visitor) {
        boolean protectedBuilding = false;
        for (Part part : parts) {
            part.visible.clear();
            for (int row = Math.max(0, -bottom); row < Math.min(height, tiles.height - bottom); row++) {
                for (int column = Math.max(0, -left); column < Math.min(width, tiles.width - left); column++) {
                    int index = row * width + column;
                    Block block = part.blocks[index];
                    if (block == null) continue;
                    Tile tile = tiles.getn(left + column, bottom + row);
                    if (part.layer == PaintLayer.building) {
                        if (!BuildingBrush.fits(tiles, tile, block, null, null)) continue;
                        if (BuildingBrush.wouldLoseConfiguration(tile, block, part.data[index] >>> 8)) {
                            protectedBuilding = true;
                            continue;
                        }
                    } else if (part.layer == PaintLayer.team) {
                        if (!tile.isCenter() || !part.layer.editable(tile) || !coversTeam(part, column, row, tile.block())) continue;
                    } else if (layer == PaintLayer.all && part.layer == PaintLayer.overlay) {
                        if (!PaintLayer.overlay.editable(tile)) continue;
                        Floor base = parts[0].visible.get(index) ? parts[0].blocks[index].asFloor() : tile.floor();
                        Block wall = parts[1].visible.get(index) ? parts[1].blocks[index] : tile.block();
                        if (!PaintLayer.canCover(base, wall, block)) continue;
                    } else if (!part.layer.canPlace(tile, block)) continue;
                    part.visible.set(index);
                    visitor.accept(tile, part.layer, block, part.data[index]);
                }
            }
        }
        return protectedBuilding;
    }

    private boolean coversTeam(Part part, int column, int row, Block block) {
        int team = part.data[row * width + column];
        int left = column + block.sizeOffset, bottom = row + block.sizeOffset;
        if (left < 0 || bottom < 0 || left + block.size > width || bottom + block.size > height) return false;
        for (int tileY = bottom; tileY < bottom + block.size; tileY++) {
            for (int tileX = left; tileX < left + block.size; tileX++) {
                int index = tileY * width + tileX;
                if (part.blocks[index] == null || part.data[index] != team) return false;
            }
        }
        return true;
    }

    public boolean preview(Tiles tiles, BitSet mask, BitSet centers, int left, int bottom) {
        centers.clear();
        return visit(tiles, left, bottom, (tile, target, block, data) -> {
            if (target == PaintLayer.building) {
                centers.set(tile.array());
                BuildingBrush.mark(mask, tiles.width, tile, block);
            } else if (target == PaintLayer.team) {
                BuildingBrush.mark(mask, tiles.width, tile, tile.block());
            } else mask.set(tile.array());
        });
    }

    private Part visiblePart(int index) {
        for (Part part : parts) {
            if ((part.layer == PaintLayer.building || part.layer == PaintLayer.wall) && part.visible.get(index)) return part;
        }
        for (int partIndex = parts.length - 1; partIndex >= 0; partIndex--) {
            if (parts[partIndex].visible.get(index)) return parts[partIndex];
        }
        return null;
    }

    public Block blockAt(int index) {
        Part part = visiblePart(index);
        return part == null || layer == PaintLayer.team ? Blocks.air : part.blocks[index];
    }

    public int configAt(int index) {
        if (layer == PaintLayer.team) return parts[0].data[index];
        Part part = visiblePart(index);
        return part == null ? 0 : part.data[index];
    }

    private static final class Part {
        final PaintLayer layer;
        final Block[] blocks;
        final int[] data;
        final BitSet visible = new BitSet();

        Part(PaintLayer layer, int size) {
            this.layer = layer;
            blocks = new Block[size];
            data = new int[size];
        }
    }
}
