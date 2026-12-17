package com.vibeaddons.mixin.fonts;

import com.vibeaddons.core.ui.Fonts;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the in-game HUD drawing, so HUD text uses the HUD font setting (menus keep the menu font). */
@Mixin(Gui.class)
public class GuiFontMixin {
   @Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
   private void vibe$hudFontOn(CallbackInfo ci) {
      Fonts.hudPass(true);
   }

   @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
   private void vibe$hudFontOff(CallbackInfo ci) {
      Fonts.hudPass(false);
   }
}
