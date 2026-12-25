package com.vibeaddons.mixin.scrolltooltips;

import com.vibeaddons.features.scrolltooltips.ScrollableTooltips;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Scrollable Tooltips: wraps the tooltip positioner so oversized tooltips are drawn at the scrolled offset. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class TooltipPositionMixin {
   @ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
   private ClientTooltipPositioner vibe$scrollTooltip(ClientTooltipPositioner original) {
      return (sw, sh, mx, my, tw, th) -> ScrollableTooltips.position(original.positionTooltip(sw, sh, mx, my, tw, th), sw, sh, tw, th);
   }
}
