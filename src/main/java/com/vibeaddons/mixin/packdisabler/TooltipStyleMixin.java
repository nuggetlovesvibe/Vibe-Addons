package com.vibeaddons.mixin.packdisabler;

import com.vibeaddons.features.packdisabler.PackDisabler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Pack Disabler: vanilla tooltip frames instead of the SkyBlock pack's. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class TooltipStyleMixin {
   @ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true, require = 0)
   private Identifier vibeaddons$vanillaTooltip(Identifier style) {
      return PackDisabler.tooltipStyle(style);
   }
}
