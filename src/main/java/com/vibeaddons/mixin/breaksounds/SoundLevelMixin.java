package com.vibeaddons.mixin.breaksounds;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.soundtoggles.SoundToggles;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sound Toggles: per-sound volume and pitch, applied as the engine reads them so the sound itself isn't changed. */
@Mixin(SoundEngine.class)
public class SoundLevelMixin {
   @WrapOperation(method = {"play", "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F"},
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getVolume()F"))
   private float vibe$volume(SoundInstance sound, Operation<Float> original) {
      return SoundToggles.volume(sound, original.call(sound));
   }

   @WrapOperation(method = "calculatePitch", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getPitch()F"))
   private float vibe$pitch(SoundInstance sound, Operation<Float> original) {
      return SoundToggles.pitch(sound, original.call(sound));
   }
}
