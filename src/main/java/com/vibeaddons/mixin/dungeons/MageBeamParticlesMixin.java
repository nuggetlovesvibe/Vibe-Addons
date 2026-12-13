package com.vibeaddons.mixin.dungeons;

import com.vibeaddons.features.dungeons.MageBeam;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Server particles (the overload the particle packet uses) for Mage Beam. */
@Mixin(ClientLevel.class)
public class MageBeamParticlesMixin {
   @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)V", at = @At("HEAD"), cancellable = true)
   private void vibe$mageBeam(ParticleOptions p, boolean overrideLimiter, boolean alwaysShow, double x, double y, double z, double vx, double vy, double vz, CallbackInfo ci) {
      if (MageBeam.onParticle(p, x, y, z)) {
         ci.cancel();
      }
   }
}
