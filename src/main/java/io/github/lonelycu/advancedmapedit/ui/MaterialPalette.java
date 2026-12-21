package io.github.lonelycu.advancedmapedit.ui;

import arc.Core;
import arc.graphics.Color;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextButton.TextButtonStyle;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import io.github.lonelycu.advancedmapedit.editor.PixelSession;
import io.github.lonelycu.advancedmapedit.editor.tools.PaintLayer;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.Team;
import mindustry.gen.Icon;
import mindustry.gen.Tex;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;
import mindustry.world.Block;

import java.util.Locale;

final class MaterialPalette extends Table {
    private static final int[] colors = {
        0x1a1c2cff, 0x5d5d73ff, 0x94b0c2ff, 0xf4f4f4ff, 0x8c4a37ff, 0xe43b44ff, 0xff9036ff, 0xffd37fff,
        0x265c42ff, 0x38b764ff, 0xa7f070ff, 0x41a6f6ff, 0x3b5dc9ff, 0x6335a8ff, 0xb86fdbff, 0xff77a8ff
    };
    private final Table grid = new Table().top();
    private final Table configuration = new Table();
    private final Table sublayers = new Table();
    private final TextButtonStyle sublayerStyle = new TextButtonStyle(Styles.fullTogglet);
    private final Table filters = new Table();
    private final BuildingCategories categories;
    private final ScrollPane scroll = new ScrollPane(grid, Styles.smallPane);
    private final TextField search;
    private final PixelSession session;
    private final String prefix;
    private PaintLayer target;
    private PaintLayer groundTarget = PaintLayer.floor;
    private PaintLayer blockTarget = PaintLayer.blocks;
    private PaintLayer placementTarget = PaintLayer.building;
    private Block current;

    MaterialPalette(PixelSession session, String prefix) {
        super(Styles.black);
        this.session = session;
        this.prefix = prefix;
        categories = new BuildingCategories(prefix, 5);
        sublayerStyle.checkedFontColor = Pal.accent;
        top().margin(6f);
        table(tabs -> {
            tabs.defaults().growX().uniformX().height(38f);
            tabs.button(text("all"), Styles.clearTogglet, () -> session.choose(PaintLayer.all))
                .name(prefix + "all").margin(2f).checked(button -> target == PaintLayer.all).tooltip(text("target.all"));
            tabs.button(text("ground"), Styles.clearTogglet, () -> session.choose(groundTarget))
                .name(prefix + "ground").margin(2f).checked(button -> target == groundTarget);
            tabs.button(text("objects"), Styles.clearTogglet, () -> session.choose(blockTarget))
                .name(prefix + "objects").margin(2f).checked(button -> target == blockTarget || target == PaintLayer.team);
        }).growX().row();
        add(sublayers).growX().padTop(4f).row();
        table(row -> {
            var icon = row.image(() -> target == PaintLayer.team ? Core.atlas.white() : session.material().uiIcon)
                .size(30f).padLeft(4f).padRight(8f).get();
            row.update(() -> icon.setColor(target == PaintLayer.team ? Vars.editor.drawTeam.color : Color.white));
            row.label(this::materialName).color(Pal.accent).minWidth(0).growX().ellipsis(true);
        }).growX().height(44f).row();
        add(configuration).growX().row();
        add(filters).growX().row();
        search = field("", this::filter).name(prefix + "search").growX().height(42f).pad(4).get();
        search.setMessageText("@players.search");
        categories.onChange(() -> filter(search.getText()));
        row();
        scroll.setScrollingDisabledX(true);
        scroll.setOverscroll(false, false);
        add(scroll).minHeight(0).grow();
        update(this::refresh);
        refresh();
    }

    private String text(String key) {
        return Core.bundle.get(prefix + key);
    }

    private String materialName() {
        if (target == PaintLayer.team) return text("reassign") + " · " + session.materialName();
        if (session.layer() == PaintLayer.overlay && PaintLayer.isOverlayFloor(session.material())) {
            return text("overlayFloor") + " · " + session.materialName();
        }
        return session.materialName();
    }

    private void tab(PaintLayer option) {
        sublayers.button(text(option.name()), sublayerStyle, () -> session.choose(option))
            .name(prefix + option.name()).uniformX().growX().height(34f).margin(3f).tooltip(text("target." + option.name()))
            .checked(button -> target == option || (option == PaintLayer.building && target == PaintLayer.team));
    }

    private void rebuildSublayers() {
        sublayers.clear();
        if (target == PaintLayer.all) return;
        if (target == PaintLayer.floor || target == PaintLayer.overlay) {
            groundTarget = target;
            tab(PaintLayer.floor);
            tab(PaintLayer.overlay);
        } else {
            blockTarget = target == PaintLayer.team ? PaintLayer.building : target;
            tab(PaintLayer.blocks);
            tab(PaintLayer.building);
            tab(PaintLayer.wall);
        }
    }

    private void toggleTeams() {
        if (target == PaintLayer.team) {
            session.choose(placementTarget);
        } else {
            placementTarget = target;
            session.choose(PaintLayer.team);
        }
    }

    private void refresh() {
        if (session.target() != target) {
            target = session.target();
            rebuildSublayers();
            categories.clearFilter();
            filters.clearChildren();
            if (target == PaintLayer.all || target == PaintLayer.blocks || target == PaintLayer.building) filters.add(categories).growX();
            search.setText("");
            filter("");
            current = null;
        }
        Block block = session.material();
        if (current == block) return;
        current = block;
        configuration.clear();
        if (target == PaintLayer.team) {
            configuration.button(text("place"), Icon.leftSmall, Styles.flatt, 18f, this::toggleTeams)
                .name(prefix + "team").growX().height(34f).row();
        } else if (session.layer() == PaintLayer.building) {
            configuration.table(row -> {
                row.button(text("team"), Styles.squareTogglet, this::toggleTeams)
                    .name(prefix + "team").tooltip(text("target.team")).margin(2f).growX().height(34f);
                for (Team team : Team.baseTeams) teamButton(row, team, 27f);
                row.button(Icon.rightSmall, Styles.clearNonei, 22f, session::rotate)
                    .name(prefix + "direction").tooltip(text("direction")).size(32f)
                    .disabled(button -> !block.rotate).update(button -> {
                        button.getImage().setOrigin(arc.util.Align.center);
                        button.getImage().setRotation(block.rotate ? Vars.editor.rotation * 90f : 0f);
                        button.getImage().setColor(block.rotate ? Color.white : Color.gray);
                    });
            }).growX().row();
        }
        if (block.editorConfigurable) block.buildEditorConfig(configuration);
        if (block == Blocks.coloredFloor || block == Blocks.coloredWall) {
            configuration.table(swatches -> {
                for (int index = 0; index < colors.length; index++) {
                    int color = colors[index];
                    var button = swatches.button(Tex.whiteui, Styles.clearNoneTogglei, 24f, () -> {
                        block.lastConfig = color;
                        session.choose(block);
                    }).size(30f)
                        .checked(ignored -> block.lastConfig instanceof Integer value && value == color).get();
                    button.getStyle().imageUpColor = new Color(color);
                    if (index % 8 == 7) swatches.row();
                }
            }).padBottom(4f).row();
        }
        invalidateHierarchy();
    }

    private void teamButton(Table row, Team team, float size) {
        var button = row.button(Tex.whiteui, Styles.clearNoneTogglei, size - 10f, () -> {
            session.cancelStroke();
            Vars.editor.drawTeam = team;
        }).size(size).name(prefix + "team." + team.id).tooltip(team.localized() + " #" + team.id)
            .checked(ignored -> Vars.editor.drawTeam == team).get();
        button.getStyle().imageUpColor = team.color;
    }

    private void filter(String input) {
        if (target == PaintLayer.team) {
            grid.clear();
            String query = input.trim().toLowerCase(Locale.ROOT);
            int count = 0;
            for (Team team : Team.all) {
                if (!team.localized().toLowerCase(Locale.ROOT).contains(query) && !team.name.contains(query)
                    && !String.valueOf(team.id).equals(query)) continue;
                teamButton(grid, team, 41f);
                if (++count % 6 == 0) grid.row();
            }
            if (count == 0) grid.add("@none.found").padTop(12f);
        } else {
            categories.populate(grid, input, target, 5, session::choose, session::material);
        }
        scroll.setScrollY(0f);
    }
}
