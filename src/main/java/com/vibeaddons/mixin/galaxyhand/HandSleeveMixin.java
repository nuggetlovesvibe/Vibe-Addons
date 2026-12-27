package com.vibeaddons.mixin.galaxyhand;

import com.vibeaddons.features.galaxyhand.GalaxySeeThrough;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Leaves the sleeve layer off your first-person arm while the galaxy is see-through. */
@Mixin(AvatarRenderer.class)
public class HandSleeveMixin {
   @ModifyVariable(method = "renderHand", at = @At("HEAD"), argsOnly = true)
   private boolean vibe$noSleeveOnGlassArm(boolean sleeve) {
      return sleeve && !GalaxySeeThrough.hidesSleeve();
   }
}
