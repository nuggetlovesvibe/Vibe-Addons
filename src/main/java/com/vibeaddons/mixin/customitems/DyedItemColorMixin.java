// Port of Skyblocker's Custom Items (https://github.com/SkyblockerMod/Skyblocker), LGPL-3.0: see features/customitems/LICENSE-LGPL-3.0.txt.
package com.vibeaddons.mixin.customitems;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.vibeaddons.features.customitems.CustomItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Items: custom and animated dye colours. */
@Mixin(DyedItemColor.class)
public abstract class DyedItemColorMixin {
   @ModifyReturnValue(method = "getOrDefault", at = @At("RETURN"))
   private static int vibeaddons$customDye(int original, @Local(argsOnly = true) ItemStack stack) {
      return CustomItems.dye(stack, original);
   }
}
