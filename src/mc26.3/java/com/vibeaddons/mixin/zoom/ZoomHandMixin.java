package com.vibeaddons.mixin.zoom;

import com.vibeaddons.features.zoom.Zoom;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zoom: the first-person hand doesn't zoom with the view; it sinks and shrinks out of sight as you zoom in, gone at
 * full zoom, and comes back the same way when you let go.
 */
@Mixin(value = FirstPersonHandsAndItemsRenderer.class, priority = 900)
public abstract class ZoomHandMixin {
   @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
   private void vibe$hideHands(CallbackInfo ci) {
      if (Zoom.handHidden() >= 0.99F) {
         ci.cancel();
      }
   }

   @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
   private void vibe$sinkHand(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
      float p = Zoom.handHidden();
      if (p > 0.0F) {
         float e = p * p * (3.0F - 2.0F * p);
         pose.translate(0.0F, -0.9F * e, 0.15F * e);
         float s = 1.0F - 0.45F * e;
         pose.scale(s, s, s);
      }
   }
}
