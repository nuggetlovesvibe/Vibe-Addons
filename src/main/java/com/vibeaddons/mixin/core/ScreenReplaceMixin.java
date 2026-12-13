package com.vibeaddons.mixin.core;

import com.vibeaddons.core.util.ContainerHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets a feature draw a container screen entirely itself (Terminal Solvers' custom menu). */
@Mixin(Screen.class)
public abstract class ScreenReplaceMixin {
   @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$replace(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
      if ((Object)this instanceof AbstractContainerScreen<?> s && ContainerHooks.replace(s, g, mouseX, mouseY)) {
         ci.cancel();
      }
   }
}
