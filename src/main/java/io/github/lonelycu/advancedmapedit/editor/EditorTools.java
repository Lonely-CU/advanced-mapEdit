package io.github.lonelycu.advancedmapedit.editor;

import arc.Core;
import arc.func.Cons;
import io.github.lonelycu.advancedmapedit.ui.AdvancedWorkspace;
import mindustry.Vars;
import mindustry.gen.Icon;
import mindustry.maps.Map;
import mindustry.mod.Mods.LoadedMod;
import mindustry.ui.dialogs.EditorMapsDialog;

public final class EditorTools {
    private final EditorMapsDialog picker = new EditorMapsDialog() {
        @Override
        public void showMap(Map map) {
            openingFile = true;
            Vars.ui.editor.beginEditMap(map.file);
        }
    };
    private final String prefix;
    private boolean browsing, openingFile, returning;
    private AdvancedWorkspace workspace;

    private EditorTools(String modId) {
        prefix = modId + ".";
        String title = Core.bundle.get(prefix + "title");
        picker.title.setText(title);
        picker.shown(() -> browsing = true);
        picker.hidden(() -> {
            openingFile = false;
            Core.app.post(() -> browsing = false);
        });
        Vars.ui.menufrag.addButton(title, Icon.pencil, () -> {
            if (Vars.mods.hasContentErrors()) Vars.ui.showInfo("@mod.noerrorplay");
            else picker.show();
        });
        Vars.ui.maps.shown(() -> {
            browsing = false;
            returning = false;
        });
        Vars.ui.editor.shown(this::enter);
        Vars.ui.editor.hidden(this::exit);
    }

    private void enter() {
        if (!browsing && !returning) return;
        returning = false;
        if (openingFile) picker.hide();
        browsing = false;
        workspace = AdvancedWorkspace.attach(prefix);
    }

    private void exit() {
        if (workspace == null) return;
        workspace.close();
        workspace = null;
        returning = Vars.editor.width() > 0 && Vars.editor.height() > 0;
        if (!returning) Core.app.post(() -> {
            if (Vars.state.isMenu() && !Vars.ui.maps.isShown() && !picker.isShown()) picker.show();
        });
    }

    public static void install(LoadedMod mod, Cons<String> showNotice) {
        new EditorTools(mod.name);
        String sizeSetting = mod.name + "-show-map-size";
        String sizeMessage = mod.name + ".map-size";
        Vars.ui.settings.addCategory(mod.meta.displayName, table ->
            table.checkPref(sizeSetting, false));

        Vars.ui.editor.shown(() -> {
            if (!Core.settings.getBool(sizeSetting)) return;
            Core.app.post(() -> {
                if (!Vars.ui.editor.isShown() || Vars.editor.isLoading()) return;
                showNotice.get(Core.bundle.format(sizeMessage, Vars.editor.width(), Vars.editor.height()));
            });
        });
    }
}
