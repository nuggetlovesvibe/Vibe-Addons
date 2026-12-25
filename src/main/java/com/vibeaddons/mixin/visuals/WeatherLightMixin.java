package com.vibeaddons.mixin.visuals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.customweather.CustomWeather;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Weather: sky, cloud and daylight colours darken with the chosen weather (client level only). */
@Mixin(targets = "net.minecraft.world.attribute.WeatherAttributes$WeatherAccess$1")
public class WeatherLightMixin {
   @WrapOperation(method = "rainLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getRainLevel(F)F"))
   private float vibe$rain(Level level, float partialTick, Operation<Float> original) {
      float real = original.call(level, partialTick);
      return level.isClientSide() ? CustomWeather.rain(real) : real;
   }

   @WrapOperation(method = "thunderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getThunderLevel(F)F"))
   private float vibe$thunder(Level level, float partialTick, Operation<Float> original) {
      float real = original.call(level, partialTick);
      return level.isClientSide() ? CustomWeather.thunder(real) : real;
   }
}
