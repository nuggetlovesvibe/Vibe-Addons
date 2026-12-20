package com.vibeaddons.mixin.core;

import com.vibeaddons.core.Feature;
import com.vibeaddons.features.autocommission.AutoClaimCommission;
import com.vibeaddons.features.autofish.AutoFish;
import com.vibeaddons.features.autosell.AutoSell;
import com.vibeaddons.features.bookcombine.AutoBookCombine;
import com.vibeaddons.features.experiments.AutoExperiment;
import com.vibeaddons.features.floor7.AutoI4;
import com.vibeaddons.features.fossil.AutoExcavator;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tabbing out opens the pause menu (vanilla "Pause on Lost Focus"), which stops auto features that need no
 * screen open (Auto Fish, the pigeon / excavator reopen steps). Skip that auto-pause while any of them is on.
 */
@Mixin(Minecraft.class)
public class PauseOnLostFocusMixin {
   @Inject(method = "pauseIfInactive", at = @At("HEAD"), cancellable = true)
   private void vibe$keepRunningUnfocused(CallbackInfo ci) {
      if (vibe$anyAutoOn()) ci.cancel();
   }

   private static boolean vibe$anyAutoOn() {
      for (Feature f : new Feature[]{AutoFish.INSTANCE, AutoExcavator.INSTANCE, AutoClaimCommission.INSTANCE,
            AutoExperiment.INSTANCE, AutoSell.INSTANCE, AutoBookCombine.INSTANCE, AutoI4.INSTANCE}) {
         if (f.isEnabled()) return true;
      }
      return false;
   }
}
