// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see features/customitems/LICENSE-LGPL-3.0.txt.
package com.vibeaddons.mixin.customitems;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.customitems.CustomItems;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Custom Items: the held-item name above the hotbar shows the custom name. Only the HUD's own name lookups are
 * changed (ItemStack.getHoverName stays real), so other modules still detect items by their real name.
 */
@Mixin(Hud.class)
public abstract class HudItemNameMixin {
   @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getHoverName()Lnet/minecraft/network/chat/Component;"))
   private Component vibeaddons$customHeldName(ItemStack stack, Operation<Component> original) {
      Component custom = CustomItems.customName(stack);
      return custom != null ? custom : original.call(stack);
   }
}
