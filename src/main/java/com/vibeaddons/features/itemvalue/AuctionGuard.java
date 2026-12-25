package com.vibeaddons.features.itemvalue;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Compat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Auction Price Guard: stops the click that would list a BIN far below the item's lowest BIN, or buy one far above it.
 * Hold Ctrl to do it anyway. When there is no price for the item, nothing is blocked.
 */
public final class AuctionGuard extends Feature {
   public static final AuctionGuard INSTANCE = new AuctionGuard();
   static final String ID = "auctionguard";
   private static final Pattern LIST_PRICE = Pattern.compile("Item price:? ([\\d,]+) coins", Pattern.CASE_INSENSITIVE);
   private static final Pattern BUY_PRICE = Pattern.compile("^Price: ([\\d,]+) coins", Pattern.CASE_INSENSITIVE);
   private static final int ITEM_SLOT = 13;
   private long warnedAt;

   private AuctionGuard() {
      super(ID, "Auction Price Guard", "Blocks listing a BIN far below lowest BIN or buying one far above it. Hold Ctrl to do it anyway", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⛨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("sell", "Guard listing", true)
         .slider("under", "Block listing this far below lowest BIN", 5, 90, 5, 30, v -> Math.round(v) + "%")
         .toggle("buy", "Guard buying", true)
         .slider("over", "Block buying this far above lowest BIN", 10, 400, 10, 50, v -> Math.round(v) + "%")
         .slider("min", "Ignore items worth less than", 0, 10, 0.25, 0.5, v -> v + "M"));
   }

   private enum Kind { SELL, BUY }

   private static Kind kind(AbstractContainerScreen<?> s) {
      String t = Skyblock.strip(s.getTitle().getString()).trim();
      return t.equals("Create BIN Auction") ? Kind.SELL : t.equals("BIN Auction View") ? Kind.BUY : null;
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         // Ask for the price while the menu is open, so it's there by the time you click.
         if (mc.player != null && mc.player.tickCount % 10 == 0 && mc.gui.screen() instanceof AbstractContainerScreen<?> s && this.isEnabled() && kind(s) != null) {
            try {
               worth(s);
            } catch (Throwable ignored) {
            }
         }
      });
      ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> {
         if (slot < 0 || slot >= s.getMenu().slots.size() || !this.isEnabled() || !Skyblock.inSkyblock()) {
            return false;
         }
         Kind k = kind(s);
         return k != null && this.blocks(s, k, s.getMenu().slots.get(slot));
      });
   }

   /** What the item in the menu is worth (lowest BIN times its count), 0 when unknown. */
   private static double worth(AbstractContainerScreen<?> s) {
      if (s.getMenu().slots.size() <= ITEM_SLOT) {
         return 0;
      }
      ItemStack st = s.getMenu().slots.get(ITEM_SLOT).getItem();
      String key = ItemValue.priceKey(st);
      return key == null ? 0 : ContainerValue.price(st, key, ContainerValue.Cfg.get()) * st.getCount();
   }

   private boolean blocks(AbstractContainerScreen<?> s, Kind k, Slot clicked) {
      if (clicked.container instanceof Inventory) {
         return false;
      }
      String name = Skyblock.strip(clicked.getItem().getHoverName().getString()).trim();
      double price = 0;
      if (k == Kind.SELL) {
         if (!Opts.b(ID, "sell", true) || !name.equals("Create BIN Auction")) {
            return false;
         }
         for (Slot sl : s.getMenu().slots) {
            if (!(sl.container instanceof Inventory) && !sl.getItem().isEmpty() && price <= 0) {
               price = find(LIST_PRICE, sl.getItem());
            }
         }
      } else {
         if (!Opts.b(ID, "buy", true) || !name.equals("Buy Item Right Now")) {
            return false;
         }
         price = find(BUY_PRICE, clicked.getItem());
      }
      double worth = worth(s);
      if (worth < Opts.n(ID, "min", 0.5) * 1e6 || !bad(k == Kind.SELL, price, worth, Opts.n(ID, k == Kind.SELL ? "under" : "over", k == Kind.SELL ? 30 : 50))
         || Compat.keyDown(InputConstants.KEY_LCONTROL) || Compat.keyDown(InputConstants.KEY_RCONTROL)) {
         return false;
      }
      long now = System.currentTimeMillis();
      if (now - this.warnedAt > 1500L) {
         this.warnedAt = now;
         Chat.mod("§cBlocked: §6" + ItemValue.shortNum(price) + " §cis " + Math.round(Math.abs(price - worth) / worth * 100) + "% " + (k == Kind.SELL ? "below" : "above")
            + " the lowest BIN (§6" + ItemValue.shortNum(worth) + "§c). Hold Ctrl and click to do it anyway.");
      }
      return true;
   }

   /** Whether a price is further from the item's worth than allowed. Unknown prices are never bad. */
   static boolean bad(boolean selling, double price, double worth, double percent) {
      if (price <= 0 || worth <= 0) {
         return false;
      }
      return selling ? price < worth * (1 - percent / 100) : price > worth * (1 + percent / 100);
   }

   private static double find(Pattern p, ItemStack st) {
      Matcher m = p.matcher(Skyblock.strip(st.getHoverName().getString()).trim());
      if (m.find()) {
         return Double.parseDouble(m.group(1).replace(",", ""));
      }
      List<String> lore = ItemData.lore(st);
      for (String l : lore) {
         m = p.matcher(Skyblock.strip(l).trim());
         if (m.find()) {
            return Double.parseDouble(m.group(1).replace(",", ""));
         }
      }
      return 0;
   }
}
