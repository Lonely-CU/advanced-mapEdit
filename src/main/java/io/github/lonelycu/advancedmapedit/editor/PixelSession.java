package io.github.lonelycu.advancedmapedit.editor;

import arc.math.Mathf;
import arc.math.geom.Bresenham2;
import arc.struct.StringMap;
import io.github.lonelycu.advancedmapedit.editor.operations.BuildingBrush;
import io.github.lonelycu.advancedmapedit.editor.operations.PixelEdits;
import io.github.lonelycu.advancedmapedit.editor.selection.TileMask;
import io.github.lonelycu.advancedmapedit.editor.selection.TileStamp;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import io.github.lonelycu.advancedmapedit.editor.tools.PixelTool;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.gen.CharOverlayData;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.CharacterOverlay;
import mindustry.world.blocks.environment.RuneOverlay;

import java.util.BitSet;
import java.util.EnumMap;

public final class PixelSession {
    private final EnumMap<PaintLayer, Block> materials = new EnumMap<>(PaintLayer.class);
    private final PixelEdits edits = new PixelEdits();
    private final BuildingBrush buildings = new BuildingBrush();
    private final Runnable protectedNotice;
    private boolean showFootprint, skippedProtected;
    private StringMap tags;
    private int startX, startY, lastX, lastY;
    private PixelTool stroke;
    private PixelTool tool = PixelTool.pencil;
    private PixelTool eraserMode = PixelTool.pencil;
    private PaintLayer target = PaintLayer.floor;
    private PaintLayer layer = PaintLayer.floor;
    private TileStamp stamp;
    private int stampLeft, stampBottom;
    public TileMask preview;
    private TileMask eraserCursor;
    private final BitSet selection = new BitSet();
    private int selectedCount;
    public boolean filled, square, mirrorX, mirrorY;
    public int radius;

    public PixelSession(Runnable protectedNotice) {
        this.protectedNotice = protectedNotice;
        materials.put(PaintLayer.floor, Blocks.coloredFloor);
        materials.put(PaintLayer.overlay, Blocks.oreCopper);
        materials.put(PaintLayer.wall, Blocks.stoneWall);
        materials.put(PaintLayer.building, Blocks.coreShard);
        materials.put(PaintLayer.team, Blocks.air);
        syncMap();
    }

    public boolean syncMap() {
        int width = Vars.editor.width(), height = Vars.editor.height();
        if (tags == Vars.editor.tags && preview != null && width == preview.width && height == preview.height) return false;
        tags = Vars.editor.tags;
        preview = new TileMask(width, height);
        eraserCursor = new TileMask(width, height);
        deselect();
        stamp = null;
        cancelStroke();
        tool = PixelTool.pencil;
        return true;
    }

    public PixelTool tool() {
        return tool;
    }

    public PixelTool activeTool() {
        return stroke == null ? tool : stroke;
    }

    public PixelTool activeMode() {
        if (activeTool() != PixelTool.eraser) return activeTool();
        if (tool == PixelTool.eraser) return eraserMode;
        // A right-click from a drawing tool follows its shape. Other tools erase freehand.
        return tool.isBrush() ? tool : PixelTool.pencil;
    }

    public boolean drawing() {
        return stroke != null;
    }

    public PaintLayer layer() {
        return layer;
    }

    public PaintLayer target() {
        return target;
    }

    public Block material() {
        return materials.get(layer);
    }

    public int brushDiameter() {
        return (2 * brushRadius() + 1) * (holdingBuilding() ? material().size : 1);
    }

    public boolean canAdjustRadius(int delta) {
        return !solidShape() && radius + delta >= 0 && radius + delta <= 16;
    }

    public void adjustRadius(int delta) {
        if (canAdjustRadius(delta)) radius += delta;
    }

    public String materialName() {
        Block block = material();
        if (layer == PaintLayer.team) return Vars.editor.drawTeam.coloredName() + " #" + Vars.editor.drawTeam.id;
        if (layer == PaintLayer.building) return block.localizedName + "  " + block.size + "×" + block.size
            + "  [#" + Vars.editor.drawTeam.color + "]#" + Vars.editor.drawTeam.id + "[]";
        return block.localizedName;
    }

    public String statusName() {
        return activeTool() == PixelTool.paste ? stamp.width + " × " + stamp.height : materialName();
    }

    public void rotate() {
        if (layer == PaintLayer.team || (layer == PaintLayer.building && !material().rotate)) return;
        Vars.editor.rotation = (Vars.editor.rotation + 1) % 4;
    }

    public void choose(PaintLayer next) {
        cancelStroke();
        target = next;
        layer = switch (target) {
            case all -> layer == PaintLayer.team ? PaintLayer.building : layer;
            case blocks -> layer == PaintLayer.wall ? PaintLayer.wall : PaintLayer.building;
            default -> target;
        };
        if (tool == PixelTool.paste || (tool == PixelTool.eraser && !target.canErase())) tool = PixelTool.pencil;
    }

    public void choose(Block block) {
        if (!target.accepts(block)) return;
        selectMaterial(target == PaintLayer.overlay ? PaintLayer.overlay : PaintLayer.of(block), block);
    }

    private void selectMaterial(PaintLayer next, Block block) {
        cancelStroke();
        layer = next;
        materials.put(next, block);
        if (tool == PixelTool.eraser || tool == PixelTool.pick || tool == PixelTool.paste) choose(PixelTool.pencil);
    }

    public void choose(PixelTool next) {
        if (next == PixelTool.eraser && !target.canErase()) return;
        if (next == PixelTool.paste) {
            if (stamp == null) return;
            deselect();
            choose(stamp.layer);
        }
        cancelStroke();
        tool = next;
        if (next == PixelTool.eraser) eraserMode = PixelTool.pencil;
    }

    public void chooseBrushMode(PixelTool mode) {
        if (!mode.isBrush()) return;
        if (tool == PixelTool.eraser) {
            cancelStroke();
            eraserMode = mode;
        } else {
            choose(mode);
        }
    }

    public void cancelStroke() {
        stroke = null;
        showFootprint = false;
        skippedProtected = false;
        buildings.clear();
        preview.bits.clear();
        eraserCursor.bits.clear();
    }

    public boolean cancel() {
        if (drawing()) cancelStroke();
        else if (tool == PixelTool.paste) choose(PixelTool.pencil);
        else if (!selection.isEmpty()) deselect();
        else return false;
        return true;
    }

    public void begin(int column, int row, boolean erase, boolean pick) {
        cancelStroke();
        if (erase && !target.canErase()) return;
        if (!Vars.editor.tiles().in(column, row)) return;
        stroke = tool;
        if (erase) stroke = PixelTool.eraser;
        if (pick) stroke = PixelTool.pick;
        startX = lastX = column;
        startY = lastY = row;
        trace(column, row, false);
    }

    public void trace(int column, int row, boolean constrain) {
        if (!drawing()) {
            cancelStroke();
            if (!Vars.editor.tiles().in(column, row)) return;
            startX = lastX = column;
            startY = lastY = row;
        }
        if (activeTool() == PixelTool.paste) {
            skippedProtected = false;
            preview.bits.clear();
            if (Vars.editor.tiles().in(column, row)) previewStamp(column, row);
            return;
        }
        column = Mathf.clamp(column, 0, preview.width - 1);
        row = Mathf.clamp(row, 0, preview.height - 1);
        PixelTool active = activeTool();
        PixelTool mode = activeMode();
        if (constrain && (mode == PixelTool.rectangle || mode == PixelTool.ellipse)) {
            int side = Math.min(Math.abs(column - startX), Math.abs(row - startY));
            column = startX + Integer.signum(column - startX) * side;
            row = startY + Integer.signum(row - startY) * side;
        }
        if (constrain && mode == PixelTool.line) {
            if (Math.abs(column - startX) > Math.abs(row - startY)) row = startY;
            else column = startX;
        }
        if (buildingStroke()) {
            traceBuildings(column, row);
            return;
        }
        traceTool(mode, column, row);
        showFootprint = false;
        if (active == PixelTool.eraser) {
            eraserCursor.bits.clear();
            if (mode == PixelTool.pencil) brush(eraserCursor, column, row);
            else eraserCursor.bits.or(preview.bits);
            if (!selection.isEmpty()) eraserCursor.bits.and(selection);
        }
        switch (active) {
            case pencil, eraser, line, rectangle, ellipse, fill, replace -> previewPlacement(active == PixelTool.eraser);
        }
    }

    private void previewPlacement(boolean erase) {
        if (!selection.isEmpty()) preview.bits.and(selection);
        PaintLayer destination = erase ? target : layer;
        Block block = erase ? Blocks.air : material();
        boolean mixed = destination == PaintLayer.all || destination == PaintLayer.blocks;
        showFootprint = destination == PaintLayer.building || destination == PaintLayer.team || mixed;
        if (showFootprint) {
            buildings.plan(Vars.editor.tiles(), preview.bits, paintLimit(), block);
            if (destination != PaintLayer.team) buildings.hideProtected(Vars.editor.tiles(), block, Vars.editor.rotation);
            if (!mixed) return;
        }
        for (int index = preview.bits.nextSetBit(0); index >= 0; index = preview.bits.nextSetBit(index + 1)) {
            Tile tile = Vars.editor.tiles().geti(index);
            if (mixed) {
                if (PaintLayer.wall.accepts(tile.block()) || (destination == PaintLayer.all && PaintLayer.removableCover(tile))) {
                    buildings.area.set(index);
                }
            } else if (!destination.canPlace(tile, block) || (erase && destination.read(tile) == Blocks.air)) {
                preview.bits.clear(index);
            }
        }
    }

    public BitSet visiblePreview() {
        return showFootprint ? buildings.area : preview.bits;
    }

    public BitSet eraserCursor() {
        return eraserCursor.bits;
    }

    private boolean buildingStroke() {
        return holdingBuilding() && activeTool().isBrush();
    }

    private void traceBuildings(int column, int row) {
        if (showFootprint && column == lastX && row == lastY) return;
        PixelTool active = activeTool();
        if (active != PixelTool.pencil) {
            buildings.clear();
            skippedProtected = false;
        }
        if (active == PixelTool.pencil) {
            // Append in drag order so a turn or reversal never moves a previous placement.
            planBuildingLine(lastX, lastY, column, row);
        } else if (active == PixelTool.line) {
            planBuildingLine(startX, startY, column, row);
        } else {
            preview.buildingShape(startX, startY, column, row, material(), active == PixelTool.ellipse,
                filled, this::placeBrush);
        }
        lastX = column;
        lastY = row;
        showFootprint = true;
    }

    private boolean solidShape() {
        return filled && (activeMode() == PixelTool.rectangle || activeMode() == PixelTool.ellipse);
    }

    private int brushRadius() {
        return solidShape() ? 0 : radius;
    }

    private void placeBrush(int column, int row) {
        preview.buildingBrush(column, row, brushRadius(), square, mirrorX, mirrorY, material().size, this::reserveBuilding);
    }

    private void reserveBuilding(int x, int y) {
        var tiles = Vars.editor.tiles();
        Tile center = tiles.get(x, y);
        Block block = material();
        if (!buildings.canReserve(tiles, center, paintLimit(), block)) return;
        if (BuildingBrush.wouldLoseConfiguration(center, block, Vars.editor.rotation)) {
            skippedProtected = true;
            return;
        }
        buildings.reserve(tiles, center, block);
    }

    private boolean holdingBuilding() {
        return tool != PixelTool.eraser && layer == PaintLayer.building && material().isMultiblock();
    }

    private void planBuildingLine(int fromX, int fromY, int endX, int endY) {
        int offset = material().size % 2 == 0 ? 1 : 0;
        int oppositeX = preview.width - 1 - offset;
        int oppositeY = preview.height - 1 - offset;
        Bresenham2.line(fromX, fromY, endX, endY, this::reserveBuilding);
        if (mirrorX) Bresenham2.line(oppositeX - fromX, fromY, oppositeX - endX, endY, this::reserveBuilding);
        if (mirrorY) Bresenham2.line(fromX, oppositeY - fromY, endX, oppositeY - endY, this::reserveBuilding);
        if (mirrorX && mirrorY) {
            Bresenham2.line(oppositeX - fromX, oppositeY - fromY, oppositeX - endX, oppositeY - endY, this::reserveBuilding);
        }
        if (radius > 0) {
            Bresenham2.line(fromX, fromY, endX, endY, this::placeBrush);
        }
    }

    public boolean previewingBuildings() {
        if (activeTool() == PixelTool.paste) return !preview.bits.isEmpty() && !buildings.centers.isEmpty();
        return showFootprint && layer == PaintLayer.building && activeTool() != PixelTool.eraser;
    }

    public BitSet buildingCenters() {
        return buildings.centers;
    }

    private BitSet paintLimit() {
        return selection.isEmpty() ? null : selection;
    }

    private void traceTool(PixelTool mode, int column, int row) {
        if (mode == PixelTool.pencil) {
            Bresenham2.line(lastX, lastY, column, row, this::brush);
            lastX = column;
            lastY = row;
            return;
        }
        lastX = column;
        lastY = row;
        preview.bits.clear();
        switch (mode) {
            case line -> Bresenham2.line(startX, startY, column, row, this::brush);
            case rectangle, ellipse -> {
                if (holdingBuilding()) {
                    preview.buildingShape(startX, startY, column, row, material(), mode == PixelTool.ellipse, filled, this::brush);
                } else if (mode == PixelTool.rectangle) {
                    preview.rectangle(startX, startY, column, row, filled, this::brush);
                } else {
                    preview.ellipse(startX, startY, column, row, filled, this::brush);
                }
            }
            case select -> preview.rectangle(startX, startY, column, row, true,
                (tileX, tileY) -> preview.bits.set(tileY * preview.width + tileX));
            case pan -> { }
            default -> preview.bits.set(row * preview.width + column);
        }
    }

    private void brush(int column, int row) {
        brush(preview, column, row);
    }

    private void brush(TileMask mask, int column, int row) {
        mask.brush(column, row, brushRadius(), square, mirrorX, mirrorY, holdingBuilding() ? material() : null);
    }

    public void finish(boolean add, boolean subtract) {
        if (stroke == null || syncMap() || !PixelEdits.ready()) {
            cancelStroke();
            return;
        }
        int seed = lastY * preview.width + lastX;
        try {
            if (buildingStroke()) {
                if (edits.paint(buildings.centers, layer, material(), paintLimit()) || skippedProtected) protectedNotice.run();
                return;
            }
            switch (stroke) {
                case pick -> pick(Vars.editor.tiles().geti(seed));
                case wand, select -> {
                    if (stroke == PixelTool.wand) {
                        if (!target.editable(Vars.editor.tiles().geti(seed))) return;
                        preview.matching(Vars.editor.tiles(), target, seed, false, null, tile -> true);
                    } else if (target == PaintLayer.blocks || target == PaintLayer.building || target == PaintLayer.team) {
                        buildings.plan(Vars.editor.tiles(), preview.bits, null, Blocks.air);
                        if (target == PaintLayer.team) preview.bits.clear();
                        preview.bits.or(buildings.area);
                    }
                    if (subtract) selection.andNot(preview.bits);
                    else {
                        if (!add) selection.clear();
                        selection.or(preview.bits);
                    }
                    selectedCount = selection.cardinality();
                }
                case paste -> {
                    if (preview.bits.isEmpty() ? skippedProtected : edits.paste(stamp, stampLeft, stampBottom)) protectedNotice.run();
                }
                case pan -> { }
                default -> {
                    boolean matching = stroke == PixelTool.fill || stroke == PixelTool.replace;
                    if (matching && layer == PaintLayer.building && material().isMultiblock() && selection.isEmpty()
                        && Vars.editor.tiles().geti(seed).block() == Blocks.air) matching = false;
                    if (matching) {
                        // Keep fills and replacements within tiles that can receive this overlay.
                        preview.matching(Vars.editor.tiles(), target, seed, stroke == PixelTool.replace, paintLimit(),
                            tile -> layer != PaintLayer.overlay || layer.canPlace(tile, material()));
                    }
                    paint(preview.bits, stroke == PixelTool.eraser, matching ? preview.bits : paintLimit());
                }
            }
        } finally {
            cancelStroke();
        }
    }

    private void pick(Tile tile) {
        PaintLayer source = switch (target) {
            case all -> PaintLayer.surface(tile);
            case blocks -> tile.build == null ? PaintLayer.wall : PaintLayer.building;
            default -> target;
        };
        if (!source.editable(tile)) return;
        if (source == PaintLayer.team || source == PaintLayer.building) {
            if (tile.build == null) return;
            Vars.editor.drawTeam = tile.team();
            if (source == PaintLayer.team) {
                if (tool == PixelTool.pick) choose(PixelTool.pencil);
                return;
            }
            Vars.editor.rotation = tile.build.rotation;
        }
        Block block = source.read(tile);
        if (!source.accepts(block)) return;
        block.editorPicked(tile);
        if (block instanceof CharacterOverlay) Vars.editor.rotation = CharOverlayData.rotation(tile.overlayData);
        if (block instanceof RuneOverlay) block.lastConfig = (int)tile.overlayData;
        selectMaterial(source, block);
    }

    public BitSet selection() {
        return selection;
    }

    public int selectedCount() {
        return selectedCount;
    }

    public void selectAll() {
        if (tool == PixelTool.paste) choose(PixelTool.select);
        selectedCount = preview.width * preview.height;
        selection.set(0, selectedCount);
    }

    public void invert() {
        if (tool == PixelTool.paste) choose(PixelTool.select);
        selection.flip(0, preview.width * preview.height);
        selectedCount = selection.cardinality();
    }

    public void deselect() {
        selection.clear();
        selectedCount = 0;
    }

    private void paint(BitSet mask, boolean erase, BitSet limit) {
        if (erase && !target.canErase()) return;
        PaintLayer destination = erase ? target : layer;
        Block block = erase ? Blocks.air : material();
        if (destination == PaintLayer.building || destination == PaintLayer.team) {
            buildings.plan(Vars.editor.tiles(), mask, limit, block);
            mask = buildings.centers;
        }
        if (edits.paint(mask, destination, block, limit)) protectedNotice.run();
    }

    public boolean canUseSelection(boolean remove) {
        return !drawing() && !selection.isEmpty() && (!remove || target.canErase());
    }

    public void paintSelection(boolean erase) {
        if (!syncMap() && canUseSelection(erase)) paint(selection, erase, selection);
    }

    public void copy(boolean cut) {
        if (syncMap() || !canUseSelection(cut) || !PixelEdits.ready()) return;
        TileStamp.Copy copied = TileStamp.copy(Vars.editor.tiles(), target, selection);
        if (copied.protectedBuilding() && (!cut || copied.stamp() == null)) protectedNotice.run();
        if (copied.stamp() == null) return;
        stamp = copied.stamp();
        if (cut) paintSelection(true);
    }

    public boolean hasStamp() {
        return stamp != null;
    }

    public void transform(TileStamp.Transform transform) {
        if (stamp == null || drawing()) return;
        stamp = stamp.transform(transform);
        choose(PixelTool.paste);
    }

    private void previewStamp(int column, int row) {
        stampLeft = column - stamp.width / 2;
        stampBottom = row - stamp.height / 2;
        skippedProtected = stamp.preview(Vars.editor.tiles(), preview.bits, buildings.centers, stampLeft, stampBottom);
    }

    public Block stampBlock(int column, int row) {
        return stamp.blockAt((row - stampBottom) * stamp.width + column - stampLeft);
    }

    public int stampColor(int column, int row) {
        return stamp.configAt((row - stampBottom) * stamp.width + column - stampLeft);
    }
}
