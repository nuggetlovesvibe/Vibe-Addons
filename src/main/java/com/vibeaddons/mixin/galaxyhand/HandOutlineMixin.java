package com.vibeaddons.mixin.galaxyhand;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.vibeaddons.features.galaxyhand.HandOutline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Galaxy Hand outline once your hand is on screen. */
@Mixin(GameRenderer.class)
public class HandOutlineMixin {
   //#if MC >= 26.3
   //$$ @Inject(method = "render3dHud", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V", shift = At.Shift.AFTER))
   //$$ private void vibe$handOutline(CallbackInfo ci, @Local GpuTextureView handDepth) {
   //$$    HandOutline.draw(handDepth);
   //$$ }
   //#else
   @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V", shift = At.Shift.AFTER))
   private void vibe$handOutline(CallbackInfo ci) {
      HandOutline.draw(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView());
   }
   //#endif
}
