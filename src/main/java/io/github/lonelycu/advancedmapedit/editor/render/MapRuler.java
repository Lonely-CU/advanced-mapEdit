package io.github.lonelycu.advancedmapedit.editor.render;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.FontCache;
import arc.math.Mat;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.ui.layout.Scl;
import arc.struct.FloatSeq;
import arc.struct.Seq;
import arc.util.Strings;
import mindustry.Vars;
import mindustry.graphics.Pal;
import mindustry.ui.Fonts;

/** The map reports only the lines it actually draws. Both scales run in increasing map coordinates. */
public final class MapRuler {
    public static final float thickness = 30f;

    enum Mark {
        mirrorX("mirrorX"), mirrorY("mirrorY"), center("grid.center"), quarter("grid.quarters"),
        rising("ruler.rising"), falling("ruler.falling"), cell("grid.cells");

        final String key;
        final int bit = 1 << ordinal();

        Mark(String key) {
            this.key = key;
        }
    }

    private static final Mark[] marks = Mark.values();
    private final String bothDiagonals;
    private final String centerOrigin, cornerOrigin;
    private final String[] names = new String[marks.length];
    private final Vec2 mouse = new Vec2();
    private final Mat previous = new Mat(), transform = new Mat();
    final Axis horizontal = new Axis("X"), vertical = new Axis("Y");
    private final Readout readout = new Readout();
    private Axis hovered;
    private float scale;
    private boolean overMap;
    public boolean fromCorner;

    public MapRuler(String prefix) {
        centerOrigin = Core.bundle.get(prefix + "ruler.center.origin");
        cornerOrigin = Core.bundle.get(prefix + "ruler.corner.origin");
        bothDiagonals = Core.bundle.get(prefix + "grid.diagonals") + " \u00d7";
        for (Mark mark : marks) names[mark.ordinal()] = Core.bundle.get(prefix + mark.key);
    }

    void begin(PixelCanvas canvas, float originX, float originY, float mapWidth, float mapHeight, float scale) {
        this.scale = scale;
        Element hover = Core.scene.getHoverElement();
        boolean active = !Vars.mobile || Core.input.isTouched();
        overMap = active && hover == canvas;
        boolean overRuler = active && hover == canvas.parent;
        Core.scene.screenToStageCoordinates(mouse.set(Core.input.mouseX(), Core.input.mouseY()));
        boolean top = overRuler && mouse.y >= canvas.y + canvas.getHeight() && mouse.x >= canvas.x;
        boolean left = overRuler && mouse.x < canvas.x && mouse.y < canvas.y + canvas.getHeight();
        hovered = top ? horizontal : left ? vertical : null;
        horizontal.begin(canvas.x, canvas.getWidth(), originX, mapWidth, top || overMap ? mouse.x : Float.NaN);
        vertical.begin(canvas.y, canvas.getHeight(), originY, mapHeight, left || overMap ? mouse.y : Float.NaN);
    }

    void diagonals() {
        diagonal(Mark.rising, vertical.origin, vertical.span);
        diagonal(Mark.falling, vertical.origin + vertical.span, -vertical.span);
    }

    // Project each visible segment's upper and left endpoints, including when the map corners are offscreen.
    private void diagonal(Mark mark, float y, float dy) {
        float x = horizontal.origin, dx = horizontal.span;
        float first = Math.max(0f, (horizontal.start - x) / dx);
        float last = Math.min(1f, (horizontal.start + horizontal.length - x) / dx);
        float bottom = (vertical.start - y) / dy, top = (vertical.start + vertical.length - y) / dy;
        first = Math.max(first, Math.min(bottom, top));
        last = Math.min(last, Math.max(bottom, top));
        if (first > last) return;
        horizontal.mark(x + dx * (dy > 0 ? last : first), mark);
        vertical.mark(y + dy * first, mark);
        if (overMap) {
            float t = ((mouse.x - x) * dx + (mouse.y - y) * dy) / (dx * dx + dy * dy);
            if (t >= first && t <= last && Mathf.dst(mouse.x, mouse.y, x + t * dx, y + t * dy) <= Scl.scl(2f)) {
                horizontal.crossing |= mark.bit;
                vertical.crossing |= mark.bit;
            }
        }
    }

    void draw() {
        float size = Scl.scl(thickness);
        float x = horizontal.start, y = vertical.start;
        previous.set(Draw.trans());
        float scaleX = Fonts.def.getScaleX(), scaleY = Fonts.def.getScaleY();
        try {
            Fonts.def.getData().setScale(0.72f);
            Draw.color(Pal.darkOutline);
            Fill.crect(x - size, y + vertical.length, size, size);
            Draw.trans(transform.set(previous).translate(x, y + vertical.length));
            horizontal.draw(size);
            Draw.trans(transform.set(previous).translate(x, y).rotate(90f));
            vertical.draw(size);
            if (hovered != null) {
                Draw.trans(previous);
                drawHighlight();
                readout.draw(hovered);
            }
        } finally {
            Fonts.def.getData().setScale(scaleX, scaleY);
            Draw.trans(previous);
            Draw.reset();
        }
    }

    private void drawHighlight() {
        float position = hovered.start + hovered.at;
        Axis across = hovered == horizontal ? vertical : horizontal;
        float start = Math.max(across.start, across.origin);
        float end = Math.min(across.start + across.length, across.origin + across.span);
        Draw.color(Color.black, 0.65f);
        stripe(position, start, end, Scl.scl(4f));
        Draw.color(Pal.accent);
        stripe(position, start, end, Scl.scl(2f));
    }

    private void stripe(float position, float start, float end, float width) {
        float low = Math.max(hovered.start, position - width / 2f);
        float high = Math.min(hovered.start + hovered.length, position + width / 2f);
        if (hovered == horizontal) Fill.crect(low, start, high - low, end - start);
        else Fill.crect(start, low, end - start, high - low);
    }

    private void appendMarks(StringBuilder label, int kinds) {
        int diagonals = Mark.rising.bit | Mark.falling.bit;
        boolean both = (kinds & diagonals) == diagonals;
        for (Mark mark : marks) {
            if ((kinds & mark.bit) == 0 || (both && mark == Mark.falling)) continue;
            if (label.length() > 0) label.append(" \u00b7 ");
            label.append(both && mark == Mark.rising ? bothDiagonals : names[mark.ordinal()]);
        }
    }

    /** Keep the readout horizontal on both axes, on the side of the line with room. */
    private final class Readout {
        private final FontCache text = Fonts.def.newFontCache();
        private final StringBuilder details = new StringBuilder();
        private Axis axis;
        private boolean corner;
        private float value, width, height;
        private int kinds;

        private void layout(Axis next) {
            float coordinate = next.coordinate();
            if (axis == next && value == coordinate && corner == fromCorner && kinds == next.crossing) return;
            axis = next;
            value = coordinate;
            corner = fromCorner;
            kinds = next.crossing;
            float padding = Scl.scl(10f);
            text.clear();
            text.setColor(Pal.accent);
            Fonts.def.getData().setScale(0.94f);
            float offset = text.addText(axis.valueText(value), padding, -padding).width + Scl.scl(14f);
            Fonts.def.getData().setScale(0.76f);
            text.setColor(Color.lightGray);
            width = offset + text.addText(corner ? cornerOrigin : centerOrigin, padding + offset, -padding - Scl.scl(2f)).width;
            height = Scl.scl(36f);
            if (kinds != 0) {
                details.setLength(0);
                appendMarks(details, kinds);
                text.setColor(Color.white);
                width = Math.max(width, text.addText(details, padding, -height).width);
                height += Scl.scl(24f);
            }
            width += 2 * padding;
        }

        void draw(Axis next) {
            layout(next);
            float gap = Scl.scl(10f);
            float fit = Math.min(1f, Math.min((horizontal.length - 2 * gap) / width, (vertical.length - 2 * gap) / height));
            if (fit <= 0f) return;
            float x = horizontal.start + gap, y = vertical.start + vertical.length - gap;
            if (axis == horizontal) {
                x += axis.at;
                if (x + width * fit > axis.start + axis.length - gap) x -= width * fit + 2 * gap;
                x = Math.max(x, axis.start + gap);
            } else {
                y = axis.start + axis.at - gap;
                if (y - height * fit < axis.start + gap) y += height * fit + 2 * gap;
                y = Math.min(y, axis.start + axis.length - gap);
            }
            Draw.trans(transform.set(previous).translate(Math.round(x), Math.round(y)).scale(fit, fit));
            Draw.color(Color.black, 0.45f);
            Fill.crect(-2f, -height - 3f, width + 4f, height + 4f);
            Draw.color(Pal.darkestGray, 0.97f);
            Fill.crect(0f, -height, width, height);
            Draw.color(Pal.accent);
            Fill.crect(0f, -height, Scl.scl(3f), height);
            text.draw();
        }
    }

    final class Axis {
        private final String name;
        private final FloatSeq points = new FloatSeq();
        private final Seq<Mark> types = new Seq<>();
        private final Seq<Tick> ticks = new Seq<>();
        private final FontCache reading = Fonts.def.newFontCache();
        private final StringBuilder label = new StringBuilder();
        private float start, length, origin, span, zero, pointer, at;
        private boolean lastCorner;
        private float labelLeft, labelWidth, labelHeight, lastLength, lastValue = Float.NaN;
        private int lastKinds, crossing;

        Axis(String name) {
            this.name = name;
        }

        void begin(float start, float length, float origin, float span, float mousePosition) {
            this.start = start;
            this.length = length;
            this.origin = origin;
            this.span = span;
            zero = origin - start + (fromCorner ? 0 : span / 2f);
            pointer = mousePosition - start;
            crossing = 0;
            points.clear();
            types.clear();
        }

        void mark(float position, Mark type) {
            float local = position - start;
            if (local < -0.01f || local > length + 0.01f) return;
            points.add(Mathf.clamp(local, 0, length));
            types.add(type);
        }

        void draw(float size) {
            float low = Math.max(0f, origin - start), high = Math.min(length, origin + span - start);
            Draw.color(Pal.darkerGray);
            Fill.crect(0, 0, length, size);
            Draw.color(Pal.darkOutline);
            Fill.crect(low, 0, high - low, size);
            int major = tickStep();
            at = pick(major);
            boolean show = at >= low - 0.01f && at <= high + 0.01f && length > Scl.scl(24f);
            if (hovered == this && !show) hovered = null;
            if (show && overMap) layoutReading(at);
            else labelLeft = Float.NaN;
            drawTicks(low, high, major, size);
            drawMarks();
            if (show && overMap) drawReading(at, size);
            if (hovered == this) {
                Draw.color(Pal.accent);
                float half = Scl.scl(5f);
                Fill.tri(Math.max(0, at - half), half * 2, Math.min(length, at + half), half * 2, at, 0);
            }
        }

        private int tickStep() {
            float min = Scl.scl(54f) / scale;
            int base = 1;
            while (base * 10 < min) base *= 10;
            if (base >= min) return base;
            if (base * 2 >= min) return base * 2;
            return base * 5 >= min ? base * 5 : base * 10;
        }

        private float pick(int major) {
            if (Float.isNaN(pointer)) return Float.NaN;
            // Snap the ruler to tile edges even when the visible grid is sparse or disabled.
            float edge = origin - start;
            float position = overMap ? pointer : edge + Math.round((pointer - edge) / scale) * scale;
            float nearest = overMap ? Scl.scl(1.5f) : Math.min(Scl.scl(5f), Math.abs(pointer - position));
            float interval = major * scale;
            float tick = overMap ? zero + Math.round((pointer - zero) / interval) * interval : zero;
            if (Math.abs(pointer - tick) <= nearest) {
                position = tick;
                nearest = Math.abs(pointer - tick);
            }
            int kinds = 0;
            for (int i = 0; i < points.size; i++) {
                Mark type = types.get(i);
                if (overMap && (type == Mark.rising || type == Mark.falling)) continue;
                float p = points.get(i), distance = Math.abs(pointer - p);
                if (distance > nearest + 0.01f && Math.abs(position - p) > 0.01f) continue;
                if (Math.abs(position - p) > 0.01f) kinds = 0;
                kinds |= type.bit;
                position = p;
                nearest = Math.min(nearest, distance);
            }
            crossing |= kinds;
            return position;
        }

        private void drawTicks(float low, float high, int major, float size) {
            int minor = major % 5 == 0 ? major / 5 : 1;
            int first = (int)Math.ceil((low - zero) / (scale * minor)) * minor;
            int index = 0;
            for (int value = first; value * scale <= high - zero; value += minor) {
                float p = zero + value * scale;
                boolean numbered = value % major == 0;
                Color color = value == 0 ? Pal.accent : numbered ? Color.white : Color.gray;
                Draw.color(color);
                Fill.crect(Mathf.clamp(p - 0.5f, 0f, length - 1), 0, 1f, Scl.scl(numbered ? 9f : 5f));
                if (!numbered) continue;
                if (index == ticks.size) ticks.add(new Tick());
                Tick tick = ticks.get(index++);
                tick.set(value, color);
                float left = Mathf.clamp(p - tick.width / 2f, 0f, length - tick.width);
                float gap = Scl.scl(4f);
                if (tick.width > length || left < labelLeft + labelWidth + gap && left + tick.width > labelLeft - gap) continue;
                tick.text.setPosition(left, size - Scl.scl(4f));
                tick.text.draw();
            }
        }

        private void drawMarks() {
            for (int i = 0; i < points.size; i++) {
                float p = points.get(i);
                Mark type = types.get(i);
                if (type == Mark.cell) {
                    Draw.color(Color.lightGray);
                    Fill.crect(Mathf.clamp(p - 0.5f, 0, length - 1), 0, 1, Scl.scl(3f));
                } else {
                    Draw.color(type == Mark.mirrorX || type == Mark.mirrorY ? Color.sky : Pal.accent);
                    float half = Scl.scl(4f);
                    Fill.tri(Math.max(0, p - half), Scl.scl(7f), Math.min(length, p + half), Scl.scl(7f), p, 0);
                }
            }
        }

        private float coordinate() {
            return Math.round((at - zero) / scale * 100f) / 100f;
        }

        private String valueText(float value) {
            return name + (value > 0 && !fromCorner ? " +" : " ") + Strings.autoFixed(value, 2);
        }

        private void layoutReading(float position) {
            float value = coordinate();
            if (lastValue != value || lastKinds != crossing || length != lastLength || lastCorner != fromCorner) {
                label.setLength(0);
                label.append(valueText(value));
                appendMarks(label, crossing);
                reading.setColor(Color.black);
                float padding = Scl.scl(12f);
                var layout = reading.setText(label, 0, 0);
                if (layout.width > length - padding) {
                    float fontScale = Fonts.def.getScaleX();
                    Fonts.def.getData().setScale(fontScale * (length - padding) / layout.width);
                    layout = reading.setText(label, 0, 0);
                    Fonts.def.getData().setScale(fontScale);
                }
                labelWidth = Math.min(length, layout.width + padding);
                labelHeight = layout.height;
                lastValue = value;
                lastCorner = fromCorner;
                lastKinds = crossing;
                lastLength = length;
            }
            labelLeft = Mathf.clamp(position - labelWidth / 2f, 0f, length - labelWidth);
        }

        private void drawReading(float position, float size) {
            float pad = Scl.scl(6f);
            Draw.color(Pal.accent);
            Fill.crect(labelLeft, pad, labelWidth, size - pad);
            Fill.tri(Math.max(0, position - pad), pad, Math.min(length, position + pad), pad, position, 0);
            reading.setPosition(labelLeft + pad, (size + pad + labelHeight) / 2f);
            reading.draw();
        }
    }

    // Reuse at most one text layout per visible major tick, even during continuous panning.
    private static final class Tick {
        final FontCache text = Fonts.def.newFontCache();
        int value = Integer.MIN_VALUE;
        float width;

        void set(int next, Color color) {
            if (value == next) return;
            value = next;
            text.setColor(color);
            width = text.setText(String.valueOf(value), 0, 0).width;
        }
    }
}
