package com.vibeaddons.mixin.visuals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.customweather.CustomWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Weather: rain splashes and the rain sound follow the chosen weather. */
@Mixin(ClientLevel.class)
public class WeatherSplashMixin {
   @WrapOperation(method = "tickWeatherEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
   private float vibe$rain(ClientLevel level, float partialTick, Operation<Float> original) {
      return CustomWeather.rain(original.call(level, partialTick));
   }

   @WrapOperation(method = "tickWeatherEffects", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/multiplayer/ClientLevel;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
   private Biome.Precipitation vibe$kind(ClientLevel level, BlockPos pos, Operation<Biome.Precipitation> original) {
      return CustomWeather.precipitation(original.call(level, pos));
   }

   @WrapOperation(method = "tickWeatherEffects", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
   private void vibe$sound(ClientLevel level, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch, boolean delay, Operation<Void> original) {
      if (!CustomWeather.silent()) {
         original.call(level, pos, sound, source, volume, pitch, delay);
      }
   }
}
