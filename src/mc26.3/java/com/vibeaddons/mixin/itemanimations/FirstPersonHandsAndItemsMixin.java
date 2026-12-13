// Ported from quoi! 1.6.0 (Item Animations by Kyleen; quoi by jcnlk, https://github.com/jcnlk/quoi), GPL-3.0.
// Minecraft 26.3: held-item re-equip and swap bob moved from ItemInHandRenderer to FirstPersonHandsAndItems.
package com.vibeaddons.mixin.itemanimations;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.itemanimations.ItemAnimations;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonHandsAndItemsMixin {
   @Inject(method = "shouldInstantlyReplaceVisibleItem", at = @At("HEAD"), cancellable = true)
   private void vibe$reequip(ItemStack current, ItemStack next, LocalPlayer player, CallbackInfoReturnable<Boolean> cir) {
      if (!ItemAnimations.isMap(current) && !ItemAnimations.isMap(next) && ItemAnimations.disableReequip()) {
         cir.setReturnValue(true);
      }
   }

   @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
   private float vibe$bob(LocalPlayer player, float pt, Operation<Float> original) {
      if (ItemAnimations.isMap(player.getMainHandItem())) {
         return original.call(player, pt);
      }
      if (ItemAnimations.disableReequip() || ItemAnimations.disableSwingBob()) {
         return 1.0F;
      }
      return original.call(player, pt);
   }
}
