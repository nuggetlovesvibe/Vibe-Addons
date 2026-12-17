package com.vibeaddons.mixin.itemanimations;

import com.vibeaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The exact moment the use key (right-click) goes down or up, straight from the input event,
 * so the 1.8 sword block starts and stops with the key instead of waiting for a game tick.
 */
@Mixin(KeyMapping.class)
public abstract class UseKeyMixin {
   @Shadow
   public abstract boolean isDown();

   @Inject(method = "setDown", at = @At("HEAD"))
   private void vibe$useKey(boolean down, CallbackInfo ci) {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.options == null || (Object)this != mc.options.keyUse || down == this.isDown()) {
         return;
      }
      if (down) {
         ItemAnimations.onUsePressed();
      } else {
         ItemAnimations.onUseReleased();
      }
   }
}
