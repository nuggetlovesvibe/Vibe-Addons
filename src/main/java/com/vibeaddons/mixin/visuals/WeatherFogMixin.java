package com.vibeaddons.mixin.visuals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vibeaddons.features.customweather.CustomWeather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Custom Weather: the grey sky and rain fog follow the chosen weather. */
@Mixin(AtmosphericFogEnvironment.class)
public class WeatherFogMixin {
   @WrapOperation(method = {"getBaseColor", "updateRainFogState"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
   private float vibe$rain(ClientLevel level, float partialTick, Operation<Float> original) {
      return CustomWeather.rain(original.call(level, partialTick));
   }

   @WrapOperation(method = "getBaseColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getThunderLevel(F)F"))
   private float vibe$thunder(ClientLevel level, float partialTick, Operation<Float> original) {
      return CustomWeather.thunder(original.call(level, partialTick));
   }
}
