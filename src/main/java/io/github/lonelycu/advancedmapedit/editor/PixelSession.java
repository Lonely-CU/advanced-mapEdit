package io.github.lonelycu.advancedmapedit.editor;

import arc.func.Intc4;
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
    private boolean showFootprint, stampBlocked;
    private StringMap tags;
    private int startX, startY, lastX, lastY;
    private PixelTool stroke;
    private PixelTool tool = PixelTool.pencil;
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
        materials.put(PaintLayer.underlay, Blocks.sand);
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
        if (target != PaintLayer.all) layer = target;
        else if (layer == PaintLayer.team) layer = PaintLayer.building;
        if (tool == PixelTool.paste || (tool == PixelTool.eraser && !target.canErase())) tool = PixelTool.pencil;
    }

    public void choose(Block block) {
        if (!target.accepts(block)) return;
        selectMaterial(target == PaintLayer.all ? PaintLayer.of(block) : target, block);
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
    }

    public void cancelStroke() {
        stroke = null;
        showFootprint = false;
        stampBlocked = false;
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
        stampBlocked = false;
        traceTool(column, row, constrain);
        if (guidingLine()) return;
        showFootprint = false;
        if (activeTool() == PixelTool.eraser) {
            eraserCursor.bits.clear();
            if (drawing() || Vars.editor.tiles().in(column, row)) {
                eraserCursor.brush(drawing() ? lastX : column, drawing() ? lastY : row, radius, square, mirrorX, mirrorY, 0);
                if (!selection.isEmpty()) eraserCursor.bits.and(selection);
            }
        }
        switch (activeTool()) {
            case pencil, eraser, line, rectangle, ellipse, fill, replace -> previewPlacement(activeTool() == PixelTool.eraser);
        }
    }

    private void previewPlacement(boolean erase) {
        if (!selection.isEmpty()) preview.bits.and(selection);
        PaintLayer destination = erase ? target : layer;
        Block block = erase ? Blocks.air : material();
        showFootprint = destination == PaintLayer.building || destination == PaintLayer.team || destination == PaintLayer.all;
        if (showFootprint) {
            buildings.plan(Vars.editor.tiles(), preview.bits, paintLimit(), block);
            if (destination != PaintLayer.team) buildings.hideProtected(Vars.editor.tiles(), block, Vars.editor.rotation);
            if (destination != PaintLayer.all) return;
        }
        if (activeTool() == PixelTool.fill || activeTool() == PixelTool.replace) return;
        for (int index = preview.bits.nextSetBit(0); index >= 0; index = preview.bits.nextSetBit(index + 1)) {
            Tile tile = Vars.editor.tiles().geti(index);
            if (destination == PaintLayer.all) {
                if (PaintLayer.removableCover(tile) || PaintLayer.wall.accepts(tile.block())) buildings.area.set(index);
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

    public boolean guidingLine() {
        return stroke == PixelTool.line && layer == PaintLayer.building && material().isMultiblock();
    }

    public void eachLine(Intc4 visit) {
        int oppositeX = preview.width - 1 - mirrorOffset();
        int oppositeY = preview.height - 1 - mirrorOffset();
        visit.get(startX, startY, lastX, lastY);
        if (mirrorX) visit.get(oppositeX - startX, startY, oppositeX - lastX, lastY);
        if (mirrorY) visit.get(startX, oppositeY - startY, lastX, oppositeY - lastY);
        if (mirrorX && mirrorY) visit.get(oppositeX - startX, oppositeY - startY, oppositeX - lastX, oppositeY - lastY);
    }

    private void reserveEnds(int fromX, int fromY, int toX, int toY) {
        var tiles = Vars.editor.tiles();
        buildings.reserve(tiles, tiles.get(fromX, fromY), paintLimit(), material());
        if (fromX != toX || fromY != toY) buildings.reserve(tiles, tiles.get(toX, toY), paintLimit(), material());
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

    private void traceTool(int column, int row, boolean constrain) {
        PixelTool active = activeTool();
        if (!drawing()) {
            preview.bits.clear();
            if (!Vars.editor.tiles().in(column, row)) return;
            if (active == PixelTool.paste) previewStamp(column, row);
            else if (active == PixelTool.pencil || active == PixelTool.eraser || active == PixelTool.line) brush(column, row);
            else if (active != PixelTool.pan) preview.bits.set(row * preview.width + column);
            return;
        }
        if (active == PixelTool.paste) {
            preview.bits.clear();
            if (Vars.editor.tiles().in(column, row)) previewStamp(column, row);
            return;
        }
        column = Mathf.clamp(column, 0, preview.width - 1);
        row = Mathf.clamp(row, 0, preview.height - 1);
        if (active == PixelTool.pencil || active == PixelTool.eraser) {
            Bresenham2.line(lastX, lastY, column, row, this::brush);
            lastX = column;
            lastY = row;
            return;
        }
        if (constrain && (active == PixelTool.rectangle || active == PixelTool.ellipse)) {
            int side = Math.min(Math.abs(column - startX), Math.abs(row - startY));
            column = startX + Integer.signum(column - startX) * side;
            row = startY + Integer.signum(row - startY) * side;
        }
        if (constrain && active == PixelTool.line) {
            if (Math.abs(column - startX) > Math.abs(row - startY)) row = startY;
            else column = startX;
        }
        if (guidingLine() && showFootprint && column == lastX && row == lastY) return;
        lastX = column;
        lastY = row;
        preview.bits.clear();
        switch (active) {
            case line -> {
                if (guidingLine()) {
                    buildings.clear();
                    eachLine(this::reserveEnds);
                    buildings.hideProtected(Vars.editor.tiles(), material(), Vars.editor.rotation);
                    showFootprint = true;
                } else Bresenham2.line(startX, startY, column, row, this::brush);
            }
            case rectangle -> preview.rectangle(startX, startY, column, row, filled, this::shapePoint);
            case ellipse -> preview.ellipse(startX, startY, column, row, filled, this::shapePoint);
            case select -> preview.rectangle(startX, startY, column, row, true,
                (tileX, tileY) -> preview.bits.set(tileY * preview.width + tileX));
            default -> preview.bits.set(row * preview.width + column);
        }
    }

    private void brush(int column, int row) {
        preview.brush(column, row, radius, square, mirrorX, mirrorY, mirrorOffset());
    }

    private void shapePoint(int column, int row) {
        preview.brush(column, row, filled ? 0 : radius, square, mirrorX, mirrorY, mirrorOffset());
    }

    private int mirrorOffset() {
        return layer == PaintLayer.building && activeTool() != PixelTool.eraser && material().size % 2 == 0 ? 1 : 0;
    }

    public void finish(boolean add, boolean subtract) {
        if (stroke == null || syncMap() || !PixelEdits.ready()) {
            cancelStroke();
            return;
        }
        int seed = lastY * preview.width + lastX;
        try {
            if (guidingLine()) {
                Bresenham2.line(startX, startY, lastX, lastY, this::brush);
                buildings.extend(Vars.editor.tiles(), preview.bits, paintLimit(), material());
                if (edits.paint(buildings.centers, layer, material(), paintLimit())) protectedNotice.run();
                return;
            }
            switch (stroke) {
                case pick -> pick(Vars.editor.tiles().geti(seed));
                case wand, select -> {
                    if (stroke == PixelTool.wand) {
                        if (!target.editable(Vars.editor.tiles().geti(seed))) return;
                        preview.matching(Vars.editor.tiles(), target, seed, false, null);
                    } else if (target == PaintLayer.building || target == PaintLayer.team) {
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
                    if (preview.bits.isEmpty() ? stampBlocked : edits.paste(stamp, stampLeft, stampBottom)) protectedNotice.run();
                }
                case pan -> { }
                default -> {
                    boolean matching = stroke == PixelTool.fill || stroke == PixelTool.replace;
                    if (matching && layer == PaintLayer.building && material().isMultiblock() && selection.isEmpty()
                        && Vars.editor.tiles().geti(seed).block() == Blocks.air) matching = false;
                    if (matching) preview.matching(Vars.editor.tiles(), target, seed, stroke == PixelTool.replace, paintLimit());
                    paint(preview.bits, stroke == PixelTool.eraser, matching ? preview.bits : paintLimit());
                }
            }
        } finally {
            cancelStroke();
        }
    }

    private void pick(Tile tile) {
        PaintLayer source = target == PaintLayer.all ? PaintLayer.surface(tile) : target;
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
        stampBlocked = stamp.preview(Vars.editor.tiles(), preview.bits, buildings.centers, stampLeft, stampBottom);
    }

    public Block stampBlock(int column, int row) {
        return stamp.blockAt((row - stampBottom) * stamp.width + column - stampLeft);
    }

    public int stampColor(int column, int row) {
        return stamp.configAt((row - stampBottom) * stamp.width + column - stampLeft);
    }
}
