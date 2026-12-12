package com.vibeaddons.mixin.breaksounds;

import com.vibeaddons.core.util.SoundLog;
import com.vibeaddons.features.breaksounds.BreakSounds;
import com.vibeaddons.features.organdonor.OrganDonorMute;
import com.vibeaddons.features.soundtoggles.SoundToggles;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public class SoundManagerMixin {
   @Inject(method = "play", at = @At("HEAD"), cancellable = true)
   private void vibe$breakSound(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
      SoundLog.record(sound);
      com.vibeaddons.features.endermanferocity.EndermanFerocity.onSound(sound);
      if (SoundToggles.muted(sound) || OrganDonorMute.muted(sound) || BreakSounds.intercept(sound)) {
         cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
      }
   }

   @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
   private void vibe$breakSoundDelayed(SoundInstance sound, int delay, CallbackInfo ci) {
      SoundLog.record(sound);
      com.vibeaddons.features.endermanferocity.EndermanFerocity.onSound(sound);
      if (SoundToggles.muted(sound) || OrganDonorMute.muted(sound) || BreakSounds.intercept(sound)) {
         ci.cancel();
      }
   }
}
