package com.vibeaddons.features.itemvalue;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Bazaar Orders: in your Bazaar orders menu, colours each order (green = best price, red = beaten, gold = filled) and
 * shows a panel with what they're worth and the price that would put a beaten one first again.
 */
public final class BazaarOrders extends Feature {
   public static final BazaarOrders INSTANCE = new BazaarOrders();
   static final String ID = "bazaarorders";

   private record Seen(BazaarOrder order, double[] top) {
   }

   private Object screen;
   private long at;
   private Map<Integer, Seen> orders = Map.of();

   private BazaarOrders() {
      super(ID, "Bazaar Orders", "In your Bazaar orders: marks best, beaten and filled orders, and shows their total worth and the price to beat", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⇅";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("mark", "Colour the orders", true)
         .toggle("panel", "Panel beside the menu", true));
   }

   private static boolean menu(AbstractContainerScreen<?> s) {
      return Skyblock.strip(s.getTitle().getString()).contains("Bazaar Orders");
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_PRE.add((s, g, slot) -> {
         if (slot.container instanceof Inventory || !this.isEnabled() || !Opts.b(ID, "mark", true) || !menu(s)) {
            return;
         }
         this.refresh(s);
         Seen o = this.orders.get(slot.index);
         if (o != null) {
            int c = o.order.done() ? 0xB0F59F00 : o.top == null ? 0 : o.order.beaten(o.top) ? 0xB0E03131 : 0xB02F9E44;
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, c);
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> cs) {
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
               try {
                  if (this.isEnabled() && Opts.b(ID, "panel", true) && menu(cs)) {
                     this.refresh(cs);
                     this.panel(cs, g);
                  }
               } catch (Throwable ignored) {
               }
            });
         }
      });
   }

   private void refresh(AbstractContainerScreen<?> s) {
      long now = System.currentTimeMillis();
      if (s == this.screen && now - this.at < 500L) {
         return;
      }
      this.screen = s;
      this.at = now;
      Map<Integer, Seen> out = new HashMap<>();
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || slot.getItem().isEmpty()) {
            continue;
         }
         List<String> lore = new ArrayList<>();
         for (String l : ItemData.lore(slot.getItem())) {
            lore.add(Skyblock.strip(l));
         }
         BazaarOrder o = BazaarOrder.read(Skyblock.strip(slot.getItem().getHoverName().getString()), lore);
         if (o != null) {
            out.put(slot.index, new Seen(o, top(o.name())));
         }
      }
      this.orders = out;
   }

   private static double[] top(String name) {
      double[] t = ItemValue.topOrders(ItemValue.idByName(name));
      for (String id : BazaarOrder.bookIds(name)) {
         t = t == null ? ItemValue.topOrders(id) : t;
      }
      return t;
   }

   private void panel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (this.orders.isEmpty()) {
         return;
      }
      double sell = 0;
      double buy = 0;
      double coins = 0;
      double items = 0;
      List<String> beaten = new ArrayList<>();
      for (Seen x : this.orders.values()) {
         BazaarOrder o = x.order;
         if (o.sell()) {
            sell += o.open();
         } else {
            buy += o.open();
         }
         coins += o.coinsToClaim();
         items += o.itemsToClaim() * o.unit();
         if (o.beaten(x.top)) {
            double next = o.sell() ? x.top[0] - 0.1 : x.top[1] + 0.1;
            beaten.add((o.sell() ? "§6Sell " : "§aBuy ") + "§f" + o.name() + " §7→ §e" + String.format(Locale.ROOT, "%,.1f", next));
         }
      }
      List<String> l = new ArrayList<>();
      l.add("§6§lBazaar Orders");
      if (sell > 0) l.add("§7Selling: §6" + ItemValue.shortNum(sell));
      if (buy > 0) l.add("§7Buying: §6" + ItemValue.shortNum(buy));
      if (coins > 0) l.add("§7Coins to claim: §a" + ItemValue.shortNum(coins));
      if (items > 0) l.add("§7Items to claim: §a" + ItemValue.shortNum(items));
      l.add("§eTotal: §6" + ItemValue.shortNum(sell + buy + coins + items));
      if (!beaten.isEmpty()) {
         l.add("§cBeaten §8(price to be first)");
         l.addAll(beaten.subList(0, Math.min(10, beaten.size())));
      }
      l.add("§8Bazaar prices can be a minute old");
      Font font = Minecraft.getInstance().font;
      int w = 0;
      for (String x : l) {
         w = Math.max(w, Fonts.width(font, x));
      }
      w += 12;
      int x = ContainerHooks.left(s) - w - 6;
      if (x < 2) {
         x = Math.min(s.width - w - 2, ContainerHooks.left(s) + s.imageWidth + 6);
      }
      int y = ContainerHooks.top(s);
      Theme.panel(g, x, y, w, l.size() * 10 + 9);
      for (int i = 0; i < l.size(); i++) {
         Fonts.text(g, font, l.get(i), x + 6, y + 5 + i * 10, 0xFFFFFFFF, true);
      }
   }
}
