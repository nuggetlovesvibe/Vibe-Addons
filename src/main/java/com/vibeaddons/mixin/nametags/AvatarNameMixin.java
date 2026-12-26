package com.vibeaddons.mixin.nametags;

import com.vibeaddons.features.dungeons.BigNames;
import com.vibeaddons.features.nametags.NametagTweaks;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AvatarRenderer.class)
public abstract class AvatarNameMixin {
   @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$showOwnName(Avatar entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
      if (BigNames.hidesTag(entity)) {
         cir.setReturnValue(false);
      } else if (NametagTweaks.showOwn(entity)) {
         cir.setReturnValue(true);
      }
   }
}
