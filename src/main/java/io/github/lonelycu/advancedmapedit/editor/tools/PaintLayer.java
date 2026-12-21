package io.github.lonelycu.advancedmapedit.editor.tools;

import mindustry.content.Blocks;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OreBlock;
import mindustry.world.meta.BuildVisibility;

import java.util.Objects;

public enum PaintLayer {
    all, floor, overlay, blocks, wall, building, team;

    public static PaintLayer of(Block block) {
        if (block.isOverlay()) return overlay;
        if (block.isFloor()) return floor;
        return block.hasBuilding() ? building : wall;
    }

    public static PaintLayer surface(Tile tile) {
        if (tile.block() != Blocks.air && all.accepts(tile.block())) return of(tile.block());
        if (tile.overlay() != Blocks.air) return overlay;
        return floor;
    }

    public Block read(Tile tile) {
        return switch (this) {
            case all -> surface(tile).read(tile);
            case floor -> tile.floor();
            case overlay -> tile.overlay();
            case blocks, wall, building, team -> tile.block();
        };
    }

    public boolean canErase() {
        return this != floor && this != team;
    }

    public static boolean removableCover(Tile tile) {
        return tile.overlay() != Blocks.air && overlay.editable(tile);
    }

    public static boolean isOverlayFloor(Block block) {
        return block != Blocks.air && block.isFloor() && !block.isOverlay()
            && !block.asFloor().isLiquid && block.asFloor().supportsBeingOverlaid;
    }

    public boolean accepts(Block block) {
        if (block == Blocks.air || !block.isVanilla() || !block.inEditor
            || block.buildVisibility == BuildVisibility.debugOnly) return false;
        if (this == blocks) return !block.isFloor();
        if (this == overlay) return block.isOverlay() || isOverlayFloor(block);
        return this == all || of(block) == this;
    }

    public boolean editable(Tile tile) {
        if (this == all) return true;
        if (this == team) return tile.build != null && tile.block().forceTeam == null && building.accepts(tile.block());
        Block current = read(tile);
        return current == Blocks.air ? canErase() : accepts(current);
    }

    public boolean canPlace(Tile tile, Block block) {
        if (this == all || this == blocks || this == team || !editable(tile)) return false;
        if (block == Blocks.air) return canErase();
        if (!accepts(block)) return false;
        return this != overlay || canCover(tile.floor(), tile.block(), block);
    }

    public static boolean canCover(Floor base, Block wall, Block cover) {
        if (cover.asFloor().wallOre && !wall.solid) return false;
        if (base.hasSurface() || !cover.asFloor().needsSurface) return true;
        return base.isLiquid && base.supportsOverlay && (isOverlayFloor(cover) || cover instanceof OreBlock);
    }

    public boolean matches(Tile seed, Tile tile) {
        return switch (this) {
            case all -> floor.matches(seed, tile) && overlay.matches(seed, tile)
                && building.matches(seed, tile);
            case team -> editable(tile) && tile.team() == seed.team();
            case blocks, building -> seed.block() == tile.block() && seed.team() == tile.team()
                && (!seed.block().rotate || seed.build == null || (tile.build != null && seed.build.rotation == tile.build.rotation))
                && sameConfig(seed.block(), seed, tile);
            default -> read(seed) == read(tile) && sameConfig(read(seed), seed, tile);
        };
    }

    private static boolean sameConfig(Block block, Tile seed, Tile tile) {
        return !block.saveData || Objects.equals(block.getConfig(seed), block.getConfig(tile));
    }
}
