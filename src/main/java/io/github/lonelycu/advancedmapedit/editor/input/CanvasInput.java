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
    private KeyCode panButton;
    private float lastX, lastY;

    public CanvasInput(PixelCanvas canvas, PixelSession session, Runnable menu) {
        this.canvas = canvas;
        this.session = session;
        this.menu = menu;
    }

    public void cancel() {
        pressed = null;
        panButton = null;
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
        if (pressed == null && panButton == null && (pointer == -1 || Vars.mobile)) canvas.leave();
    }

    @Override
    public boolean mouseMoved(InputEvent event, float localX, float localY) {
        if (pressed != null || panButton != null || !PixelEdits.ready()) return false;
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
        if (pointer != 0 || panButton != null || !PixelEdits.ready()) return false;
        if (pressed != null && button != KeyCode.mouseMiddle) return false;
        if (button != KeyCode.mouseLeft && button != KeyCode.mouseRight && button != KeyCode.mouseMiddle) return false;
        canvas.requestKeyboard();
        canvas.requestScroll();
        if (button == KeyCode.mouseRight && session.tool() == PixelTool.paste) {
            session.cancel();
            return false;
        }
        lastX = localX;
        lastY = localY;
        if (button == KeyCode.mouseMiddle || Core.input.keyDown(KeyCode.space) || session.tool() == PixelTool.pan) {
            panButton = button;
        } else {
            pressed = button;
            canvas.locate(localX, localY);
            session.begin(canvas.column, canvas.row, button == KeyCode.mouseRight, Core.input.alt());
        }
        return true;
    }

    @Override
    public void touchDragged(InputEvent event, float localX, float localY, int pointer) {
        if (pointer != 0) return;
        // Arc sends one drag per focus when both buttons are down. Consume the delta only once.
        if (panButton != null) {
            if (localX != lastX || localY != lastY) canvas.pan(localX - lastX, localY - lastY);
        } else if (pressed != null && session.drawing() && !canvas.onRuler(localX, localY)) {
            int previousColumn = canvas.column, previousRow = canvas.row;
            canvas.locate(localX, localY);
            if (session.activeTool() != PixelTool.eraser || canvas.column != previousColumn || canvas.row != previousRow) {
                session.trace(canvas.column, canvas.row, Core.input.shift());
            }
        }
        lastX = localX;
        lastY = localY;
    }

    @Override
    public void touchUp(InputEvent event, float localX, float localY, int pointer, KeyCode button) {
        if (pointer != 0) return;
        if (event.isTouchFocusCancel()) {
            cancel();
            return;
        }
        if (button == panButton) {
            touchDragged(event, localX, localY, pointer);
            panButton = null;
            return;
        }
        if (pressed != button) return;
        boolean commit = session.drawing() && canvas.hasKeyboard() && PixelEdits.ready();
        if (commit) {
            if (panButton == null && (localX != lastX || localY != lastY)) touchDragged(event, localX, localY, pointer);
            session.finish(Core.input.shift(), Core.input.ctrl());
        }
        pressed = null;
        session.cancelStroke();
        if (canvas.hit(localX, localY, true) == null) canvas.leave();
        else if (commit && panButton == null && !Vars.mobile && session.tool() == PixelTool.eraser) {
            session.trace(canvas.column, canvas.row, false);
        }
    }

    @Override
    public boolean scrolled(InputEvent event, float localX, float localY, float amountX, float amountY) {
        if (canvas.hit(localX, localY, true) == null || !PixelEdits.ready()) return false;
        canvas.zoomAt((float)Math.pow(1.22, -amountY), localX, localY);
        if (pressed != null || panButton != null) {
            lastX = localX;
            lastY = localY;
            return true;
        }
        return mouseMoved(event, localX, localY);
    }

    @Override
    public boolean keyDown(InputEvent event, KeyCode key) {
        if (!PixelEdits.ready()) return false;
        if (key == KeyCode.escape || key == KeyCode.back) {
            if (pressed != null || panButton != null) cancel();
            else if (!session.cancel()) menu.run();
            return true;
        }
        if (pressed != null || panButton != null) return updateConstraint(key);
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
                case l -> session.chooseBrushMode(PixelTool.line);
                case g -> session.choose(PixelTool.fill);
                case m -> session.choose(PixelTool.select);
                case w -> session.choose(PixelTool.wand);
                case u -> session.chooseBrushMode(PixelTool.rectangle);
                case o -> session.chooseBrushMode(PixelTool.ellipse);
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
        PixelTool mode = session.activeMode();
        if (mode != PixelTool.line && mode != PixelTool.rectangle && mode != PixelTool.ellipse) return false;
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
