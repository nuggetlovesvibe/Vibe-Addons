package com.vibeaddons.mixin.renderoptimiser;

import com.vibeaddons.features.renderoptimiser.RenderOptimiser;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hide nausea: the world wobble and the green overlay both scale with this blend factor, so 0 removes them.
 * The effect itself stays on the player, and the nether portal wobble (a separate value) is untouched.
 */
@Mixin(LivingEntity.class)
public class NauseaMixin {
   @Inject(method = "getEffectBlendFactor", at = @At("HEAD"), cancellable = true)
   private void vibe$hideNausea(Holder<MobEffect> effect, float partialTick, CallbackInfoReturnable<Float> cir) {
      if ((Object)this instanceof LocalPlayer && effect.equals(MobEffects.NAUSEA) && RenderOptimiser.should(RenderOptimiser.c().hideNausea)) {
         cir.setReturnValue(0.0F);
      }
   }
}
