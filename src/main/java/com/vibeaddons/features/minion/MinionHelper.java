package com.vibeaddons.features.minion;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Minion Helper: in a minion's menu, shows what its stored items are worth, how full it is, and its next upgrade cost if shown. */
public final class MinionHelper extends Feature {
   public static final MinionHelper INSTANCE = new MinionHelper();

   private MinionHelper() {
      super("minionhelper", "Minion Helper", "In a minion's menu, shows the bazaar value of its stored items and how full its storage is", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⚒";
   }

   static String coins(double v) {
      if (v >= 1e6) return String.format(Locale.ROOT, "%.2fm", v / 1e6);
      if (v >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return String.format(Locale.ROOT, "%.0f", v);
   }

   @Override
   public void init() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            if (!this.isEnabled() || !cs.getTitle().getString().contains("Minion")) return;
            double total = 0;
            int filled = 0, storage = 0;
            for (Slot slot : cs.getMenu().slots) {
               if (slot.container instanceof Inventory) continue;
               int i = slot.index;
               int r = i / 9, c = i % 9;
               // Storage area of the minion menu: rows 1-4, columns 3-7.
               if (r < 1 || r > 4 || c < 3 || c > 7) continue;
               ItemStack st = slot.getItem();
               String name = Skyblock.strip(st.getHoverName().getString());
               if (name.contains("Locked")) continue;
               storage++;
               if (st.isEmpty() || ItemData.id(st).isBlank()) continue;
               filled++;
               total += st.getCount() * ItemValue.unitPrice(ItemValue.priceKey(st), false);
            }
            if (storage == 0) return;
            String t = "§6Stored: §e" + coins(total) + " coins §8| §7" + filled + "/" + storage + " slots" + (filled >= storage ? " §c§lFULL" : "");
            int tw = Minecraft.getInstance().font.width(t) + 12;
            int x = (w - tw) / 2;
            Theme.panel(g, x, 4, tw, 16);
            g.text(Minecraft.getInstance().font, t, x + 6, 8, 0xFFFFFFFF, true);
         });
      });
   }
}
