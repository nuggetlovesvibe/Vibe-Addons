package com.vibeaddons.mixin.nametags;

import com.vibeaddons.features.nametags.NametagTweaks;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingNameMixin {
   @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$nametagRules(LivingEntity entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
      if (NametagTweaks.hideDinnerbone(entity) || com.vibeaddons.features.dungeons.HideDungeonTags.hide(entity)) {
         cir.setReturnValue(false);
      } else if (NametagTweaks.showOwn(entity)) {
         cir.setReturnValue(true);
      }
   }
}
