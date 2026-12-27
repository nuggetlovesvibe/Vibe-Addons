package com.vibeaddons.mixin.visuals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.vibeaddons.features.customsky.CustomSky;
import com.vibeaddons.features.customsky.SkyPainter;
import com.vibeaddons.features.customweather.CustomWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Sky goes in place of the sky disc (or the End sky); the parts it covers are skipped. */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
   //#if MC < 26.3
   @Shadow
   @Final
   private RenderTarget renderTarget;
   //#endif

   @Inject(method = {"renderSkyDisc", "renderEndSky"}, at = @At("HEAD"), cancellable = true)
   //#if MC >= 26.3
   //$$ private void vibe$sky(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) RenderPass pass) {
   //#else
   private void vibe$sky(CallbackInfo ci) {
   //#endif
      if (!CustomSky.active()) {
         return;
      }
      ci.cancel();
      SkyPainter.prepare();
      // Vanilla's sun goes on top of our sky, so then it can't wait for the blocks (see SkyLateMixin).
      if (CustomSky.keepSun()) {
         //#if MC >= 26.3
         //$$ SkyPainter.drawWaiting(pass);
         //#else
         SkyPainter.drawWaiting(this.renderTarget);
         //#endif
      }
   }

   @Inject(method = {"renderSunriseAndSunset", "renderDarkDisc", "renderEndFlash"}, at = @At("HEAD"), cancellable = true)
   private void vibe$noSkyParts(CallbackInfo ci) {
      if (CustomSky.active()) {
         ci.cancel();
      }
   }

   @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
   private void vibe$noSun(CallbackInfo ci) {
      if (CustomSky.active() && !CustomSky.keepSun()) {
         ci.cancel();
      }
   }

   @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
   private float vibe$rain(ClientLevel level, float partialTick, Operation<Float> original) {
      return CustomWeather.rain(original.call(level, partialTick));
   }
}
