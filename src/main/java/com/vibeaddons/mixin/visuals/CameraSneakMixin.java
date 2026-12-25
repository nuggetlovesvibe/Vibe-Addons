package com.vibeaddons.mixin.visuals;

import com.vibeaddons.features.instantsneak.InstantSneak;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public class CameraSneakMixin {
   @Shadow
   private Entity entity;
   @Shadow
   private float eyeHeight;
   @Shadow
   private float eyeHeightOld;

   @Inject(method = "tick", at = @At("TAIL"))
   private void vibe$instantSneak(CallbackInfo ci) {
      if (this.entity != null && InstantSneak.INSTANCE.isEnabled()) {
         this.eyeHeight = this.entity.getEyeHeight();
         this.eyeHeightOld = this.eyeHeight;
      }
   }
}
