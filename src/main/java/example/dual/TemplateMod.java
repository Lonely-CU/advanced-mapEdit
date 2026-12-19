package example.dual;

import arc.Core;
import arc.Events;
import arc.util.Log;
import arc.util.Time;
import mindustry.Vars;
import mindustry.core.PerfCounter;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.game.EventType.Trigger;
import mindustry.mod.Mod;
import mindustry.mod.Mods.LoadedMod;

public class TemplateMod extends Mod {
    private long lastSampleNs;

    @Override
    public void init() {
        LoadedMod mod = Vars.mods.getMod(getClass());
        Log.info("Loaded @ via @", mod.name, getClass().getName());
        if (Vars.headless) return;

        Events.on(ClientLoadEvent.class, event -> installClient(mod));
    }

    private void installClient(LoadedMod mod) {
        String setting = mod.name + "-timings";
        Vars.ui.settings.addCategory(mod.meta.displayName, table -> table.checkPref(setting, false));
        lastSampleNs = Time.nanos();
        Events.run(Trigger.afterGameUpdate, () -> {
            if (!Core.settings.getBool(setting)) return;
            long now = Time.nanos();
            if (now - lastSampleNs < 1_000_000_000L) return;
            lastSampleNs = now;
            logTimings(mod.name);
        });
    }

    protected void logTimings(String modId) {
        Log.info("@ render=@ ms, entities=@ ms", modId,
            PerfCounter.render.valueMs(), PerfCounter.entityUpdate.valueMs());
    }
}
