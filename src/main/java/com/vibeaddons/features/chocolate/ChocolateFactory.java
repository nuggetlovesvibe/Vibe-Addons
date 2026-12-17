package com.vibeaddons.features.chocolate;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Chocolate Factory helper: in the Chocolate Factory menu, marks the rabbit upgrade that gives the most chocolate per
 * second for its cost in green, and flashes stray rabbits ("CLICK ME!") in gold so you don't miss them.
 */
public final class ChocolateFactory extends Feature {
   public static final ChocolateFactory INSTANCE = new ChocolateFactory();
   private static final Pattern COST = Pattern.compile("^([0-9,]+) Chocolate$");
   private static final Pattern GAIN = Pattern.compile("\\+([0-9,.]+) Chocolate per second");
   private int bestSlot = -1;
   private long bestAt;

   private ChocolateFactory() {
      super("chocolatefactory", "Chocolate Factory Helper", "Marks the best-value rabbit upgrade and highlights stray rabbits", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "🍫";
   }

   @Override
   public int iconColor() {
      return 0xFFAA5500;
   }

   private static boolean inFactory(AbstractContainerScreen<?> s) {
      return s.getTitle().getString().contains("Chocolate Factory");
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add((screen, g, slot) -> {
         if (!this.isEnabled() || !inFactory(screen) || slot.container == Minecraft.getInstance().player.getInventory() || !slot.hasItem()) return;
         if (System.currentTimeMillis() - this.bestAt > 500L) {
            this.bestAt = System.currentTimeMillis();
            this.bestSlot = best(screen);
         }
         String name = Skyblock.strip(slot.getItem().getHoverName().getString());
         if (name.contains("CLICK ME")) {
            boolean on = (System.currentTimeMillis() / 300) % 2 == 0;
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, on ? 0xA0FFAA00 : 0x50FFAA00);
         } else if (slot.index == this.bestSlot) {
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x6055FF55);
         }
      });
   }

   /** The upgrade slot with the lowest cost per extra chocolate/second. */
   private static int best(AbstractContainerScreen<?> s) {
      int best = -1;
      double bestRatio = Double.MAX_VALUE;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container == Minecraft.getInstance().player.getInventory() || !slot.hasItem()) continue;
         double[] cg = costGain(slot.getItem());
         if (cg == null) continue;
         double r = cg[0] / cg[1];
         if (r < bestRatio) {
            bestRatio = r;
            best = slot.index;
         }
      }
      return best;
   }

   private static double[] costGain(ItemStack st) {
      List<String> lore = ItemData.lore(st);
      double cost = -1, gain = -1;
      boolean afterCost = false;
      for (String raw : lore) {
         String l = Skyblock.strip(raw).trim();
         Matcher g = GAIN.matcher(l);
         if (g.find()) gain = Double.parseDouble(g.group(1).replace(",", ""));
         if (l.equals("Cost")) {
            afterCost = true;
            continue;
         }
         if (afterCost) {
            Matcher c = COST.matcher(l);
            if (c.find()) cost = Double.parseDouble(c.group(1).replace(",", ""));
            afterCost = false;
         }
      }
      return cost > 0 && gain > 0 ? new double[] {cost, gain} : null;
   }
}
