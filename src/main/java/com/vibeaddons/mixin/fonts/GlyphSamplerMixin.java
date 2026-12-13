package com.vibeaddons.mixin.fonts;

import com.vibeaddons.core.font.VibeGlyphAtlas;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GUI text hardcodes a nearest sampler; glyphs from our atlas pages use trilinear instead. */
@Mixin(GlyphRenderState.class)
public abstract class GlyphSamplerMixin {
   @Inject(method = "textureSetup", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$sampler(CallbackInfoReturnable<TextureSetup> cir) {
      var view = ((GlyphRenderState)(Object)this).renderable().textureView();
      if (VibeGlyphAtlas.ours(view)) {
         cir.setReturnValue(TextureSetup.singleTextureWithLightmap(view, VibeGlyphAtlas.sampler()));
      }
   }
}
