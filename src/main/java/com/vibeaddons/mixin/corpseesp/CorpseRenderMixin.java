package com.vibeaddons.mixin.corpseesp;

import com.vibeaddons.features.corpseesp.CorpseEsp;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EntityRenderer.class})
public class CorpseRenderMixin<T extends Entity> {
   @Inject(
      method = {"shouldRender"},
      at = {@At("HEAD")},
      cancellable = true
   )
   //#if MC >= 26.3
   //$$ private void vibe$alwaysRenderCorpse(T var1, Frustum var2, double var3, double var5, double var7, float pt, CallbackInfoReturnable<Boolean> var9) {
   //#else
   private void vibe$alwaysRenderCorpse(T var1, Frustum var2, double var3, double var5, double var7, CallbackInfoReturnable<Boolean> var9) {
   //#endif
      if (CorpseEsp.isCorpse(var1)) {
         var9.setReturnValue(true);
      }
   }
}
