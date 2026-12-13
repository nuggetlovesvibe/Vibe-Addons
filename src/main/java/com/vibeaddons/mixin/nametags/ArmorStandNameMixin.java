package com.vibeaddons.mixin.nametags;

import com.vibeaddons.features.dungeons.HideDungeonTags;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** ArmorStandRenderer overrides shouldShowName, so damage numbers and mob tags (armor stands) are hidden here. Render-only. */
@Mixin(ArmorStandRenderer.class)
public abstract class ArmorStandNameMixin {
   @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/decoration/ArmorStand;D)Z", at = @At("HEAD"), cancellable = true, require = 0)
   private void vibe$hideDungeonTags(ArmorStand entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
      if (HideDungeonTags.hide(entity)) {
         cir.setReturnValue(false);
      }
   }
}
