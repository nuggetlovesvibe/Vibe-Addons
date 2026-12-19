package com.vibeaddons.features.croesus;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Chest Profit: value, cost and profit of each dungeon reward chest, in Croesus and in the chests at the end of a run.
 * Prices: Bazaar instant-sell, else lowest BIN.
 */
public final class ChestProfit extends Feature {
   public static final ChestProfit INSTANCE = new ChestProfit();
   private static final Pattern CHEST = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock) Chest$");
   private static final Pattern ROMAN = Pattern.compile("^(.+) ([IVX]+)$");
   private static final Pattern AMOUNT = Pattern.compile("^(.+?) x([0-9,]+)$");
   private static final Pattern COINS = Pattern.compile("([0-9,]+) Coins");
   private static Map<String, String> byName;
   private static int byNameSize = -1;

   private ChestProfit() {
      super("chestprofit", "Chest Profit", "Value, cost and profit of every dungeon reward chest, in Croesus and at the end of a run", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⛃";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD36B;
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_POST.add(this::slotLabel);
      // Same hook as Storage Value: drawn after the whole screen, beside the GUI.
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> cs) {
            ScreenEvents.afterExtract(screen).register((sc, g, mx, my, d) -> {
               try {
                  this.panel(cs, g);
               } catch (Throwable ignored) {
               }
            });
         }
      });
   }

   private record Cached(Value value, long at) {
   }

   private static final Map<List<String>, Cached> CACHE = new HashMap<>();

   private record Value(double value, double cost, int unknown) {
      double profit() {
         return this.value - this.cost;
      }
   }

   // ----- Croesus: a run's chest list, one label per chest -----
   private void slotLabel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (!this.isEnabled() || !slot.hasItem() || slot.container == Minecraft.getInstance().player.getInventory()) return;
      ItemStack st = slot.getItem();
      String name = strip(st.getHoverName().getString());
      if (!CHEST.matcher(name).matches()) return;
      List<String> lore = ItemData.lore(st);
      long now = System.currentTimeMillis();
      Cached hit = CACHE.get(lore);
      Value v;
      if (hit != null && now - hit.at() < (hit.value() != null && hit.value().unknown() == 0 ? 10000L : 1000L)) {
         v = hit.value();
      } else {
         v = fromLore(lore);
         if (CACHE.size() > 200) CACHE.clear();
         CACHE.put(lore, new Cached(v, now));
      }
      if (v == null) return;
      Font font = Minecraft.getInstance().font;
      String t = short_(v.profit()) + (v.unknown() > 0 ? "?" : "");
      int color = v.profit() >= 0 ? 0xFF6BFF8A : 0xFFFF6B6B;
      g.pose().pushMatrix();
      g.pose().translate(slot.x + 8, slot.y + 17);
      g.pose().scale(0.6F, 0.6F);
      int w = font.width(t);
      g.fill(-w / 2 - 2, -1, w / 2 + 2, 9, 0xC0000000);
      g.text(font, t, -w / 2, 0, color, false);
      g.pose().popMatrix();
   }

   static Value fromLore(List<String> lore) {
      int contents = -1, cost = -1;
      for (int i = 0; i < lore.size(); i++) {
         String l = strip(lore.get(i));
         if (l.equals("Contents")) contents = i;
         if (l.equals("Cost")) cost = i;
      }
      if (contents < 0 || cost < 0) return null;
      double value = 0;
      int unknown = 0;
      for (int i = contents + 1; i < cost; i++) {
         String l = strip(lore.get(i));
         if (l.isEmpty()) continue;
         Double p = price(l);
         if (p == null) unknown++;
         else value += p;
      }
      double c = 0;
      for (int i = cost + 1; i < lore.size(); i++) {
         String l = strip(lore.get(i));
         if (l.isEmpty()) break;
         Matcher m = COINS.matcher(l);
         if (m.find()) c += Double.parseDouble(m.group(1).replace(",", ""));
         else if (!l.equalsIgnoreCase("FREE")) {
            Double p = price(l);
            if (p != null) c += p;
         }
      }
      return new Value(value, c, unknown);
   }

   // ----- panel beside the GUI (like Storage Value) -----
   private record Row(String left, String right) {
   }

   private record Panel(String title, String sum, List<Row> rows) {
   }

   private Object panelScreen;
   private long panelAt;
   private Panel panelCache;

   private void panel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (!this.isEnabled()) return;
      long now = System.currentTimeMillis();
      if (this.panelScreen != s || now - this.panelAt > 500L) {
         String title = strip(s.getTitle().getString());
         this.panelCache = CHEST.matcher(title).matches() ? opened(s, title) : croesus(s);
         this.panelScreen = s;
         this.panelAt = now;
      }
      Panel p = this.panelCache;
      if (p == null || p.rows().isEmpty()) return;
      Font font = Minecraft.getInstance().font;
      String head = "§6§l" + p.title();
      String sum = p.sum();
      int lw = 0, rw = 0;
      for (Row r : p.rows()) {
         lw = Math.max(lw, Fonts.width(font, r.left()));
         rw = Math.max(rw, Fonts.width(font, r.right()));
      }
      int w = Math.max(Math.max(Fonts.width(font, head), Fonts.width(font, sum)), lw + 10 + rw) + 12;
      int h = 28 + p.rows().size() * 10 + 4;
      int left = ContainerHooks.left(s), top = ContainerHooks.top(s);
      int x = left - w - 6;
      if (x < 2) x = left + s.imageWidth + 6;
      Theme.panel(g, x, top, w, h);
      Fonts.text(g, font, head, x + 6, top + 5, 0xFFFFFFFF, true);
      Fonts.text(g, font, sum, x + 6, top + 16, 0xFFFFFFFF, true);
      g.fill(x + 6, top + 27, x + w - 6, top + 28, 0x30FFFFFF);
      for (int i = 0; i < p.rows().size(); i++) {
         Row r = p.rows().get(i);
         int ly = top + 31 + i * 10;
         Fonts.text(g, font, r.left(), x + 6, ly, 0xFFFFFFFF, true);
         Fonts.text(g, font, r.right(), x + w - 6 - Fonts.width(font, r.right()), ly, 0xFFFFFFFF, true);
      }
   }

   /** An opened reward chest: each item with its price. */
   private static Panel opened(AbstractContainerScreen<?> s, String title) {
      List<Row> rows = new ArrayList<>();
      double value = 0, cost = 0;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) continue;
         ItemStack st = slot.getItem();
         String name = strip(st.getHoverName().getString());
         if (name.isEmpty() || st.getItem().toString().contains("glass_pane")) continue;
         if (name.equals("Open Reward Chest")) {
            Value v = fromLore(prependContents(ItemData.lore(st)));
            if (v != null) cost = v.cost();
            continue;
         }
         if (name.equals("Close") || name.equals("Go Back")) continue;
         String line = name + (st.getCount() > 1 ? " x" + st.getCount() : "");
         Double p = null;
         String key = ItemValue.priceKey(st);
         if (key != null) {
            double each = ItemValue.unitPrice(key, false);
            if (each > 0) p = each * st.getCount();
         }
         if (p == null) p = price(line);
         if (p != null) value += p;
         String shown = ItemData.formatted(st.getHoverName());
         List<String> lore = ItemData.lore(st);
         if (name.equals("Enchanted Book") && !lore.isEmpty()) shown = lore.get(0); // name the enchant
         rows.add(new Row(shown + (st.getCount() > 1 ? " §8x" + st.getCount() : ""), p == null ? "§8?" : "§6" + short_(p)));
      }
      double profit = value - cost;
      String sum = "§7Profit " + (profit >= 0 ? "§a" : "§c") + short_(profit) + "  §7Value §6" + short_(value) + "  §7Cost §c" + short_(cost);
      return new Panel(title, sum, rows);
   }

   /** Croesus run page: one row per chest with its profit. */
   private static Panel croesus(AbstractContainerScreen<?> s) {
      List<Row> rows = new ArrayList<>();
      double best = Double.NEGATIVE_INFINITY;
      String bestName = null;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) continue;
         ItemStack st = slot.getItem();
         String name = strip(st.getHoverName().getString());
         if (!CHEST.matcher(name).matches()) continue;
         Value v = fromLore(ItemData.lore(st));
         if (v == null) continue;
         double pr = v.profit();
         if (pr > best) {
            best = pr;
            bestName = ItemData.formatted(st.getHoverName());
         }
         rows.add(new Row(ItemData.formatted(st.getHoverName()), (pr >= 0 ? "§a" : "§c") + short_(pr) + (v.unknown() > 0 ? "§8?" : "")));
      }
      if (rows.isEmpty()) return null;
      return new Panel("Chest Profit", "§7Best: " + bestName + " §7(" + (best >= 0 ? "§a" : "§c") + short_(best) + "§7)", rows);
   }

   private static List<String> prependContents(List<String> lore) {
      List<String> l = new ArrayList<>();
      l.add("Contents");
      l.addAll(lore);
      return l;
   }

   // ----- prices (same lists as Item Value: Bazaar instant-sell, else lowest BIN) -----
   static Double price(String line) {
      String l = line.trim();
      double qty = 1;
      Matcher am = AMOUNT.matcher(l);
      if (am.matches()) {
         l = am.group(1).trim();
         qty = Double.parseDouble(am.group(2).replace(",", ""));
      }
      if (l.endsWith(" Essence")) {
         String type = l.substring(0, l.length() - 8).trim().toUpperCase(Locale.ROOT).replace(' ', '_');
         Double p = known("ESSENCE_" + type);
         return p == null ? null : p * qty;
      }
      if (l.startsWith("Enchanted Book (") && l.endsWith(")")) {
         l = l.substring(16, l.length() - 1);
      }
      Matcher rm = ROMAN.matcher(l);
      if (rm.matches()) {
         String ench = rm.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "").replace("-", "_");
         int lvl = roman(rm.group(2));
         Double p = known(ench + ";" + lvl);
         if (p == null) p = known("ULTIMATE_" + ench + ";" + lvl);
         if (p != null) return p * qty;
      }
      String id = ItemValue.idByName(l);
      if (id == null) id = idFor(l);
      if (id == null) return null;
      Double p = known(id);
      return p == null ? null : p * qty;
   }

   private static Double known(String key) {
      double p = ItemValue.unitPrice(key, false);
      return p > 0 ? p : null;
   }

   /** Fallback name lookup through the NEU item repo, only when it is already loaded (Item List). */
   private static String idFor(String name) {
      List<ItemRepo.Entry> all = ItemRepo.all();
      if (all.isEmpty()) return null;
      if (byName == null || byNameSize != all.size()) {
         Map<String, String> m = new HashMap<>();
         for (ItemRepo.Entry e : all) {
            if (e.kind == ItemRepo.Kind.ITEM) m.putIfAbsent(e.plainName, e.id);
         }
         byName = m;
         byNameSize = all.size();
      }
      return byName.get(name.toLowerCase(Locale.ROOT));
   }

   private static int roman(String r) {
      int total = 0, prev = 0;
      for (int i = r.length() - 1; i >= 0; i--) {
         int v = switch (r.charAt(i)) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            default -> 0;
         };
         total += v < prev ? -v : v;
         prev = Math.max(prev, v);
      }
      return total;
   }

   private static String strip(String s) {
      return s.replaceAll("§.", "").trim();
   }

   private static String short_(double v) {
      double a = Math.abs(v);
      String s;
      if (a >= 1e9) s = String.format(Locale.ROOT, "%.2fb", a / 1e9);
      else if (a >= 1e6) s = String.format(Locale.ROOT, "%.2fm", a / 1e6);
      else if (a >= 1e3) s = String.format(Locale.ROOT, "%.1fk", a / 1e3);
      else s = String.valueOf((long) a);
      return (v < 0 ? "-" : "") + s;
   }
}
