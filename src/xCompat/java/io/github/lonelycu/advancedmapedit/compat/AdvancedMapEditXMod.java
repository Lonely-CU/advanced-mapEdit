package io.github.lonelycu.advancedmapedit.compat;

import arc.util.Log;
import io.github.lonelycu.advancedmapedit.AdvancedMapEditMod;
import mindustryX.features.UIExt;

public final class AdvancedMapEditXMod extends AdvancedMapEditMod {
    private boolean useXNotice = true;

    @Override
    protected void showNotice(String message) {
        if (useXNotice) {
            try {
                XNotice.show(message);
                return;
            } catch (LinkageError missingApi) {
                useXNotice = false;
                Log.warn("advanced-mapEdit: using vanilla notifications (@)", missingApi);
            }
        }
        super.showNotice(message);
    }

    private static final class XNotice {
        static void show(String message) {
            UIExt.announce(message, 2f);
        }
    }
}
