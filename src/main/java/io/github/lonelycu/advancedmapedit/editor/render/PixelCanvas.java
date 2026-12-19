package io.github.lonelycu.advancedmapedit.editor.render;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.ScissorStack;
import arc.math.Mathf;
import arc.math.geom.Rect;
import arc.scene.Element;
import arc.scene.event.Touchable;
import arc.scene.ui.layout.Scl;
import io.github.lonelycu.advancedmapedit.editor.PixelSession;
import io.github.lonelycu.advancedmapedit.editor.input.CanvasInput;
import io.github.lonelycu.advancedmapedit.editor.operations.PixelEdits;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import io.github.lonelycu.advancedmapedit.editor.tools.PixelTool;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.Team;
import mindustry.graphics.Pal;
import mindustry.world.Block;

import java.util.BitSet;

public final class PixelCanvas extends Element {
    private final Rect clip = new Rect();
    private final Color ink = new Color();
    private final PixelSession session;
    private final CanvasInput input;
    private float zoom = 1f, centerX, centerY;
    private float originX, originY, scale;
    private int left, right, bottom, top;
    public int column = -1, row = -1;
    public boolean grid = true;

    public PixelCanvas(PixelSession session, Runnable menu) {
        this.session = session;
        input = new CanvasInput(this, session, menu);
        addListener(input);
        touchable = Touchable.enabled;
        fit();
    }

    public void fit() {
        centerX = session.preview.width / 2f;
        centerY = session.preview.height / 2f;
        zoom = 1f;
        leave();
    }

    public void leave() {
        column = row = -1;
        if (!session.drawing()) session.cancelStroke();
    }

    private float tileSize() {
        return zoom * Math.min(width / session.preview.width, height / session.preview.height);
    }

    public void locate(float localX, float localY) {
        float size = tileSize();
        column = (int)Math.floor(centerX + (localX - width / 2f) / size);
        row = (int)Math.floor(centerY + (localY - height / 2f) / size);
    }

    public void zoomAt(float factor, float localX, float localY) {
        float previous = tileSize();
        if (previous <= 0f || session.drawing()) return;
        zoom = Mathf.clamp(zoom * factor, 0.5f, Math.max(1f, Scl.scl(96f) * zoom / previous));
        float diff = 1f / previous - 1f / tileSize();
        move((localX - width / 2f) * diff, (localY - height / 2f) * diff);
    }

    public void pan(float deltaX, float deltaY) {
        move(-deltaX / tileSize(), -deltaY / tileSize());
    }

    private void move(float horizontal, float vertical) {
        centerX = Mathf.clamp(centerX + horizontal, 0, session.preview.width);
        centerY = Mathf.clamp(centerY + vertical, 0, session.preview.height);
        leave();
    }

    public int zoomPercent() {
        return Math.round(zoom * 100f);
    }

    @Override
    public void act(float delta) {
        super.act(delta);
        if (!PixelEdits.ready()) return;
        if (session.syncMap()) fit();
        if (Vars.ui.editor.hasKeyboard()) requestKeyboard();
        if (session.drawing() && !hasKeyboard()) input.cancel();
    }

    @Override
    public void draw() {
        if (width <= 0 || height <= 0 || !PixelEdits.ready()) return;
        float marginX = Core.scene.marginLeft, marginY = Core.scene.marginBottom;
        if (!ScissorStack.push(clip.set(x + marginX, y + marginY, width, height))) return;
        try {
            scale = tileSize();
            originX = x + width / 2f - centerX * scale;
            originY = y + height / 2f - centerY * scale;
            float mapWidth = session.preview.width * scale, mapHeight = session.preview.height * scale;
            left = Math.max(0, (int)Math.floor((x - originX) / scale));
            right = Math.min(session.preview.width, (int)Math.ceil((x + width - originX) / scale));
            bottom = Math.max(0, (int)Math.floor((y - originY) / scale));
            top = Math.min(session.preview.height, (int)Math.ceil((y + height - originY) / scale));
            Draw.color(Pal.darkOutline);
            Fill.crect(x, y, width, height);
            Draw.reset();
            Vars.editor.renderer.draw(originX + marginX, originY + marginY, mapWidth, mapHeight);
            Draw.reset();
            if (grid && scale >= Scl.scl(7f)) drawGrid();
            if (session.mirrorX || session.mirrorY) {
                Lines.stroke(Scl.scl(1.5f), Pal.accent);
                float midX = originX + mapWidth / 2f, midY = originY + mapHeight / 2f;
                if (session.mirrorX) Lines.line(midX, originY, midX, originY + mapHeight);
                if (session.mirrorY) Lines.line(originX, midY, originX + mapWidth, midY);
            }
            Lines.stroke(Scl.scl(1.5f), Pal.gray);
            Lines.rect(originX, originY, mapWidth, mapHeight);
            drawMask(session.selection(), Color.sky, 0.23f, false);
            drawPreview();
        } finally {
            Draw.reset();
            ScissorStack.pop();
        }
    }

    private void drawPreview() {
        PixelTool tool = session.activeTool();
        if (tool == PixelTool.eraser) {
            drawMask(session.visiblePreview(), Pal.remove, 0.16f, false);
            drawMask(session.eraserCursor(), Pal.remove, 0f, false);
        } else if (session.guidingLine()) {
            session.eachLine(this::drawGuide);
        } else {
            Color color = session.layer() == PaintLayer.team ? Vars.editor.drawTeam.color : Pal.accent;
            if (tool == PixelTool.select || tool == PixelTool.wand) color = Color.sky;
            drawMask(session.visiblePreview(), color, 0.8f, tool == PixelTool.paste);
            if (session.previewingBuildings()) drawBuildings();
        }
    }

    private void drawGuide(int fromX, int fromY, int toX, int toY) {
        Block block = session.material();
        boolean single = fromX == toX && fromY == toY;
        if (!single) {
            float offset = block.size % 2 == 0 ? 1f : 0.5f;
            Lines.stroke(Scl.scl(1.5f));
            Draw.color(Pal.accent, 0.8f);
            Lines.line(originX + (fromX + offset) * scale, originY + (fromY + offset) * scale,
                originX + (toX + offset) * scale, originY + (toY + offset) * scale);
        }
        drawEndpoint(block, fromX, fromY);
        if (!single) drawEndpoint(block, toX, toY);
    }

    private void drawEndpoint(Block block, int column, int row) {
        if (!Vars.editor.tiles().in(column, row)) return;
        boolean valid = session.buildingCenters().get(row * session.preview.width + column);
        float size = block.size * scale;
        if (valid && size >= Scl.scl(6f)) drawBuilding(block, column, row, Vars.editor.rotation);
        Lines.stroke(Math.min(size / 2f, Scl.scl(2f)), valid ? Pal.accent : Pal.remove);
        Lines.rect(originX + (column + block.sizeOffset) * scale, originY + (row + block.sizeOffset) * scale, size, size);
    }

    private void drawBuildings() {
        boolean paste = session.activeTool() == PixelTool.paste;
        if (!paste && session.material().size * scale < Scl.scl(6f)) return;
        BitSet centers = session.buildingCenters();
        for (int index = centers.nextSetBit(0); index >= 0; index = centers.nextSetBit(index + 1)) {
            int column = index % session.preview.width, row = index / session.preview.width;
            Block block = paste ? session.stampBlock(column, row) : session.material();
            if (block.size * scale < Scl.scl(6f)) continue;
            if (column + block.size < left || column - block.size >= right || row + block.size < bottom || row - block.size >= top) continue;
            int rotation = paste ? session.stampColor(column, row) >>> 8 : Vars.editor.rotation;
            drawBuilding(block, column, row, rotation);
        }
    }

    private void drawBuilding(Block block, int column, int row, int rotation) {
        float offset = block.size % 2 == 0 ? 1f : 0.5f;
        Draw.color(Color.white, 0.85f);
        Draw.rect(block.uiIcon, originX + (column + offset) * scale, originY + (row + offset) * scale,
            block.size * scale, block.size * scale, block.rotate && block.rotateDrawEditor ? rotation * 90f : 0f);
    }

    private void drawGrid() {
        Lines.stroke(1f);
        Draw.color(Color.black, 0.32f);
        for (int tileX = left; tileX <= right; tileX++) {
            float screenX = originX + tileX * scale;
            Lines.line(screenX, originY + bottom * scale, screenX, originY + top * scale);
        }
        for (int tileY = bottom; tileY <= top; tileY++) {
            float screenY = originY + tileY * scale;
            Lines.line(originX + left * scale, screenY, originX + right * scale, screenY);
        }
    }

    private void drawMask(BitSet mask, Color color, float opacity, boolean paste) {
        if (mask.isEmpty()) return;
        int columns = session.preview.width;
        Color fill = color;
        Block material = session.material();
        if (!paste && color == Pal.accent && (material == Blocks.coloredFloor || material == Blocks.coloredWall)
            && material.lastConfig instanceof Integer rgba) {
            fill = ink.set(rgba | 0xff);
        }
        float edge = Math.min(scale, Scl.scl(opacity == 0f ? 2f : 1.5f));
        if (color == Pal.remove) edge = Math.min(edge, Math.max(1f, scale / 3f));
        for (int tileY = bottom; tileY < top; tileY++) {
            int offset = tileY * columns;
            int end = offset + right;
            int from = mask.nextSetBit(offset + left);
            if (from < 0) break;
            float screenY = originY + tileY * scale;
            while (from >= 0 && from < end) {
                int next = Math.min(end, mask.nextClearBit(from));
                float screenX = originX + (from - offset) * scale;
                float length = (next - from) * scale;
                if (opacity > 0f) {
                    Draw.color(fill, opacity);
                    Fill.crect(screenX, screenY, length, scale);
                }
                Draw.color(color);
                Fill.crect(screenX, screenY, edge, scale);
                Fill.crect(screenX + length - edge, screenY, edge, scale);
                if (tileY == 0) Fill.crect(screenX, screenY, length, edge);
                else drawEdge(mask, from - columns, next - columns, screenX, screenY, edge);
                drawEdge(mask, from + columns, next + columns, screenX, screenY + scale - edge, edge);
                if (paste && (session.layer() == PaintLayer.team || scale >= Scl.scl(6f))) {
                    for (int index = from; index < next; index++) {
                        int tileX = index - offset;
                        if (session.layer() == PaintLayer.team) {
                            Draw.color(Team.get(session.stampColor(tileX, tileY)).color, 0.9f);
                            Fill.crect(originX + tileX * scale, screenY, scale, scale);
                            continue;
                        }
                        Block block = session.stampBlock(tileX, tileY);
                        if (block == Blocks.air || block.hasBuilding()) continue;
                        if (block == Blocks.coloredFloor || block == Blocks.coloredWall) {
                            Draw.color(session.stampColor(tileX, tileY) | 0xff);
                            Fill.crect(originX + tileX * scale, screenY, scale, scale);
                            continue;
                        }
                        Draw.color(Color.white, 0.8f);
                        Draw.rect(block.uiIcon, originX + (tileX + 0.5f) * scale, screenY + scale / 2f, scale, scale);
                    }
                }
                from = mask.nextSetBit(next);
            }
        }
    }

    private void drawEdge(BitSet mask, int start, int end, float screenX, float screenY, float edge) {
        int gap = mask.nextClearBit(start);
        while (gap < end) {
            int next = mask.nextSetBit(gap);
            int stop = next < 0 ? end : Math.min(next, end);
            Fill.crect(screenX + (gap - start) * scale, screenY, (stop - gap) * scale, edge);
            gap = mask.nextClearBit(stop);
        }
    }
}
