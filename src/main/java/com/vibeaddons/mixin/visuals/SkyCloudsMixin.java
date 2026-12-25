package com.vibeaddons.mixin.visuals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.customsky.CustomSky;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Sky: draws no clouds over our sky. The video setting itself isn't changed. */
@Mixin(GameRenderer.class)
public class SkyCloudsMixin {
   @WrapOperation(method = "extractOptions", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getCloudStatus()Lnet/minecraft/client/CloudStatus;"))
   private CloudStatus vibe$clouds(Options options, Operation<CloudStatus> original) {
      return CustomSky.hideClouds() ? CloudStatus.OFF : original.call(options);
   }
}
