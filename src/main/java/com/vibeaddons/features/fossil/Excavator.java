package com.vibeaddons.features.fossil;

import com.vibeaddons.core.util.Skyblock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Shared Fossil Excavator screen checks. */
final class Excavator {
   static final String SCRAP = "SUSPICIOUS_SCRAP";

   private Excavator() {
   }

   static boolean isExcavator(Screen s) {
      return s instanceof AbstractContainerScreen<?> cs && Skyblock.strip(cs.getTitle().getString()).trim().equals("Fossil Excavator");
   }

   static boolean top(Slot slot) {
      var p = Minecraft.getInstance().player;
      return p != null && slot.container != p.getInventory();
   }

   static String name(ItemStack st) {
      return st.isEmpty() ? "" : Skyblock.strip(st.getHoverName().getString()).trim();
   }

   /** The menu before an excavation starts (scrap slot + "Start Excavator" button), not the dig board. */
   static boolean inStartMenu(Screen s) {
      if (!isExcavator(s)) {
         return false;
      }
      for (Slot slot : ((AbstractContainerScreen<?>) s).getMenu().slots) {
         if (top(slot) && name(slot.getItem()).equals("Start Excavator")) {
            return true;
         }
      }
      return false;
   }
}
