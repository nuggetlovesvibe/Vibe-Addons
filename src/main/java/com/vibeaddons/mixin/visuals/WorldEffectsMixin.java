package com.vibeaddons.mixin.visuals;

import com.vibeaddons.features.motionblur.MotionBlur;
import com.vibeaddons.features.screenfilters.ScreenFilters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Screen Filters and Motion Blur: after the world and its outlines, before the HUD. */
@Mixin(GameRenderer.class)
public class WorldEffectsMixin {
   //#if MC >= 26.3
   //$$ @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V", shift = At.Shift.AFTER))
   //#else
   @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V", shift = At.Shift.AFTER))
   //#endif
   private void vibe$worldEffects(CallbackInfo ci) {
      if (Minecraft.getInstance().level == null) {
         return;
      }
      MotionBlur.INSTANCE.render();
      ScreenFilters.INSTANCE.render();
   }
}
