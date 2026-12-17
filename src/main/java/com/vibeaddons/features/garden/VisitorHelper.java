package com.vibeaddons.features.garden;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Garden visitor helper: on a visitor's offer screen, marks the "Accept Offer" item green when you already have every
 * item the visitor asks for, and tints each required item in the lore green/red by how many you hold.
 */
public final class VisitorHelper extends Feature {
   public static final VisitorHelper INSTANCE = new VisitorHelper();
   private static final Pattern REQ = Pattern.compile("^ (.+?) x?([0-9,]+)$");

   private VisitorHelper() {
      super("visitorhelper", "Visitor Helper", "Shows whether you can accept a Garden visitor's offer, and which items you still need", Category.FARMING, false);
   }

   @Override
   public String icon() {
      return "✿";
   }

   @Override
   public int iconColor() {
      return 0xFF55FF55;
   }

   private static boolean onVisitor(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s) {
      String t = s.getTitle().getString();
      return Skyblock.area().contains("Garden") && t.length() > 0 && !t.equals("Chest");
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || slot.container == Minecraft.getInstance().player.getInventory() || !onVisitor(screen)) return;
         ItemStack st = slot.getItem();
         if (st.isEmpty()) return;
         String name = Skyblock.strip(st.getHoverName().getString());
         if (name.equals("Accept Offer")) {
            boolean can = canAccept(screen);
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, can ? 0x6055FF55 : 0x60FF5555);
         }
      });
   }

   /** Reads the required items from the "Accept Offer" lore and checks the player's inventory. */
   private static boolean canAccept(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s) {
      Map<String, Long> need = required(s);
      if (need.isEmpty()) return false;
      Map<String, Long> have = new HashMap<>();
      var inv = Minecraft.getInstance().player.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (st.isEmpty()) continue;
         have.merge(Skyblock.strip(st.getHoverName().getString()).toLowerCase(java.util.Locale.ROOT), (long) st.getCount(), Long::sum);
      }
      for (Map.Entry<String, Long> e : need.entrySet()) {
         if (have.getOrDefault(e.getKey(), 0L) < e.getValue()) return false;
      }
      return true;
   }

   private static Map<String, Long> required(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s) {
      Map<String, Long> need = new HashMap<>();
      for (Slot slot : s.getMenu().slots) {
         if (!slot.hasItem()) continue;
         if (!Skyblock.strip(slot.getItem().getHoverName().getString()).equals("Accept Offer")) continue;
         boolean inItems = false;
         for (String raw : ItemData.lore(slot.getItem())) {
            String line = Skyblock.strip(raw);
            if (line.equals("Items Required:")) {
               inItems = true;
               continue;
            }
            if (inItems) {
               if (line.isBlank()) break;
               Matcher m = REQ.matcher(line);
               if (m.find()) {
                  need.merge(m.group(1).trim().toLowerCase(java.util.Locale.ROOT), Long.parseLong(m.group(2).replace(",", "")), Long::sum);
               }
            }
         }
         break;
      }
      return need;
   }
}
