package com.vibeaddons.mixin.visuals;

import com.vibeaddons.features.timechanger.TimeChanger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time Changer: the client's world clock, which only drives the sky and the light. */
//#if MC >= 26.3
//$$ @Mixin(net.minecraft.client.ClientClockManager.ClientClockInstance.class)
//#else
@Mixin(net.minecraft.client.ClientClockManager.class)
//#endif
public class ClockMixin {
   //#if MC >= 26.3
   //$$ @Inject(method = "totalTicks", at = @At("RETURN"), cancellable = true)
   //#else
   @Inject(method = "getTotalTicks", at = @At("RETURN"), cancellable = true)
   //#endif
   private void vibe$time(CallbackInfoReturnable<Long> cir) {
      if (TimeChanger.active()) {
         cir.setReturnValue(TimeChanger.ticks(cir.getReturnValueJ()));
      }
   }
}
