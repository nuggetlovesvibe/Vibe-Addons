package com.vibeaddons.mixin.itemanimations;

import com.vibeaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every right-click the game handles, so a quick click (Hyperion spam) still shows the sword block. */
@Mixin(Minecraft.class)
public class StartUseItemMixin {
   @Inject(method = "startUseItem", at = @At("HEAD"), require = 0)
   private void vibe$onUse(CallbackInfo ci) {
      ItemAnimations.onUseItem();
   }
}
