package com.vibeaddons.mixin.itemvalue;

import com.vibeaddons.features.itemvalue.EstimatedValue;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Estimated Item Value: which item the mod's own screens (Storage Overlay, Profile Viewer...) show a tooltip for. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class HoveredStackMixin {
   @Inject(method = "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V", at = @At("HEAD"))
   private void vibe$hoveredStack(Font font, ItemStack stack, int x, int y, CallbackInfo ci) {
      EstimatedValue.tooltipFor(stack);
   }
}
