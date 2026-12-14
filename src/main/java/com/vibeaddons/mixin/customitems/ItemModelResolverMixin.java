// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see features/customitems/LICENSE-LGPL-3.0.txt.
package com.vibeaddons.mixin.customitems;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.vibeaddons.features.customitems.CustomItems;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Items: per-item model override. */
@Mixin(ItemModelResolver.class)
public abstract class ItemModelResolverMixin {
   @ModifyExpressionValue(method = "appendItemLayers", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"), order = 900)
   private Object vibeaddons$customModel(Object original, @Local(argsOnly = true) ItemStack stack) {
      return CustomItems.itemModel(stack, original);
   }
}
