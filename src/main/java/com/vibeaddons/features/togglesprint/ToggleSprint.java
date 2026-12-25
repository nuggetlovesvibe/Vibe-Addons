package com.vibeaddons.features.togglesprint;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.SafeEvents;
import net.minecraft.client.Minecraft;

/** Toggle Sprint: always sprint while moving forward, as if the sprint key were held. */
public final class ToggleSprint extends Feature {
   public static final ToggleSprint INSTANCE = new ToggleSprint();

   private ToggleSprint() {
      super("togglesprint", "Toggle Sprint", "Always sprint when moving forward", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "»";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFAA;
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.options != null) {
            mc.options.keySprint.setDown(false);
         }
      }
   }

   @Override
   public void init() {
      SafeEvents.START_CLIENT_TICK.register(mc -> {
         if (this.isEnabled() && mc.player != null && mc.gui.screen() == null) {
            mc.options.keySprint.setDown(true);
         }
      });
   }
}
