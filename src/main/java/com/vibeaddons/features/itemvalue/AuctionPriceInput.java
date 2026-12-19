package com.vibeaddons.features.itemvalue;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemListCalc;
import com.vibeaddons.features.signcalc.SignCalculator;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Auction Price Input: on the auction price sign ("Your auction / starting bid"), a panel with the item's lowest BIN
 * and one-click buttons that fill in the lowest BIN or an undercut of it. Typing short forms like 10m, 2.5k or maths
 * (1.5m*3) works too; the sign gets the plain number when it closes.
 */
public final class AuctionPriceInput extends Feature {
   public static final AuctionPriceInput INSTANCE = new AuctionPriceInput();
   static final String ID = "auctionpriceinput";
   private static final String[] MODES = {"Percent", "Fixed amount"};
   /** The item in the Create Auction menu (slot 13), and when it was last seen. */
   private ItemStack item = ItemStack.EMPTY;
   private long itemAt;

   private AuctionPriceInput() {
      super(ID, "Auction Price Input", "A proper price box for auctions: shows the item's lowest BIN with one-click LBIN / undercut buttons, and understands 10m / 2.5k input", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD700;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("mode", "Undercut mode", MODES, 0)
         .slider("pct", "Undercut percent", 0, 20, 0.5, 1, v -> String.format(Locale.ROOT, "%.1f%%", v))
         .slider("fixed", "Undercut amount", 0, 1000, 1, 1, v -> (int) v + "k")
         .toggle("close", "Close the sign after clicking a price button", true));
   }

   private static double undercut(double lbin) {
      double v = Opts.i(ID, "mode", 0) == 1 ? lbin - Opts.n(ID, "fixed", 1) * 1000 : lbin * (1 - Opts.n(ID, "pct", 1) / 100.0);
      return Math.max(1, Math.floor(v));
   }

   private double lbin() {
      if (this.item.isEmpty()) {
         return 0;
      }
      String key = ItemValue.priceKey(this.item);
      return key == null ? 0 : ContainerValue.price(this.item, key, ContainerValue.Cfg.get());
   }

   private static boolean auctionMenu(String title) {
      return title.contains("Create BIN Auction") || title.contains("Create Auction");
   }

   private boolean isAuctionSign(String[] lines) {
      if (lines == null) {
         return false;
      }
      for (int i = 1; i < lines.length; i++) {
         String l = Skyblock.strip(lines[i]).toLowerCase(Locale.ROOT);
         if (l.contains("auction") || l.contains("starting bid") || l.contains("bid")) {
            return true;
         }
      }
      return false;
   }

   /** Typed text as a number: plain digits, 10m / 2.5k, or maths. Null when it isn't one. */
   static Long typed(String text) {
      String t = text == null ? "" : text.trim().replace(",", "").toLowerCase(Locale.ROOT);
      if (t.isEmpty()) {
         return null;
      }
      if (t.matches("\\d+")) {
         try {
            return Long.parseLong(t);
         } catch (NumberFormatException e) {
            return null;
         }
      }
      Double v = ItemListCalc.eval("=" + t);
      return v == null || v < 0 ? null : (long) Math.floor(v);
   }

   private static String coins(double v) {
      return String.format(Locale.ROOT, "%,.0f", v);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            if (this.isEnabled() && mc.gui.screen() instanceof AbstractContainerScreen<?> s && auctionMenu(Skyblock.strip(s.getTitle().getString()))) {
               for (Slot slot : s.getMenu().slots) {
                  if (slot.index == 13 && !(slot.container instanceof Inventory)) {
                     ItemStack st = slot.getItem();
                     String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
                     if (!st.isEmpty() && !path.endsWith("stained_glass_pane")) {
                        this.item = st.copy();
                        this.itemAt = System.currentTimeMillis();
                     }
                  }
               }
            }
         } catch (Throwable ignored) {
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractSignEditScreen sign) || !this.isEnabled() || !Skyblock.inSkyblock()) {
            return;
         }
         String[] lines = SignCalculator.lines(sign);
         if (!this.isAuctionSign(lines) || System.currentTimeMillis() - this.itemAt > 60_000L) {
            return;
         }
         int px = w / 2 + 64;
         int py = h / 2 - 50;
         Button lbinBtn = Button.builder(Component.literal("Lowest BIN"), b -> this.fill(sign, this.lbin())).bounds(px + 6, py + 46, 150, 20).build();
         Button underBtn = Button.builder(Component.literal("Undercut"), b -> this.fill(sign, undercut(this.lbin()))).bounds(px + 6, py + 70, 150, 20).build();
         Screens.getWidgets(screen).add(lbinBtn);
         Screens.getWidgets(screen).add(underBtn);
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
            try {
               if (!this.isEnabled()) {
                  return;
               }
               double lbin = this.lbin();
               lbinBtn.active = lbin > 0;
               underBtn.active = lbin > 0;
               lbinBtn.setMessage(Component.literal(lbin > 0 ? "§6Lowest BIN: §f" + ItemValue.shortNum(lbin) : "§7Lowest BIN: loading..."));
               underBtn.setMessage(Component.literal(lbin > 0 ? "§aUndercut: §f" + ItemValue.shortNum(undercut(lbin)) : "§7Undercut"));
               Font font = Minecraft.getInstance().font;
               String name = this.item.isEmpty() ? "§7Unknown item" : com.vibeaddons.core.util.ItemData.formatted(this.item.getHoverName());
               if (Skyblock.strip(name).length() > 26) {
                  name = name.substring(0, Math.min(name.length(), 30)) + "…";
               }
               String[] l = SignCalculator.lines(sign);
               Long v = l == null || l.length == 0 ? null : typed(l[0]);
               String price = v == null ? "§7Type a price (10m, 2.5k...)" : "§ePrice: §6" + coins(v);
               Theme.panel(g, px, py, 162, 98);
               Fonts.text(g, font, name, px + 6, py + 6, 0xFFFFFFFF, true);
               Fonts.text(g, font, price, px + 6, py + 20, 0xFFFFFFFF, true);
               if (v != null && lbin > 0) {
                  double pct = (v - lbin) * 100.0 / lbin;
                  Fonts.text(g, font, (pct <= 0 ? "§a" : "§c") + String.format(Locale.ROOT, "%+.1f%%", pct) + " §7vs lowest BIN", px + 6, py + 31, 0xFFFFFFFF, true);
               }
            } catch (Throwable ignored) {
            }
         });
         ScreenEvents.remove(screen).register(s -> {
            if (!this.isEnabled()) {
               return;
            }
            String[] l = SignCalculator.lines(sign);
            if (l != null && l.length > 0) {
               Long v = typed(l[0]);
               if (v != null) {
                  l[0] = String.valueOf(v);
               }
            }
         });
      });
   }

   private void fill(AbstractSignEditScreen sign, double price) {
      if (price <= 0) {
         return;
      }
      String[] l = SignCalculator.lines(sign);
      if (l == null || l.length == 0) {
         return;
      }
      l[0] = String.valueOf((long) Math.floor(price));
      if (Opts.b(ID, "close", true)) {
         sign.onClose();
      }
   }
}
