package io.github.lonelycu.advancedmapedit.ui;

import arc.Core;
import arc.func.Cons;
import arc.func.Prov;
import arc.scene.Element;
import arc.scene.event.ChangeListener.ChangeEvent;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.scene.style.TextureRegionDrawable;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.Vars;
import mindustry.editor.MapEditorDialog;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.ui.Styles;
import mindustry.world.Block;
import mindustry.world.blocks.storage.CoreBlock;

import java.util.Locale;

final class BuildingCategories extends Table {
    private final String prefix;
    private Category selected;
    private Block beforeSearch;
    private Runnable changed;

    BuildingCategories(String prefix, int columns) {
        this.prefix = prefix;
        for (Category category : Category.all) {
            String name = category.name();
            button(Vars.ui.getIcon(name + "Small", name), Styles.clearNoneTogglei, 20f, () -> {
                selected = selected == category ? null : category;
                changed.run();
            }).name(prefix + "category." + name).tooltip(Core.bundle.get(prefix + "category." + name))
                .growX().height(32f).checked(button -> selected == category);
            if ((category.ordinal() + 1) % columns == 0) row();
        }
    }

    void onChange(Runnable listener) {
        changed = listener;
    }

    void clearFilter() {
        selected = null;
    }

    void populate(Table grid, String input, PaintLayer target, int columns, Cons<Block> choose, Prov<Block> current) {
        grid.clear();
        String query = input.trim().toLowerCase(Locale.ROOT);
        int count = 0;
        for (int pass = 0; pass < 2; pass++) {
            boolean showHeading = target == PaintLayer.overlay;
            for (Block block : Vars.content.blocks()) {
                if (!target.accepts(block) || !Core.atlas.isFound(block.uiIcon)) continue;
                boolean first = target == PaintLayer.overlay ? block.isOverlay() : block instanceof CoreBlock;
                if (first != (pass == 0)) continue;
                if (selected != null && (!block.hasBuilding() || block.category != selected)) continue;
                if (!block.localizedName.toLowerCase(Locale.ROOT).contains(query) && !block.name.contains(query)) continue;
                if (showHeading) {
                    if (count % columns != 0) grid.row();
                    String section = first ? "covers" : "overlayFloor";
                    grid.add(Core.bundle.get(prefix + section), Pal.accent).colspan(columns).left().pad(5f).row();
                    count = 0;
                    showHeading = false;
                }
                String tooltip = block.localizedName;
                if (block.hasBuilding()) tooltip += "  " + block.size + "×" + block.size;
                grid.button(new TextureRegionDrawable(block.uiIcon), Styles.clearNoneTogglei, 34f, () -> choose.get(block))
                    .size(47f).tooltip(tooltip).name(prefix + "block." + block.name)
                    .checked(button -> current.get() == block);
                if (++count % columns == 0) grid.row();
            }
        }
        if (count == 0) grid.add("@none.found").padTop(12f);
    }

    static void addToOriginal(MapEditorDialog dialog, String prefix) {
        TextField search = dialog.find("editor/search");
        if (search == null || !(search.parent instanceof Table header) || header.parent == null) return;
        ScrollPane pane = header.parent.find(element -> element instanceof ScrollPane);
        if (pane == null) return;
        Element original = pane.getWidget();
        Table filtered = new Table().top();
        BuildingCategories categories = new BuildingCategories(prefix, Vars.mobile ? 5 : 10);
        header.row().add(categories).colspan(2).growX();
        categories.onChange(() -> {
            if (categories.selected == null) {
                pane.setWidget(original);
            } else {
                categories.populate(filtered, search.getText(), PaintLayer.building, Vars.mobile ? 4 : 6,
                    block -> Vars.editor.drawBlock = block, () -> Vars.editor.drawBlock);
                if (pane.getWidget() != filtered) pane.setWidget(filtered);
            }
            pane.setScrollY(0f);
            pane.invalidateHierarchy();
        });
        search.addCaptureListener(event -> {
            if (event instanceof ChangeEvent) categories.beforeSearch = Vars.editor.drawBlock;
            return false;
        });
        search.changed(() -> {
            if (categories.selected != null) {
                Vars.editor.drawBlock = categories.beforeSearch;
                categories.changed.run();
            }
        });
    }
}
