package com.vibeaddons.mixin.visuals;

import com.mojang.blaze3d.systems.RenderPass;
import com.vibeaddons.features.customsky.SkyPainter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Custom Sky: drawn after the solid blocks. Not later: name tag plates are drawn along with the mobs without leaving a
 * depth, so a sky drawn after them would paint over them.
 */
@Mixin(LevelRenderer.class)
public class SkyLateMixin {
   //#if MC >= 26.3
   //$$ @Inject(method = "executeSolid", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid(Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
   //$$ private void vibe$lateSky(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) RenderPass pass) {
   //$$    SkyPainter.drawWaiting(pass);
   //$$ }
   //#else
   @Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid()V"))
   private void vibe$lateSky(CallbackInfo ci) {
      SkyPainter.drawWaiting(Minecraft.getInstance().gameRenderer.mainRenderTarget());
   }
   //#endif
}
