package com.vibeaddons.mixin.visuals;

import com.vibeaddons.features.customsky.CustomSky;
import com.vibeaddons.features.customweather.CustomWeather;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fog in the open air: Custom Sky's horizon colour and Custom Weather's haze. Water, lava and snow keep theirs. */
@Mixin(value = FogRenderer.class, priority = 900)
public class VisualFogMixin {
   @Inject(method = "setupFog", at = @At("RETURN"))
   private void vibe$visualFog(CallbackInfoReturnable<FogData> cir, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) Camera camera) {
      FogData d = cir.getReturnValue();
      if (d == null || camera.getFluidInCamera() != FogType.NONE && camera.getFluidInCamera() != FogType.ATMOSPHERIC) {
         return;
      }
      // Blindness and Darkness black out the fog; leave them alone.
      if (camera.entity() instanceof LivingEntity e && (e.hasEffect(MobEffects.BLINDNESS) || e.hasEffect(MobEffects.DARKNESS))) {
         return;
      }
      float[] c = CustomSky.fogColor();
      if (c != null) {
         d.color.set(c[0], c[1], c[2], d.color.w);
      }
      float haze = CustomWeather.hazeDistance();
      if (haze > 0.0F) {
         d.environmentalStart = Math.min(d.environmentalStart, haze * 0.1F);
         d.environmentalEnd = Math.min(d.environmentalEnd, haze);
      }
   }
}
