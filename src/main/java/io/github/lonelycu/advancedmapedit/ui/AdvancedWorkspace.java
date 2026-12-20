package io.github.lonelycu.advancedmapedit.ui;

import arc.Core;
import arc.func.Boolc;
import arc.graphics.Color;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.scene.Element;
import arc.scene.style.BaseDrawable;
import arc.scene.style.Drawable;
import arc.scene.ui.Image;
import arc.scene.ui.ImageButton;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton;
import arc.scene.ui.layout.Cell;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import arc.util.Time;
import io.github.lonelycu.advancedmapedit.editor.PixelSession;
import io.github.lonelycu.advancedmapedit.editor.input.CanvasInput;
import io.github.lonelycu.advancedmapedit.editor.render.PixelCanvas;
import io.github.lonelycu.advancedmapedit.editor.selection.TileStamp.Transform;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import io.github.lonelycu.advancedmapedit.editor.tools.PixelTool;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.editor.MapEditorDialog;
import mindustry.gen.Icon;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;
import mindustry.world.Block;

public final class AdvancedWorkspace {
    private final MapEditorDialog dialog = Vars.ui.editor;
    private long protectedUntil;
    private final PixelSession session = new PixelSession(() -> protectedUntil = Time.millis() + 2500);
    private final PixelCanvas canvas = new PixelCanvas(session, this::openMenu);
    private final Table pixels = new Table();
    private final Table tools = new Table();
    private final ScrollPane toolbox = new ScrollPane(tools, Styles.smallPane);
    private final Table palette;
    private final Element nativeLayout;
    private final ImageButton menu;
    private final TextButton back;
    private final Cell<?> root;
    private final Cell<?> toolsCell, paletteCell;
    private final String prefix;
    private Block originalMaterial;
    private boolean restorePalette;

    public static AdvancedWorkspace attach(String prefix) {
        MapEditorDialog dialog = Vars.ui.editor;
        Element layout = dialog.getView();
        while (layout.parent != null && layout.parent != dialog) layout = layout.parent;
        if (!(dialog.getView().parent instanceof Table center) || dialog.getCell(layout) == null) {
            Log.warn("advanced-mapEdit: unknown editor layout, using native tools.");
            return null;
        }
        return new AdvancedWorkspace(prefix, layout, center);
    }

    private AdvancedWorkspace(String prefix, Element layout, Table center) {
        this.prefix = prefix;
        nativeLayout = layout;
        menu = dialog.find(element -> element instanceof ImageButton button && button.getStyle().imageUp == Icon.menu);
        root = dialog.getCell(nativeLayout);
        scrollNativeTools();
        BuildingCategories.addToOriginal(dialog, prefix);
        palette = new MaterialPalette(session, prefix);
        canvas.name = prefix + "canvas";
        pixels.addCaptureListener(canvas.input::captureCancel);
        pixels.table(Styles.black, this::header).colspan(3).height(50f).growX().row();
        tools.top().margin(5f);
        buildTools();
        toolbox.setScrollingDisabledX(true);
        toolsCell = pixels.add(toolbox).width(208f).minHeight(0).growY();
        pixels.add(canvas).grow();
        paletteCell = pixels.add(palette).width(266f).minHeight(0).growY();
        fitPanels();
        pixels.update(this::fitPanels);
        pixels.row();
        pixels.table(Styles.black, this::status).colspan(3).height(34f).growX();
        root.setElement(pixels);
        back = center.row().button(text("pixels"), Styles.flatt, this::showPixels)
            .name(prefix + "pixels").growX().height(40f).get();
    }

    private String text(String key) {
        return Core.bundle.get(prefix + key);
    }

    private void scrollNativeTools() {
        if (menu == null || !(nativeLayout instanceof Table layout)) return;
        Element panel = menu;
        while (panel.parent != null && panel.parent != layout) panel = panel.parent;
        Cell<?> cell = layout.getCell(panel);
        if (cell == null) return;
        float width = (panel.getPrefWidth() + Styles.smallPane.vScrollKnob.getMinWidth()) / Scl.scl(1f);
        ScrollPane scroll = new ScrollPane(panel, Styles.smallPane);
        scroll.setScrollingDisabledX(true);
        cell.setElement(scroll).minWidth(width).minHeight(0f);
    }

    private void openMenu() {
        canvas.input.cancel();
        dialog.requestKeyboard();
        dialog.requestScroll();
        if (menu != null) menu.fireClick();
        else showOriginal();
    }

    private void showOriginal() {
        canvas.input.cancel();
        if (session.layer() != PaintLayer.team) Vars.editor.drawBlock = session.material();
        originalMaterial = Vars.editor.drawBlock;
        root.setElement(nativeLayout);
        dialog.invalidateHierarchy();
        dialog.requestKeyboard();
        dialog.getView().requestScroll();
    }

    private void showPixels() {
        if (session.syncMap()) canvas.fit();
        if (originalMaterial != Vars.editor.drawBlock && PaintLayer.all.accepts(Vars.editor.drawBlock)) {
            if (!session.target().accepts(Vars.editor.drawBlock)) session.choose(PaintLayer.of(Vars.editor.drawBlock));
            session.choose(Vars.editor.drawBlock);
        }
        root.setElement(pixels);
        dialog.invalidateHierarchy();
        canvas.requestKeyboard();
        canvas.requestScroll();
    }

    public void close() {
        canvas.input.cancel();
        back.remove();
        if (root.get() == pixels) {
            root.setElement(nativeLayout);
            dialog.invalidateHierarchy();
            dialog.validate();
        }
    }

    private void header(Table bar) {
        action(bar, "menu", Icon.menu, this::openMenu);
        String original = text("original");
        bar.button(original, Icon.terrainSmall, Styles.cleart, 22f, this::showOriginal)
            .name(prefix + "original").height(46f).margin(8f).padRight(5).tooltip(original)
            .update(button -> button.setText(Core.graphics.getWidth() < Scl.scl(720f) ? "" : original))
            .get().getLabelCell().padLeft(6f);
        action(bar, "save", Icon.save, dialog::save);
        action(bar, "undo", Icon.undo, () -> CanvasInput.history(false)).disabled(button -> !Vars.editor.canUndo());
        action(bar, "redo", Icon.redo, () -> CanvasInput.history(true)).disabled(button -> !Vars.editor.canRedo());
        bar.label(() -> Vars.editor.tags.get("name", "")).minWidth(0).growX().ellipsis(true).padLeft(12f);
        action(bar, "out", new BaseDrawable(Icon.add) {
            @Override
            public void draw(float x, float y, float width, float height) {
                Fill.crect(x, y + height * 0.37f, width, height * 0.26f);
            }
        }, () -> canvas.zoomAt(0.8f, canvas.getWidth() / 2f, canvas.getHeight() / 2f));
        bar.button("", Styles.cleart, canvas::fit).width(76f).height(46f).tooltip(text("fit"))
            .update(button -> button.setText(canvas.zoomPercent() + "%"));
        action(bar, "in", Icon.add, () -> canvas.zoomAt(1.25f, canvas.getWidth() / 2f, canvas.getHeight() / 2f));
        action(bar, "grid", Icon.grid, () -> canvas.grid = !canvas.grid).checked(button -> canvas.grid);
        action(bar, "tools", Icon.pencil, this::toggleTools).checked(button -> toolsCell.hasElement());
        action(bar, "materials", Icon.layers, this::togglePalette).checked(button -> paletteCell.hasElement());
    }

    private Cell<ImageButton> action(Table parent, String key, Drawable icon, Runnable clicked) {
        Cell<ImageButton> cell = parent.button(icon, Styles.squareTogglei, 23f, clicked).size(44f).name(prefix + key)
            .tooltip(text(key)).checked(button -> false);
        cell.get().getStyle().imageUpColor = Color.white;
        cell.get().getStyle().imageDisabledColor = Color.gray;
        return cell;
    }

    private void fitPanels() {
        if (Core.graphics.getWidth() < Scl.scl(800f)) {
            if (toolsCell.hasElement() && paletteCell.hasElement()) {
                togglePalette();
                restorePalette = true;
            }
        } else if (restorePalette) {
            togglePalette();
        }
    }

    private void toggleTools() {
        restorePalette = false;
        if (toolsCell.hasElement()) {
            toolsCell.setElement(null).width(0);
        } else {
            if (paletteCell.hasElement() && Core.graphics.getWidth() < Scl.scl(800f)) togglePalette();
            toolsCell.setElement(toolbox).width(208f);
        }
        pixels.invalidateHierarchy();
    }

    private void togglePalette() {
        restorePalette = false;
        if (paletteCell.hasElement()) {
            paletteCell.setElement(null).width(0);
        } else {
            if (toolsCell.hasElement() && Core.graphics.getWidth() < Scl.scl(800f)) toggleTools();
            paletteCell.setElement(palette).width(266f);
        }
        pixels.invalidateHierarchy();
    }

    private void buildTools() {
        tools.defaults().height(42f).growX().pad(1f);
        tool(PixelTool.pencil, Icon.pencilSmall);
        tool(PixelTool.eraser, Icon.eraserSmall);
        tool(PixelTool.line, Icon.lineSmall);
        tool(PixelTool.pick, Icon.pickSmall);
        tool(PixelTool.rectangle, shape(false));
        tool(PixelTool.ellipse, shape(true));
        tool(PixelTool.fill, Icon.fillSmall);
        tool(PixelTool.replace, Icon.refreshSmall);
        tool(PixelTool.select, Icon.resizeSmall);
        tool(PixelTool.wand, Icon.effectSmall);
        tools.button(text("pan"), Icon.moveSmall, Styles.clearTogglet, 20f, () -> session.choose(PixelTool.pan))
            .checked(button -> session.tool() == PixelTool.pan).colspan(2).row();
        tools.table(bar -> {
            action(bar, "smaller", Icon.left, () -> session.adjustRadius(-1)).disabled(button -> !session.canAdjustRadius(-1));
            bar.label(() -> text("brush") + " " + session.brushDiameter()).growX().color(Pal.accent).padLeft(5);
            action(bar, "larger", Icon.right, () -> session.adjustRadius(1)).disabled(button -> !session.canAdjustRadius(1));
        }).colspan(2).row();
        tools.button(text("square"), Styles.clearTogglet, () -> session.square = !session.square)
            .checked(button -> session.square);
        tools.button(text("solid"), Styles.clearTogglet, () -> session.filled = !session.filled)
            .checked(button -> session.filled).row();
        tools.button(text("mirrorX"), Styles.clearTogglet, () -> session.mirrorX = !session.mirrorX)
            .checked(button -> session.mirrorX);
        tools.button(text("mirrorY"), Styles.clearTogglet, () -> session.mirrorY = !session.mirrorY)
            .checked(button -> session.mirrorY).row();
        tools.add(text("selection"), Pal.accent).colspan(2).height(32f).padTop(5f).row();
        selectionAction("paint", session::paintSelection, false);
        selectionAction("erase", session::paintSelection, true);
        tools.row();
        selectionAction("copy", session::copy, false);
        selectionAction("cut", session::copy, true);
        tools.row();
        tools.button(text("paste"), Styles.clearTogglet, () -> session.choose(PixelTool.paste))
            .name(prefix + "paste").disabled(button -> !session.hasStamp()).checked(button -> session.tool() == PixelTool.paste);
        tools.button(text("cancel"), Styles.flatt, session::cancel)
            .disabled(button -> session.selectedCount() == 0 && session.tool() != PixelTool.paste).row();
        tools.table(bar -> {
            action(bar, "rotate", Icon.rotate, () -> session.transform(Transform.rotate)).disabled(button -> !session.hasStamp());
            action(bar, "flipX", Icon.flipX, () -> session.transform(Transform.flipX)).disabled(button -> !session.hasStamp());
            action(bar, "flipY", Icon.flipY, () -> session.transform(Transform.flipY)).disabled(button -> !session.hasStamp());
            action(bar, "invert", Icon.filters, session::invert);
        }).colspan(2);
    }

    private Drawable shape(boolean ellipse) {
        return new BaseDrawable() {
            @Override
            public void draw(float left, float bottom, float width, float height) {
                float previous = Lines.getStroke();
                Lines.stroke(Scl.scl(2f));
                if (ellipse) Lines.ellipse(left + width / 2f, bottom + height / 2f, width / 2f, 1f, 0.78f, 0f);
                else Lines.rect(left, bottom + height * 0.1f, width, height * 0.8f);
                Lines.stroke(previous);
            }
        };
    }

    private void tool(PixelTool tool, Drawable icon) {
        Cell<TextButton> cell = tools.button(text(tool.name()), icon, Styles.clearTogglet, 17f, () -> session.choose(tool))
            .name(prefix + tool.name()).width(94f).margin(6f).checked(button -> session.tool() == tool);
        var label = cell.get().getLabel();
        label.setWrap(false);
        if (label.getPrefWidth() > Scl.scl(62f)) label.setFontScale(Scl.scl(62f) / label.getPrefWidth());
        if (tool == PixelTool.eraser) {
            cell.disabled(button -> !session.target().canErase()).tooltip(text("eraseHint"));
            Image image = cell.get().find(element -> element instanceof Image);
            image.update(() -> image.setColor(session.target().canErase() ? Color.white : Color.gray));
        }
        if (tools.getCells().size % 2 == 0) tools.row();
    }

    private void selectionAction(String key, Boolc action, boolean remove) {
        var cell = tools.button(text(key), Styles.flatt, () -> action.get(remove))
            .name(prefix + key).disabled(button -> !session.canUseSelection(remove));
        if (remove) cell.tooltip(text("eraseHint"));
    }

    private void status(Table bar) {
        bar.marginLeft(10f).marginRight(10f);
        bar.label(() -> session.preview.width + " × " + session.preview.height).color(Color.lightGray).padRight(16f);
        bar.label(() -> Vars.editor.tiles().in(canvas.column, canvas.row) ? canvas.column + ", " + canvas.row : "")
            .color(Pal.accent).width(104f);
        bar.label(this::toolStatus).minWidth(0).growX().ellipsis(true);
        bar.label(this::selectionStatus).color(Color.sky).padLeft(8f);
    }

    private String toolStatus() {
        if (Time.millis() < protectedUntil) return "[accent]" + text("protected") + "[]";
        String target = text(session.target() == PaintLayer.blocks ? "objects" : session.target().name());
        if (session.target() != session.layer() && session.activeTool() != PixelTool.paste) {
            target += " / " + text(session.layer().name());
        }
        return text(session.activeTool().name()) + "  ·  " + target + "  ·  " + session.statusName();
    }

    private String selectionStatus() {
        if (Time.millis() < protectedUntil) return "";
        if (session.tool() == PixelTool.paste) return text("stampHint");
        if (session.selectedCount() > 0) return Core.bundle.format(prefix + "count", session.selectedCount());
        if (session.target() != PaintLayer.floor && session.target() != PaintLayer.overlay) return "";
        var tile = Vars.editor.tiles().get(canvas.column, canvas.row);
        if (tile == null || !tile.floor().isLiquid || tile.overlay() == Blocks.air) return "";
        return tile.floor().localizedName + " / " + tile.overlay().localizedName;
    }
}
