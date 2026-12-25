package com.vibeaddons.mixin.visuals;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.vibeaddons.features.helditemname.HeldItemName;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Hud.class)
public class HeldItemNameMixin {
   @WrapMethod(method = "extractSelectedItemName")
   private void vibe$heldName(GuiGraphicsExtractor g, Operation<Void> original) {
      if (!HeldItemName.INSTANCE.isEnabled()) {
         original.call(g);
         return;
      }
      if (HeldItemName.hidden()) {
         return;
      }
      g.pose().pushMatrix();
      try {
         HeldItemName.transform(g);
         original.call(g);
      } finally {
         g.pose().popMatrix();
      }
   }
}
