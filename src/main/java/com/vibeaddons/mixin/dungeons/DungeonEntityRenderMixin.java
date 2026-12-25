package com.vibeaddons.mixin.dungeons;

import com.vibeaddons.features.dungeons.BossDrops;
import com.vibeaddons.features.dungeons.LeapMenu;
import com.vibeaddons.features.dungeons.MageBeam;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides Mage beam sheep and, after a leap, the teammates you landed on. */
@Mixin(EntityRenderer.class)
public class DungeonEntityRenderMixin<T extends Entity> {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
   //#if MC >= 26.3
   //$$ private void vibe$dungeonHide(T entity, Frustum frustum, double x, double y, double z, float pt, CallbackInfoReturnable<Boolean> cir) {
   //#else
   private void vibe$dungeonHide(T entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
   //#endif
      if (MageBeam.hideEntity(entity) || LeapMenu.hidePlayer(entity) || BossDrops.HideWitherborn.hide(entity)) {
         cir.setReturnValue(false);
      }
   }
}
