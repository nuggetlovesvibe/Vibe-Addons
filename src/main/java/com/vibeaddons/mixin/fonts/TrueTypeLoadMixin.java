package com.vibeaddons.mixin.fonts;

import com.mojang.blaze3d.font.GlyphProvider;
import com.vibeaddons.core.font.VibeTtfProvider;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The mod's own TTF fonts load through {@link VibeTtfProvider}; everything else stays vanilla. */
@Mixin(TrueTypeGlyphProviderDefinition.class)
public abstract class TrueTypeLoadMixin {
   @Inject(method = "load", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$load(ResourceManager rm, CallbackInfoReturnable<GlyphProvider> cir) {
      TrueTypeGlyphProviderDefinition def = (TrueTypeGlyphProviderDefinition)(Object)this;
      if ("vibeaddons".equals(def.location().getNamespace())) {
         GlyphProvider p = VibeTtfProvider.tryLoad(rm, def);
         if (p != null) {
            cir.setReturnValue(p);
         }
      }
   }
}
