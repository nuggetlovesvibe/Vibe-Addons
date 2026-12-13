package com.vibeaddons.mixin.custominventory;

import com.vibeaddons.features.custominventory.CustomInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Container screens call super.extractBackground (this) and then blit their texture: the custom panel goes in
 * between, and the texture blit itself is skipped by {@link GuiBlitMixin}.
 */
@Mixin(Screen.class)
public class ScreenBackgroundMixin {
   @Inject(method = "extractBackground", at = @At("TAIL"))
   private void vibe$customPanel(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
      Screen self = (Screen)(Object)this;
      if (CustomInventory.takenOver(self)) {
         return; // Leap Menu / Storage Overlay draw the whole screen themselves
      }
      if (CustomInventory.active(self) && self instanceof AbstractContainerScreen<?> s) {
         CustomInventory.drawPanel(s, g);
      }
   }
}
