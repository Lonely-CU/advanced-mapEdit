package example.dual;

import arc.util.Log;
import mindustryX.features.DebugUtil;

public final class XTemplateMod extends TemplateMod {
    private boolean metricsAvailable = true;

    @Override
    protected void logTimings(String modId) {
        super.logTimings(modId);
        if (!metricsAvailable) return;

        try {
            Log.info("@ previous logic=@ ns", modId, XMetrics.previousLogicNs());
        } catch (LinkageError missingApi) {
            metricsAvailable = false;
            Log.warn("@ disabled MindustryX metrics: @", modId, missingApi);
        }
    }

    private static final class XMetrics {
        static long previousLogicNs() {
            return DebugUtil.logicTime;
        }
    }
}
