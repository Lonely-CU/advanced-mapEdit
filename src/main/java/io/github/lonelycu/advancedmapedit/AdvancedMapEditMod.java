package io.github.lonelycu.advancedmapedit;

import arc.Events;
import arc.util.Log;
import io.github.lonelycu.advancedmapedit.editor.EditorTools;
import mindustry.Vars;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.mod.Mod;
import mindustry.mod.Mods.LoadedMod;

public class AdvancedMapEditMod extends Mod {
    @Override
    public void init() {
        LoadedMod mod = Vars.mods.getMod(getClass());
        Log.info("Loaded @ via @", mod.name, getClass().getName());
        if (Vars.headless) return;

        Events.on(ClientLoadEvent.class, event ->
            EditorTools.install(mod, this::showNotice));
    }

    protected void showNotice(String message) {
        Vars.ui.showInfoFade(message, 2f);
    }
}
