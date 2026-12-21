package io.github.lonelycu.advancedmapedit.editor.operations;

import io.github.lonelycu.advancedmapedit.editor.selection.TileStamp;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.editor.EditorTile;
import mindustry.editor.MapEditor;
import mindustry.game.Team;
import mindustry.gen.CharOverlayData;
import mindustry.gen.TileOp;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.CharacterOverlay;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.OreBlock;

import java.util.BitSet;
import java.util.Objects;

public final class PixelEdits {
    private static final int rotationOp = 2;
    private static final int overlayOp = 4;
    private final MapEditor editor = Vars.editor;
    private boolean protectedBuilding;

    public static boolean ready() {
        return Vars.ui.editor.isShown() && Vars.state.isMenu() && !Vars.net.active()
            && !Vars.editor.isLoading() && !Vars.world.isGenerating()
            && Vars.editor.width() > 0 && Vars.editor.height() > 0
            && Vars.editor.tiles().geti(0) instanceof EditorTile;
    }

    public boolean paint(BitSet mask, PaintLayer layer, Block material, BitSet limit) {
        if (mask.isEmpty() || !ready()) return false;
        return apply(() -> {
            for (int index = mask.nextSetBit(0); index >= 0; index = mask.nextSetBit(index + 1)) {
                Tile tile = editor.tiles().geti(index);
                if (layer == PaintLayer.team) {
                    recolor(tile, editor.drawTeam);
                } else if (material == Blocks.air) {
                    erase(tile, layer, limit);
                } else if (layer == PaintLayer.building) {
                    placeBuilding(tile, material, editor.drawTeam, editor.rotation);
                } else if (layer.canPlace(tile, material)) {
                    draw(tile, layer, material);
                }
            }
        });
    }

    public boolean paste(TileStamp stamp, int left, int bottom) {
        if (!ready()) return false;
        return apply(() -> protectedBuilding = stamp.visit(editor.tiles(), left, bottom, this::pasteTile));
    }

    private boolean apply(Runnable operation) {
        Block previous = editor.drawBlock;
        float brush = editor.brushSize;
        int rotation = editor.rotation;
        Team team = editor.drawTeam;
        editor.flushOp();
        protectedBuilding = false;
        try {
            editor.brushSize = 1f;
            operation.run();
        } finally {
            editor.drawBlock = previous;
            editor.brushSize = brush;
            editor.rotation = rotation;
            editor.drawTeam = team;
            if (editor.ops() > 0) {
                Vars.ui.editor.resetSaved();
                editor.flushOp();
            }
        }
        return protectedBuilding;
    }

    private void pasteTile(Tile tile, PaintLayer layer, Block block, int data) {
        if (layer == PaintLayer.building) {
            placeBuilding(tile, block, Team.get(data & 255), data >>> 8);
        } else if (layer == PaintLayer.team) {
            recolor(tile, Team.get(data));
        } else {
            Object originalConfig = block.lastConfig;
            try {
                if (block.saveConfig) block.lastConfig = data;
                if (block instanceof CharacterOverlay) editor.rotation = CharOverlayData.rotation((byte)data);
                draw(tile, layer, block);
            } finally {
                block.lastConfig = originalConfig;
            }
        }
    }

    private void erase(Tile tile, PaintLayer layer, BitSet limit) {
        if (!layer.canErase()) return;
        if (layer == PaintLayer.all || layer == PaintLayer.blocks) {
            if (layer == PaintLayer.all && PaintLayer.removableCover(tile)) tile.clearOverlay();
            layer = tile.build == null ? PaintLayer.wall : PaintLayer.building;
        }
        if (layer == PaintLayer.building) {
            if (tile.build == null || !layer.editable(tile)) return;
            Tile center = tile.build.tile;
            if (!BuildingBrush.inside(editor.tiles(), center, center.block(), limit)) return;
            if (BuildingBrush.hasConfiguration(center)) protectedBuilding = true;
            else center.remove();
        } else if (layer.canPlace(tile, Blocks.air)) {
            draw(tile, layer, Blocks.air);
        }
    }

    private void recolor(Tile tile, Team team) {
        if (PaintLayer.team.editable(tile) && tile.team() != team) {
            tile.build.tile.setTeam(team);
        }
    }

    private void placeBuilding(Tile tile, Block block, Team team, int rotation) {
        if (!PaintLayer.building.accepts(block) || !BuildingBrush.fits(editor.tiles(), tile, block, null, null)) return;
        if (tile.block() == block && (!block.rotate || tile.build.rotation == rotation)) {
            recolor(tile, team);
            return;
        }
        if (BuildingBrush.hasConfiguration(tile)) {
            protectedBuilding = true;
            return;
        }
        if (tile.build != null) tile.remove();
        editor.drawBlock = block;
        editor.drawTeam = block.forceTeam == null ? team : block.forceTeam;
        editor.rotation = block.rotate ? rotation : 0;
        editor.drawBlocks(tile.x, tile.y);
        if (block.rotate && editor.rotation != 0) {
            editor.addTileOp(TileOp.get(tile.x, tile.y, rotationOp, editor.rotation));
        }
    }

    private void draw(Tile tile, PaintLayer layer, Block block) {
        if (layer.read(tile) == block) {
            if (!block.saveConfig) return;
            if (block == Blocks.coloredFloor && Objects.equals(block.lastConfig, block.getConfig(tile))) return;
        }
        if (layer == PaintLayer.overlay) {
            if (block == Blocks.air) {
                tile.clearOverlay();
                return;
            }
            if (block instanceof OreBlock && tile.floor().isLiquid) {
                // EditorTile rejects submerged ore during drawing. Use DrawOperation's overlay replay path.
                editor.addTileOp(TileOp.get(tile.x, tile.y, overlayOp, tile.overlayID()));
                editor.load(() -> tile.setOverlay(block));
                Vars.world.floorChanges++;
                return;
            }
        }
        Floor previous = tile.overlay();
        editor.drawBlock = block;
        editor.drawBlocks(tile.x, tile.y, false, layer == PaintLayer.overlay, target -> true);
        // MapEditor clears ordinary overlay floors when changing the base to dry land.
        if (layer == PaintLayer.floor && tile.overlay() != previous && PaintLayer.canCover(tile.floor(), tile.block(), previous)) {
            tile.setOverlay(previous);
        }
    }
}
