package io.github.lonelycu.advancedmapedit.ui;

import arc.Core;
import arc.func.Boolc;
import arc.graphics.Color;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.Touchable;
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
import io.github.lonelycu.advancedmapedit.editor.render.MapRuler;
import io.github.lonelycu.advancedmapedit.editor.render.PixelCanvas;
import io.github.lonelycu.advancedmapedit.editor.selection.TileStamp.Transform;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import io.github.lonelycu.advancedmapedit.editor.tools.PixelTool;
import io.github.lonelycu.advancedmapedit.settings.GridSettings;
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
    private final PixelCanvas canvas;
    private final MapRuler ruler;
    private final Cell<PixelCanvas> canvasCell;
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
        canvas = new PixelCanvas(session, this::openMenu, GridSettings.load(prefix));
        ruler = new MapRuler(prefix);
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
        pixels.addCaptureListener(event -> {
            if (event instanceof InputEvent input && input.type == InputEvent.InputEventType.keyDown
                && (input.keyCode == KeyCode.escape || input.keyCode == KeyCode.back)
                && toolsCell.get() instanceof GridPanel && !session.drawing()) {
                closeGridSettings(false);
                input.cancel();
            }
            return false;
        });
        Table viewport = pixels.table().grow().get();
        viewport.touchable = Touchable.enabled;
        canvasCell = viewport.add(canvas).grow();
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
        closeGridSettings(false);
        canvas.input.cancel();
        dialog.requestKeyboard();
        dialog.requestScroll();
        if (menu != null) menu.fireClick();
        else showOriginal();
    }

    private void showOriginal() {
        closeGridSettings(false);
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
        closeGridSettings(false);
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
            closeGridSettings(false);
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
        tools.defaults().growX().pad(1f);
        tool(PixelTool.pencil, Icon.pencilSmall);
        tool(PixelTool.eraser, Icon.eraserSmall);
        tool(PixelTool.pan, Icon.moveSmall);
        tool(PixelTool.pick, Icon.pickSmall);
        tool(PixelTool.fill, Icon.fillSmall);
        tool(PixelTool.replace, Icon.refreshSmall);
        tool(PixelTool.select, Icon.resizeSmall);
        tool(PixelTool.wand, Icon.effectSmall);
        tools.collapser(modes -> {
            brushMode(modes, PixelTool.pencil, Icon.pencilSmall, "B / E");
            brushMode(modes, PixelTool.line, Icon.lineSmall, "L");
            brushMode(modes, PixelTool.rectangle, shape(false), "U");
            brushMode(modes, PixelTool.ellipse, shape(true), "O");
        }, () -> session.tool().isBrush() || session.tool() == PixelTool.eraser)
            .name(prefix + "brushModes").colspan(2).row();
        tools.defaults().height(42f);
        tools.table(bar -> {
            action(bar, "smaller", Icon.left, () -> session.adjustRadius(-1)).disabled(button -> !session.canAdjustRadius(-1));
            bar.label(() -> text("brush") + " " + session.brushDiameter()).growX().color(Pal.accent).padLeft(5);
            action(bar, "larger", Icon.right, () -> session.adjustRadius(1)).disabled(button -> !session.canAdjustRadius(1));
        }).colspan(2).row();
        tools.defaults().height(Vars.mobile ? 42f : 33f);
        tools.button(text("square"), Styles.clearTogglet, () -> session.square = !session.square)
            .checked(button -> session.square);
        tools.button(text("solid"), Styles.clearTogglet, () -> session.filled = !session.filled)
            .checked(button -> session.filled).row();
        tools.button(text("mirrorX"), Styles.clearTogglet, () -> session.mirrorX = !session.mirrorX)
            .name(prefix + "mirrorX").checked(button -> session.mirrorX);
        tools.button(text("mirrorY"), Styles.clearTogglet, () -> session.mirrorY = !session.mirrorY)
            .name(prefix + "mirrorY").checked(button -> session.mirrorY).row();
        tools.add(text("selection"), Pal.accent).colspan(2).height(25f).padTop(3f).row();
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
        tools.defaults().height(42f);
        tools.table(bar -> {
            action(bar, "rotate", Icon.rotate, () -> session.transform(Transform.rotate)).disabled(button -> !session.hasStamp());
            action(bar, "flipX", Icon.flipX, () -> session.transform(Transform.flipX)).disabled(button -> !session.hasStamp());
            action(bar, "flipY", Icon.flipY, () -> session.transform(Transform.flipY)).disabled(button -> !session.hasStamp());
            action(bar, "invert", Icon.filters, session::invert);
        }).colspan(2).row();
        tools.add(text("helpers"), Pal.accent).colspan(2).height(25f).padTop(3f).row();
        tools.defaults().height(Vars.mobile ? 42f : 38f);
        tools.table(row -> {
            row.button(button -> {
                button.image(Icon.gridSmall).size(16f);
                button.add(text("grid")).padLeft(6f).expandX().left().fontScale(0.88f);
                button.add("Ctrl+G", Color.lightGray).fontScale(0.72f);
            }, Styles.clearTogglet, () -> canvas.grid = !canvas.grid)
                .name(prefix + "grid").margin(8f).grow().checked(button -> canvas.grid).tooltip(text("grid.preview"));
            row.button(Icon.settingsSmall, Styles.cleari, 19f, this::openGridSettings)
                .name(prefix + "grid.settings").width(38f).growY().tooltip(text("grid.title"));
        }).colspan(2).row();
        tools.table(row -> {
            row.button(button -> {
                button.image(rulerIcon()).size(16f);
                button.add(text("ruler")).padLeft(6f).fontScale(0.88f);
            }, Styles.clearTogglet, this::toggleRuler)
                .name(prefix + "ruler").margin(6f).width(78f).growY().checked(button -> canvas.ruler != null)
                .tooltip(text("ruler.hint"));
            rulerOrigin(row, "ruler.center", false);
            rulerOrigin(row, "ruler.corner", true);
        }).colspan(2).row();
    }

    private void rulerOrigin(Table row, String key, boolean corner) {
        var button = row.button(text(key), Styles.fullTogglet, () -> {
            ruler.fromCorner = corner;
            if (canvas.ruler == null) toggleRuler();
        }).name(prefix + key).checked(b -> ruler.fromCorner == corner).tooltip(text(key + ".hint"))
            .uniformX().grow().padLeft(2f).margin(2f).get();
        var label = button.getLabel();
        label.setFontScale(Math.min(0.88f, Scl.scl(47f) / label.getPrefWidth()));
        label.update(() -> label.setColor(canvas.ruler != null && ruler.fromCorner == corner ? Pal.accent : Color.lightGray));
    }

    private Drawable rulerIcon() {
        return new BaseDrawable() {
            @Override
            public void draw(float x, float y, float width, float height) {
                float previous = Lines.getStroke();
                Lines.stroke(Scl.scl(1.5f));
                Lines.rect(x, y + height * 0.2f, width, height * 0.6f);
                for (int i = 1; i <= 3; i++) {
                    float tick = x + width * i / 4f;
                    Lines.line(tick, y + height * 0.8f, tick, y + height * (i == 2 ? 0.45f : 0.6f));
                }
                Lines.stroke(previous);
            }
        };
    }

    private void toggleRuler() {
        canvas.input.cancel();
        canvas.leave();
        canvas.ruler = canvas.ruler == null ? ruler : null;
        float inset = canvas.ruler == null ? 0f : MapRuler.thickness;
        canvasCell.padTop(inset).padLeft(inset);
        canvas.parent.invalidateHierarchy();
        canvas.requestKeyboard();
    }

    private void openGridSettings() {
        canvas.input.cancel();
        toolsCell.setElement(new GridPanel(prefix, canvas, this::closeGridSettings));
        pixels.invalidateHierarchy();
        canvas.requestKeyboard();
    }

    private void closeGridSettings(boolean apply) {
        if (!(toolsCell.get() instanceof GridPanel panel)) return;
        panel.finish(apply);
        toolsCell.setElement(toolbox);
        pixels.invalidateHierarchy();
        if (Core.scene.getDialog() == dialog) canvas.requestKeyboard();
    }

    private void brushMode(Table modes, PixelTool mode, Drawable icon, String shortcut) {
        String key = mode == PixelTool.pencil ? "freehand" : mode.name();
        String title = text(key);
        modes.button(button -> {
            button.image(icon).size(18f).padBottom(4f).row();
            var label = button.add(title).get();
            label.setFontScale(Math.min(0.9f, Scl.scl(43f) / label.getPrefWidth()));
            label.update(() -> label.setColor(session.activeMode() == mode ? Pal.accent : Color.white));
        }, Styles.fullTogglet, () -> session.chooseBrushMode(mode))
            .name(prefix + key).tooltip(title + " (" + shortcut + ")").checked(button -> session.activeMode() == mode)
            .growX().uniformX().height(56f);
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
            .name(prefix + tool.name()).size(94f, Vars.mobile ? 42f : 37f).margin(6f)
            .checked(button -> tool == PixelTool.pencil ? session.tool().isBrush() : session.tool() == tool);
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
        if (toolsCell.get() instanceof GridPanel && canvas.gridTooDense()) return "[accent]" + text("grid.zoomIn") + "[]";
        String target = text(session.target() == PaintLayer.blocks ? "objects" : session.target().name());
        if (session.target() != session.layer() && session.activeTool() != PixelTool.paste) {
            target += " / " + text(session.layer().name());
        }
        String tool = text(session.activeTool().name());
        if (session.activeTool() == PixelTool.eraser && session.activeMode() != PixelTool.pencil) {
            tool += " / " + text(session.activeMode().name());
        }
        return tool + "  ·  " + target + "  ·  " + session.statusName();
    }

    private String selectionStatus() {
        if (Time.millis() < protectedUntil) return "";
        if (session.tool() == PixelTool.paste) return text("stampHint");
        if (session.selectedCount() > 0) return Core.bundle.format(prefix + "count", session.selectedCount());
        if (session.target() != PaintLayer.floor && session.target() != PaintLayer.overlay) return "";
        var tile = Vars.editor.tiles().get(canvas.column, canvas.row);
        if (tile == null || tile.overlay() == Blocks.air) return "";
        return tile.floor().localizedName + " / " + tile.overlay().localizedName;
    }
}
