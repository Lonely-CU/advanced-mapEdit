package io.github.lonelycu.advancedmapedit.ui;

import arc.Core;
import arc.func.Boolc;
import arc.func.Floatc;
import arc.func.Intc;
import arc.func.Intp;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.scene.style.BaseDrawable;
import arc.scene.style.Drawable;
import arc.scene.ui.Image;
import arc.scene.ui.Label;
import arc.scene.ui.Slider;
import arc.scene.ui.TextButton;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.util.Strings;
import io.github.lonelycu.advancedmapedit.editor.render.PixelCanvas;
import io.github.lonelycu.advancedmapedit.settings.GridSettings;
import io.github.lonelycu.advancedmapedit.settings.GridSettings.Preset;
import io.github.lonelycu.advancedmapedit.settings.GridSettings.Stroke;
import mindustry.Vars;
import mindustry.gen.Icon;
import mindustry.gen.Tex;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;

/** Replaces the toolbox while the canvas previews the pending grid. */
final class GridPanel extends Table {
    private final String prefix;
    private final PixelCanvas canvas;
    private final boolean wasVisible;
    private final Table controls = new Table();
    private final Slider.SliderStyle sliderStyle = new Slider.SliderStyle();
    private boolean editGuides;

    GridPanel(String prefix, PixelCanvas canvas, Boolc close) {
        super(Styles.black);
        this.prefix = prefix;
        this.canvas = canvas;
        wasVisible = canvas.grid;
        canvas.grid = true;
        editGuides = canvas.gridSettings.preset == Preset.guides;
        sliderStyle.background = new BaseDrawable();
        sliderStyle.knobBefore = bar(Pal.accent, 0, 4);
        sliderStyle.knobAfter = bar(Pal.gray, 0, 4);
        sliderStyle.knob = bar(Pal.accent, 14, 18);
        sliderStyle.knobOver = sliderStyle.knobDown = bar(Color.white, 14, 18);
        margin(4f);
        table(header -> {
            header.button(Icon.grid, Styles.squareTogglei, 19f, () -> canvas.grid = !canvas.grid)
                .name(prefix + "grid.preview").checked(b -> canvas.grid).size(40f).tooltip(text("preview"));
            header.add(text("title"), Pal.accent).expandX();
            header.button(Icon.refresh, Styles.cleari, 20f, () -> {
                canvas.gridSettings = new GridSettings();
                editGuides = false;
                canvas.grid = true;
                rebuild();
            }).name(prefix + "grid.reset").size(40f).tooltip(text("reset"));
        }).growX().row();
        pane(Styles.smallPane, controls).scrollX(false).minHeight(0).grow().row();
        table(actions -> {
            actions.defaults().height(44f).uniformX().growX().pad(1f);
            actions.button("@cancel", Styles.flatt, () -> close.get(false)).name(prefix + "grid.cancel");
            actions.button("@editor.apply", Icon.ok, Styles.cleart, 17f, () -> close.get(true))
                .name(prefix + "grid.apply");
        }).growX();
        rebuild();
    }

    void finish(boolean apply) {
        if (apply) {
            canvas.gridSettings.save(prefix);
        } else {
            canvas.gridSettings = GridSettings.load(prefix);
            canvas.grid = wasVisible;
        }
    }

    private String text(String key) {
        return Core.bundle.get(prefix + "grid." + key);
    }

    private void rebuild() {
        GridSettings grid = canvas.gridSettings;
        controls.clear();
        controls.top().margin(4f);
        controls.defaults().growX();
        controls.table(choices -> {
            for (Preset preset : Preset.values()) {
                choices.button(button -> {
                    button.image(symbol(preset)).size(28f).padBottom(5f).row();
                    fit(button.add(text(preset.name())).get(), 50f);
                }, Styles.clearTogglet, () -> {
                    grid.preset = preset;
                    editGuides = preset == Preset.guides;
                    rebuild();
                }).name(prefix + "grid." + preset.name()).checked(grid.preset == preset)
                    .growX().uniformX().height(68f).pad(1f);
            }
        }).padBottom(5f).row();
        if (grid.preset == Preset.custom) {
            controls.table(layers -> {
                layers.defaults().growX().uniformX().height(36f).pad(1f);
                layer(layers, "cells", grid.cells, value -> grid.cells = value);
                layer(layers, "center", grid.center, value -> grid.center = value);
                layers.row();
                layer(layers, "quarters", grid.quarters, value -> grid.quarters = value);
                layer(layers, "diagonals", grid.diagonals, value -> grid.diagonals = value);
            }).row();
            if (grid.cells) {
                spacing("spacingX", () -> grid.spacingX, value -> grid.spacingX = value);
                spacing("spacingY", () -> grid.spacingY, value -> grid.spacingY = value);
            }
        }

        if (!grid.showCells()) editGuides = true;
        if (!grid.showGuides()) editGuides = false;
        if (grid.showCells() && grid.showGuides()) {
            controls.table(tabs -> {
                tabs.defaults().growX().uniformX().height(36f);
                styleTab(tabs, "cellStyle", false);
                styleTab(tabs, "guideStyle", true);
            }).padTop(8f).row();
        } else {
            controls.add(text(editGuides ? "guideStyle" : "cellStyle"), Pal.accent).left().height(36f).padTop(8f).row();
        }
        Stroke style = editGuides ? grid.guideStyle : grid.cellStyle;
        colorButton(style, false);
        slider("opacity", 1, 100, 1, style.opacity, value -> style.opacity = (int)value);
        slider("width", 1, 5, 0.5f, style.width, value -> style.width = value);
        slider("outline", 0, 3, 0.5f, style.outline, value -> style.outline = value);
        colorButton(style, true);
    }

    private void fit(Label label, float width) {
        label.setFontScale(Math.min(0.9f, Scl.scl(width) / label.getPrefWidth()));
    }

    private void layer(Table layers, String key, boolean enabled, Boolc set) {
        var button = layers.button(text(key), Styles.clearTogglet, () -> {
            set.get(!enabled);
            GridSettings grid = canvas.gridSettings;
            if (!grid.showCells() && !grid.showGuides()) set.get(true);
            rebuild();
        }).name(prefix + "grid." + key).checked(enabled).margin(2f).get();
        fit(button.getLabel(), 78f);
    }

    private void spacing(String key, Intp get, Intc set) {
        String name = prefix + "grid." + key;
        controls.table(row -> {
            fit(row.add(text(key)).left().expandX().get(), 76f);
            TextButton amount = new TextButton(String.valueOf(get.get()), Styles.flatt);
            Intc change = next -> {
                set.get(Mathf.clamp(next, 1, GridSettings.maxSpacing));
                amount.setText(String.valueOf(get.get()));
            };
            row.button(Icon.leftSmall, Styles.cleari, 16f, () -> change.get(get.get() - 1))
                .name(name + ".less").disabled(b -> get.get() <= 1).size(30f);
            amount.clicked(() -> Vars.ui.showTextInput(text(key), "1 – " + GridSettings.maxSpacing, 4,
                String.valueOf(get.get()), true, value -> change.get(Strings.parseInt(value, get.get()))));
            amount.getLabel().setFontScale(0.8f);
            row.add(amount).name(name).size(46f, 34f).margin(1f);
            row.button(Icon.rightSmall, Styles.cleari, 16f, () -> change.get(get.get() + 1))
                .name(name + ".more").disabled(b -> get.get() >= GridSettings.maxSpacing).size(30f);
        }).height(38f).row();
    }

    private void styleTab(Table tabs, String key, boolean guides) {
        var button = tabs.button(text(key), Styles.fullTogglet, () -> {
            editGuides = guides;
            rebuild();
        }).name(prefix + "grid." + key).checked(editGuides == guides).margin(2f).get();
        fit(button.getLabel(), 82f);
    }

    private void colorButton(Stroke style, boolean outline) {
        String key = outline ? "outlineColor" : "color";
        controls.button(button -> {
            fit(button.add(text(key)).expandX().left().get(), 92f);
            Image swatch = new Image(Tex.whiteui);
            swatch.update(() -> swatch.color.set(outline ? style.outlineColor : style.color));
            button.table(Styles.flatOver, frame -> frame.stack(new Image(Tex.alphaBg), swatch).pad(2f).grow())
                .size(48f, 26f);
            button.image(Icon.pencilSmall).size(16f).padLeft(8f);
        }, Styles.flatt, () -> Vars.ui.picker.show(new Color(outline ? style.outlineColor : style.color), outline, color -> {
            // The picker's HSV round trip can put an exact byte just below its integer value.
            int rgba = Color.packRgba(Math.round(color.r * 255f), Math.round(color.g * 255f),
                Math.round(color.b * 255f), Math.round(color.a * 255f));
            if (outline) style.outlineColor = rgba;
            else style.color = rgba | 0xff;
        })).name(prefix + "grid." + key).margin(7f).height(40f).padTop(4f).row();
    }

    private void slider(String key, float min, float max, float step, float value, Floatc change) {
        var title = controls.table().padTop(6f).get();
        controls.row();
        title.add(text(key)).left().expandX();
        var amount = title.add("", Pal.accent).fontScale(0.9f).get();
        Slider slider = new Slider(min, max, step, false, sliderStyle);
        slider.setValue(value);
        amount.setText(measurement(key, value));
        slider.moved(next -> {
            change.get(next);
            amount.setText(measurement(key, next));
        });
        controls.add(slider).name(prefix + "grid." + key).height(Vars.mobile ? 40f : 28f).row();
    }

    private String measurement(String key, float value) {
        return key.equals("opacity") ? (int)value + "%" : Strings.autoFixed(value, 1) + " px";
    }

    private Drawable bar(Color color, float width, float height) {
        var bar = new BaseDrawable() {
            @Override
            public void draw(float x, float y, float w, float h) {
                Draw.color(color);
                Fill.crect(x, y, w, h);
                Draw.color();
            }
        };
        bar.setMinWidth(Scl.scl(width));
        bar.setMinHeight(Scl.scl(height));
        return bar;
    }

    private Drawable symbol(Preset preset) {
        if (preset == Preset.custom) return Icon.filters;
        return new BaseDrawable() {
            @Override
            public void draw(float x, float y, float w, float h) {
                float previous = Lines.getStroke();
                Lines.stroke(Scl.scl(1.4f));
                Lines.rect(x, y, w, h);
                for (int step = 1; step < 4; step++) {
                    float dx = w * step / 4f, dy = h * step / 4f;
                    Lines.line(x + dx, y, x + dx, y + h);
                    Lines.line(x, y + dy, x + w, y + dy);
                }
                if (preset == Preset.guides) {
                    Lines.line(x, y, x + w, y + h);
                    Lines.line(x, y + h, x + w, y);
                }
                Lines.stroke(previous);
            }
        };
    }
}
