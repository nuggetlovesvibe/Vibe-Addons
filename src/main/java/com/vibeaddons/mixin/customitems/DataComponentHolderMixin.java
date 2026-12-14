// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see features/customitems/LICENSE-LGPL-3.0.txt.
package com.vibeaddons.mixin.customitems;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.vibeaddons.features.customitems.CustomItems;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Items: armor trim, head texture and enchant glint overrides, read-time only. */
@Mixin(DataComponentHolder.class)
public interface DataComponentHolderMixin {
   @SuppressWarnings("unchecked")
   @ModifyReturnValue(method = "get", at = @At("RETURN"))
   private <T> T vibeaddons$customComponent(T original, DataComponentType<? extends T> type) {
      if ((Object)this instanceof ItemStack stack) {
         return (T)CustomItems.component(stack, type, original);
      }
      return original;
   }
}
