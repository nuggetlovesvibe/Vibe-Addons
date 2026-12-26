package com.vibeaddons.features.croesus;

import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Croesus's list of runs: which are unopened, and which already had a Kismet Feather used. */
final class CroesusRuns {
   enum State {
      OPENED, UNOPENED, UNOPENED_NO_KISMET
   }

   private static final Pattern UNOPENED = Pattern.compile("(?i)^No Chests? Opened.*");
   private static final Pattern OPENED = Pattern.compile("(?i)^(Opened Chests?:.*|No more Chests? to open.*)");

   private CroesusRuns() {
   }

   /** Slot → state, empty when the menu isn't Croesus's list. */
   static Map<Integer, State> read(AbstractContainerScreen<?> s) {
      Map<Integer, State> out = new HashMap<>();
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) {
            continue;
         }
         State state = state(ItemData.lore(slot.getItem()));
         if (state != null) {
            out.put(slot.index, state);
         }
      }
      return out;
   }

   /**
    * State of a run from its lore, or null when it isn't a run. "Available Modifiers:" lists Kismet Feather and Dungeon
    * Chest Key, and a used one is struck through.
    */
   static State state(List<String> lore) {
      boolean unopened = false, modifiers = false, kismetLeft = false;
      for (String raw : lore) {
         String l = Skyblock.strip(raw).trim();
         if (OPENED.matcher(l).matches()) {
            return State.OPENED;
         }
         unopened |= UNOPENED.matcher(l).matches();
         modifiers |= l.startsWith("Available Modifiers");
         kismetLeft |= l.contains("Kismet Feather") && !raw.contains("§m");
      }
      return !unopened ? null : modifiers && !kismetLeft ? State.UNOPENED : State.UNOPENED_NO_KISMET;
   }
}
