package com.vibeaddons.mixin.nametags;

import com.vibeaddons.features.nametags.NametagTweaks;
import net.minecraft.client.renderer.state.OptionsRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({OptionsRenderState.class})
public class NametagBackgroundMixin {
   @Inject(method = {"getBackgroundOpacity"}, at = {@At("HEAD")}, cancellable = true)
   private void vibe$tagBackground(float fallback, CallbackInfoReturnable<Float> cir) {
      float o = NametagTweaks.backgroundOpacity();
      if (o >= 0.0F) {
         cir.setReturnValue(o);
      }
   }
}
