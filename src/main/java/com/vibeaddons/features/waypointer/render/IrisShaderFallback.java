package com.vibeaddons.features.waypointer.render;

import com.vibeaddons.features.waypointer.config.WaypointerConfig;
import com.vibeaddons.features.waypointer.render.gpu.IrisBridge;

/** Whether box outlines move to the HUD because an Iris shader pack would hide world lines. */
final class IrisShaderFallback {

    private IrisShaderFallback() {
    }

    static boolean shouldUse(WaypointerConfig config) {
        // Boxes on a cached HUD would lag behind the world they mark.
        return config.irisShaderHudFallback() && !HudCaching.replacesHud(config)
                && IrisBridge.get().isShaderPackInUse();
    }
}
