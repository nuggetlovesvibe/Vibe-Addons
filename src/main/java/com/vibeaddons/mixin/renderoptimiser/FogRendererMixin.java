// Ported from quoi! 1.6.0 by jcnlk (https://github.com/jcnlk/quoi), GPL-3.0.
package com.vibeaddons.mixin.renderoptimiser;

import com.vibeaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Priority below Sodium's 1000, so our RETURN hook runs first: Sodium copies the fog distances for its terrain at the same
 * point, and at equal priority it took the copy before we cleared them. Above VisualFogMixin's 900, so no fog beats haze.
 */
@Mixin(value = FogRenderer.class, priority = 950)
public class FogRendererMixin {
   @ModifyVariable(method = "getBuffer", at = @At("HEAD"), ordinal = 0, argsOnly = true)
   private FogRenderer.FogMode vibe$disableFog(FogRenderer.FogMode value) {
      return RenderOptimiser.should(RenderOptimiser.c().disableFog) ? FogRenderer.FogMode.NONE : value;
   }

   /**
    * The fog distances themselves. The Nether (Crimson Isle) sets a very close environmental fog, and renderers that read
    * FogData directly (Sodium and friends) ignore the empty fog buffer above, so push every distance out of sight.
    */
   @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
   private void vibe$noFogDistances(CallbackInfoReturnable<FogData> cir) {
      FogData d = cir.getReturnValue();
      if (d != null && RenderOptimiser.should(RenderOptimiser.c().disableFog)) {
         float far = 1.0E7F;
         d.environmentalStart = far;
         d.environmentalEnd = far;
         d.renderDistanceStart = far;
         d.renderDistanceEnd = far;
         d.skyEnd = far;
         d.cloudEnd = far;
      }
   }
}
