package com.vibeaddons.mixin.core;

import com.vibeaddons.core.render.EmptyStands;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skips armor stands that would draw nothing (see {@link EmptyStands}), before any other work is done for them. */
@Mixin(EntityRenderDispatcher.class)
public class EmptyStandMixin {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
   //#if MC >= 26.3
   //$$ private <E extends Entity> void vibe$skipEmptyStand(E entity, Frustum frustum, double x, double y, double z, float pt, CallbackInfoReturnable<Boolean> cir) {
   //#else
   private <E extends Entity> void vibe$skipEmptyStand(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
   //#endif
      if (EmptyStands.nothingToDraw(entity)) {
         cir.setReturnValue(false);
      }
   }
}
