package io.github.lonelycu.advancedmapedit.editor.input;

import arc.Core;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.SceneEvent;
import io.github.lonelycu.advancedmapedit.editor.PixelSession;
import io.github.lonelycu.advancedmapedit.editor.operations.PixelEdits;
import io.github.lonelycu.advancedmapedit.editor.render.PixelCanvas;
import io.github.lonelycu.advancedmapedit.editor.selection.TileStamp.Transform;
import io.github.lonelycu.advancedmapedit.editor.tools.PixelTool;
import mindustry.Vars;

public final class CanvasInput extends InputListener {
    private final PixelCanvas canvas;
    private final PixelSession session;
    private final Runnable menu;
    private KeyCode pressed;
    private boolean panning;
    private float lastX, lastY;

    public CanvasInput(PixelCanvas canvas, PixelSession session, Runnable menu) {
        this.canvas = canvas;
        this.session = session;
        this.menu = menu;
    }

    public void cancel() {
        pressed = null;
        panning = false;
        session.cancelStroke();
    }

    public boolean captureCancel(SceneEvent event) {
        if (!(event instanceof InputEvent input) || input.type != InputEvent.InputEventType.touchDown
            || input.pointer != 0 || !session.drawing()) return false;
        if ((pressed == KeyCode.mouseLeft && input.keyCode == KeyCode.mouseRight)
            || (pressed == KeyCode.mouseRight && input.keyCode == KeyCode.mouseLeft)) {
            // Keep the original button's focus until release, without giving the second button a stroke.
            session.cancelStroke();
            input.cancel();
        }
        return false;
    }

    @Override
    public void enter(InputEvent event, float localX, float localY, int pointer, Element from) {
        canvas.requestScroll();
    }

    @Override
    public void exit(InputEvent event, float localX, float localY, int pointer, Element to) {
        if (pressed == null && (pointer == -1 || Vars.mobile)) canvas.leave();
    }

    @Override
    public boolean mouseMoved(InputEvent event, float localX, float localY) {
        if (pressed != null || !PixelEdits.ready()) return false;
        canvas.requestScroll();
        int previousColumn = canvas.column, previousRow = canvas.row;
        canvas.locate(localX, localY);
        if (previousColumn == canvas.column && previousRow == canvas.row
            && (!session.visiblePreview().isEmpty() || !session.eraserCursor().isEmpty())) return true;
        session.trace(canvas.column, canvas.row, false);
        return true;
    }

    @Override
    public boolean touchDown(InputEvent event, float localX, float localY, int pointer, KeyCode button) {
        if (pointer != 0 || pressed != null || !PixelEdits.ready()) return false;
        if (button != KeyCode.mouseLeft && button != KeyCode.mouseRight && button != KeyCode.mouseMiddle) return false;
        canvas.requestKeyboard();
        canvas.requestScroll();
        if (button == KeyCode.mouseRight && session.tool() == PixelTool.paste) {
            session.cancel();
            return false;
        }
        pressed = button;
        lastX = localX;
        lastY = localY;
        panning = button == KeyCode.mouseMiddle || Core.input.keyDown(KeyCode.space) || session.tool() == PixelTool.pan;
        if (!panning) {
            canvas.locate(localX, localY);
            session.begin(canvas.column, canvas.row, button == KeyCode.mouseRight, Core.input.alt());
        }
        return true;
    }

    @Override
    public void touchDragged(InputEvent event, float localX, float localY, int pointer) {
        if (pointer != 0 || pressed == null) return;
        if (panning) {
            canvas.pan(localX - lastX, localY - lastY);
            lastX = localX;
            lastY = localY;
        } else if (session.drawing()) {
            int previousColumn = canvas.column, previousRow = canvas.row;
            canvas.locate(localX, localY);
            if (session.activeTool() == PixelTool.eraser && canvas.column == previousColumn && canvas.row == previousRow) return;
            session.trace(canvas.column, canvas.row, Core.input.shift());
        }
    }

    @Override
    public void touchUp(InputEvent event, float localX, float localY, int pointer, KeyCode button) {
        if (pointer != 0 || pressed != button) return;
        boolean commit = !event.isTouchFocusCancel() && session.drawing() && canvas.hasKeyboard() && PixelEdits.ready();
        if (commit) {
            touchDragged(event, localX, localY, pointer);
            session.finish(Core.input.shift(), Core.input.ctrl());
        }
        cancel();
        if (canvas.hit(localX, localY, true) == null) canvas.leave();
        else if (commit && !Vars.mobile && session.tool() == PixelTool.eraser) session.trace(canvas.column, canvas.row, false);
    }

    @Override
    public boolean scrolled(InputEvent event, float localX, float localY, float amountX, float amountY) {
        if (pressed != null) return false;
        canvas.zoomAt((float)Math.pow(1.22, -amountY), localX, localY);
        return mouseMoved(event, localX, localY);
    }

    @Override
    public boolean keyDown(InputEvent event, KeyCode key) {
        if (!PixelEdits.ready()) return false;
        if (key == KeyCode.escape || key == KeyCode.back) {
            if (pressed != null) cancel();
            else if (!session.cancel()) menu.run();
            return true;
        }
        if (pressed != null) return updateConstraint(key);
        if (Core.input.ctrl()) {
            switch (key) {
                case z -> history(Core.input.shift());
                case y -> history(true);
                case s -> Vars.ui.editor.save();
                case g -> canvas.grid = !canvas.grid;
                case a -> session.selectAll();
                case d -> session.deselect();
                case i -> session.invert();
                case c -> session.copy(false);
                case x -> session.copy(true);
                case v -> session.choose(PixelTool.paste);
                default -> { return false; }
            }
        } else {
            switch (key) {
                case b -> session.choose(PixelTool.pencil);
                case e -> session.choose(PixelTool.eraser);
                case i -> session.choose(PixelTool.pick);
                case l -> session.choose(PixelTool.line);
                case g -> session.choose(PixelTool.fill);
                case m -> session.choose(PixelTool.select);
                case w -> session.choose(PixelTool.wand);
                case u -> session.choose(PixelTool.rectangle);
                case o -> session.choose(PixelTool.ellipse);
                case f -> session.paintSelection(false);
                case del, forwardDel, backspace -> session.paintSelection(true);
                case leftBracket -> session.adjustRadius(-1);
                case rightBracket -> session.adjustRadius(1);
                case r -> {
                    if (session.tool() == PixelTool.paste) session.transform(Transform.rotate);
                    else session.rotate();
                }
                case h -> session.transform(Transform.flipX);
                case v -> session.transform(Transform.flipY);
                default -> { return false; }
            }
        }
        if (canvas.hasKeyboard() && Vars.editor.tiles().in(canvas.column, canvas.row)) {
            session.trace(canvas.column, canvas.row, false);
        }
        return true;
    }

    @Override
    public boolean keyUp(InputEvent event, KeyCode key) {
        return updateConstraint(key);
    }

    private boolean updateConstraint(KeyCode key) {
        if ((key != KeyCode.shiftLeft && key != KeyCode.shiftRight) || !session.drawing() || !PixelEdits.ready()) return false;
        PixelTool tool = session.activeTool();
        if (tool != PixelTool.line && tool != PixelTool.rectangle && tool != PixelTool.ellipse) return false;
        session.trace(canvas.column, canvas.row, Core.input.shift());
        return true;
    }

    public static void history(boolean redo) {
        if (redo ? !Vars.editor.canRedo() : !Vars.editor.canUndo()) return;
        if (redo) Vars.editor.redo();
        else Vars.editor.undo();
        Vars.ui.editor.resetSaved();
    }
}
