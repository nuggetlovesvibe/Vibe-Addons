package com.vibeaddons.mixin.particlehider;

import com.vibeaddons.features.particlehider.ParticleHider;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {
   @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
   private void vibe$hideType(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
      if (ParticleHider.hidden(options.getType()) || com.vibeaddons.features.blazeslayer.BlazeSlayer.clearView()) {
         cir.setReturnValue(null);
      }
   }

   @Inject(method = "add", at = @At("HEAD"), cancellable = true)
   private void vibe$hideAdded(Particle particle, CallbackInfo ci) {
      if (ParticleHider.hideAll() || particle instanceof TerrainParticle && ParticleHider.hideBlockBits()) {
         ci.cancel();
      }
   }
}
