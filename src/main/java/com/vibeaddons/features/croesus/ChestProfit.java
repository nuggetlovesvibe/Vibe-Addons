package com.vibeaddons.features.croesus;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.Gui2D;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/**
 * Chest Profit: value, cost and profit of each dungeon reward chest, in Croesus and in the chests at the end of a run.
 * Prices: Bazaar instant-sell, else lowest BIN.
 */
public final class ChestProfit extends Feature {
   public static final ChestProfit INSTANCE = new ChestProfit();
   private static final String ID = "chestprofit";
   private static final Pattern CHEST = Pattern.compile("^(Wood|Wooden|Gold|Diamond|Emerald|Obsidian|Bedrock|Free|Paid)( Reward)?( Chest)+$");
   private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] (.+)$");
   private static final Pattern ROMAN = Pattern.compile("^(.+) ([IVX]+)$");
   private static final Pattern AMOUNT = Pattern.compile("^(.+?) x([0-9,]+)$");
   private static final Pattern COINS = Pattern.compile("([0-9,]+) Coins");
   private static Map<String, String> byName;
   private static int byNameSize = -1;

   private ChestProfit() {
      super(ID, "Chest Profit", "Value, cost and profit of every dungeon reward chest, in Croesus and at the end of a run. Also frames the profitable chests and highlights unopened runs in Croesus", Category.DUNGEONS, false);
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
      ContainerHooks.SLOT_PRE.add(this::slotHighlight);
      ContainerHooks.SLOT_POST.add(this::slotLabel);
      // Same hook as Storage Value: drawn after the whole screen, beside the GUI.
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> cs) {
            ScreenEvents.afterExtract(screen).register((sc, g, mx, my, d) -> {
               try {
                  this.panel(cs, g);
               } catch (Throwable t) {
                  if (!this.failed) LoggerFactory.getLogger("vibeaddons").error("Chest Profit panel failed", t);
                  this.failed = true;
               }
            });
         }
      });
   }

   record Value(double value, double cost, int unknown, boolean opened) {
      double profit() {
         return this.value - this.cost;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Croesus")
         .toggle("highlight", "Highlight unopened runs", true)
         .color("unopened", "Unopened, kismet used", GREEN)
         .color("nokismet", "Unopened, no kismet used", PURPLE)
         .header("Reward chests")
         .toggle("frame", "Frame profitable chests", true)
         .color("framecolor", "Frame", FRAME));
   }

   private static final int GREEN = 0xC02ECC55;
   private static final int PURPLE = 0xC0A040FF;
   private static final int FRAME = 0xFF2ECC55;

   /** What the open menu holds, re-read a few times a second. */
   private record Scan(Panel panel, Map<Integer, Value> chests, Map<Integer, CroesusRuns.State> runs) {
   }

   private static final Scan NOTHING = new Scan(null, Map.of(), Map.of());
   private boolean failed;
   private AbstractContainerScreen<?> scanned;
   private long scannedAt;
   private Scan scan = NOTHING;

   private Scan scan(AbstractContainerScreen<?> s) {
      long now = System.currentTimeMillis();
      if (this.scanned != s || now - this.scannedAt > 250L) {
         this.scanned = s;
         this.scannedAt = now;
         this.scan = NOTHING; // stays that way if reading fails
         if (Skyblock.inSkyblock()) this.scan = read(s);
      }
      return this.scan;
   }

   private static Scan read(AbstractContainerScreen<?> s) {
      String title = strip(s.getTitle().getString());
      if (isOpened(s, title)) return new Scan(opened(s, title), Map.of(), Map.of());
      Map<Integer, Value> chests = new LinkedHashMap<>();
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) continue;
         Value v = fromLore(strip(slot.getItem().getHoverName().getString()), ItemData.lore(slot.getItem()), ChestProfit::price);
         if (v != null) chests.put(slot.index, v);
      }
      return new Scan(croesus(s, chests), chests, CroesusRuns.read(s));
   }

   /** An opened reward chest: by its buy button, since the title isn't always the same. */
   private static boolean isOpened(AbstractContainerScreen<?> s, String title) {
      if (CHEST.matcher(title).matches()) return true;
      for (Slot slot : s.getMenu().slots) {
         if (!(slot.container instanceof Inventory) && slot.hasItem() && isBuyButton(strip(slot.getItem().getHoverName().getString()))) return true;
      }
      return false;
   }

   private static boolean isBuyButton(String name) {
      return name.startsWith("Open Reward Chest");
   }

   /** /vibe chestdebug: copies the last menu's text, to see what Hypixel really sends. */
   public void dump() {
      if (this.scanned == null) {
         Chat.mod("§7Turn on Chest Profit and open a reward chest or Croesus first.");
         return;
      }
      StringBuilder b = new StringBuilder("Title: ").append(ItemData.formatted(this.scanned.getTitle())).append('\n');
      for (Slot slot : this.scanned.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem() || slot.getItem().getItem().toString().contains("glass_pane")) continue;
         ItemStack st = slot.getItem();
         b.append('#').append(slot.index).append(' ').append(ItemData.formatted(st.getHoverName())).append(" x").append(st.getCount())
            .append(" [").append(ItemData.id(st)).append("]\n");
         for (String l : ItemData.lore(st)) b.append("   ").append(l).append('\n');
      }
      Minecraft.getInstance().keyboardHandler.setClipboard(b.toString());
      Chat.mod("§7Copied the last menu (§f" + strip(this.scanned.getTitle().getString()) + "§7) to your clipboard.");
   }

   // ----- Croesus: his list of runs, and a run's chests with one label each -----
   private void slotHighlight(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (!this.isEnabled() || slot.container instanceof Inventory) return;
      CroesusRuns.State state = this.scan(s).runs().get(slot.index);
      if (state == null || state == CroesusRuns.State.OPENED || !Opts.b(ID, "highlight", true)) return;
      int color = state == CroesusRuns.State.UNOPENED ? Opts.color(ID, "unopened", GREEN) : Opts.color(ID, "nokismet", PURPLE);
      g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
   }

   private void slotLabel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      if (!this.isEnabled() || slot.container instanceof Inventory) return;
      Value v = this.scan(s).chests().get(slot.index);
      if (v == null || v.opened()) return;
      if (v.profit() >= 1 && Opts.b(ID, "frame", true)) {
         int c = Opts.color(ID, "framecolor", FRAME);
         Gui2D.border(g, slot.x - 1, slot.y - 1, 18, 18, c);
         Gui2D.border(g, slot.x, slot.y, 16, 16, c);
      }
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

   /** A reward chest in a menu, or null when the item isn't one. Hypixel lists what's inside under "Contents". */
   static Value fromLore(String name, List<String> lore, Function<String, Double> price) {
      int contents = -1, cost = -1;
      boolean opened = false;
      for (int i = 0; i < lore.size(); i++) {
         String l = strip(lore.get(i));
         if (contents < 0 && l.matches("(?i)Contents:?")) contents = i;
         else if (l.matches("(?i)Cost:?")) cost = i;
         else if (l.matches("(?i)Already opened.*")) opened = true;
      }
      if (contents < 0 || cost < contents && !opened && !CHEST.matcher(name + " Chest").matches()) return null;
      double value = 0;
      int unknown = 0;
      boolean any = false;
      for (int i = contents + 1; i < (cost > contents ? cost : lore.size()); i++) {
         String l = strip(lore.get(i));
         if (l.isEmpty()) {
            if (any) break;
            continue;
         }
         any = true;
         Double p = price.apply(lore.get(i));
         if (p == null) unknown++;
         else value += p;
      }
      return new Value(value, cost < 0 ? 0 : cost(lore, price), unknown, opened);
   }

   /** Coins and keys listed under "Cost". */
   static double cost(List<String> lore, Function<String, Double> price) {
      double c = 0;
      boolean in = false;
      for (String raw : lore) {
         String l = strip(raw);
         if (!in) {
            in = l.matches("(?i)Cost:?");
            continue;
         }
         if (l.isEmpty()) break;
         Matcher m = COINS.matcher(l);
         if (m.find()) c += Double.parseDouble(m.group(1).replace(",", ""));
         else if (!l.equalsIgnoreCase("FREE")) {
            Double p = price.apply(raw);
            if (p != null) c += p;
         }
      }
      return c;
   }

   // ----- panel beside the GUI (like Storage Value) -----
   private record Row(String left, String right) {
   }

   private record Panel(String title, String sum, List<Row> rows) {
   }

   private void panel(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (!this.isEnabled()) return;
      Panel p = this.scan(s).panel();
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
      if (x < 2) x = Math.min(left + s.imageWidth + 6, s.width - w - 2); // never off the screen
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
      int unknown = 0;
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory || !slot.hasItem()) continue;
         ItemStack st = slot.getItem();
         String name = strip(st.getHoverName().getString());
         if (name.isEmpty() || st.getItem().toString().contains("glass_pane")) continue;
         if (isBuyButton(name)) {
            cost = cost(ItemData.lore(st), ChestProfit::price);
            continue;
         }
         if (name.equals("Close") || name.equals("Go Back") || name.startsWith("Reroll")) continue;
         List<String> lore = ItemData.lore(st);
         String enchant = name.equals("Enchanted Book") ? enchant(lore) : null;
         Double p = null;
         String key = ItemValue.priceKey(st);
         if (key != null && !AMOUNT.matcher(name).matches()) { // "Wither Essence x20" is one item holding 20
            Double each = known(key);
            if (each != null) p = each * st.getCount();
         }
         if (p == null) p = price(enchant != null ? enchant : ItemData.formatted(st.getHoverName()) + (st.getCount() > 1 ? " x" + st.getCount() : ""));
         if (p != null) value += p;
         else unknown++;
         String shown = ItemData.formatted(st.getHoverName());
         if (enchant != null) shown = enchant;
         rows.add(new Row(shown + (st.getCount() > 1 ? " §8x" + st.getCount() : ""), p == null ? "§8?" : "§6" + short_(p)));
      }
      double profit = value - cost;
      String sum = "§7Profit " + (profit >= 0 ? "§a" : "§c") + short_(profit) + (unknown > 0 ? " §8(" + unknown + " unpriced)" : "");
      rows.add(new Row("§7Value", "§6" + short_(value)));
      rows.add(new Row("§7Cost", "§c" + short_(cost)));
      return new Panel(title, sum, rows);
   }

   /** The line naming a book's enchant, like "Ultimate Wisdom I". Dungeon books say "Combinable in Anvil" above it. */
   static String enchant(List<String> lore) {
      for (String l : lore) {
         if (ROMAN.matcher(strip(l)).matches()) return l;
      }
      return null;
   }

   /** Croesus run page: one row per chest with its profit. */
   private static Panel croesus(AbstractContainerScreen<?> s, Map<Integer, Value> chests) {
      if (chests.isEmpty()) return null;
      List<Row> rows = new ArrayList<>();
      double best = Double.NEGATIVE_INFINITY;
      String bestName = null;
      for (Map.Entry<Integer, Value> e : chests.entrySet()) {
         String name = ItemData.formatted(s.getMenu().slots.get(e.getKey()).getItem().getHoverName());
         Value v = e.getValue();
         if (v.opened()) {
            rows.add(new Row(name, "§8opened"));
            continue;
         }
         double pr = v.profit();
         if (pr > best) {
            best = pr;
            bestName = name;
         }
         rows.add(new Row(name, (pr >= 0 ? "§a" : "§c") + short_(pr) + (v.unknown() > 0 ? "§8?" : "")));
      }
      String sum = bestName == null ? "§7All opened" : "§7Best: " + bestName + " §7(" + (best >= 0 ? "§a" : "§c") + short_(best) + "§7)";
      return new Panel("Chest Profit", sum, rows);
   }

   // ----- prices (same lists as Item Value: Bazaar instant-sell, else lowest BIN) -----
   /** Price of a line like "§5Wither Essence §8x20", or null. Colours only matter for pets, where they are the rarity. */
   static Double price(String raw) {
      String l = strip(raw);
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
      Matcher pet = PET.matcher(l);
      if (pet.matches()) {
         int tier = "f a 9 5 6 d".indexOf(raw.charAt(Math.max(0, raw.indexOf(pet.group(1)) - 1))) / 2;
         Double p = known(pet.group(1).toUpperCase(Locale.ROOT).replace(' ', '_') + ";" + tier);
         return p == null ? null : p * qty;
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
      if (id == null && l.endsWith(" Shard")) id = "SHARD_" + l.substring(0, l.length() - 6).toUpperCase(Locale.ROOT).replace(' ', '_');
      if (id == null && l.endsWith(" Dye")) id = "DYE_" + l.substring(0, l.length() - 4).toUpperCase(Locale.ROOT).replace(' ', '_');
      if (id == null) return null;
      Double p = known(id);
      return p == null ? null : p * qty;
   }

   /** Null when nothing knows the item. 0 when it's on the Bazaar but nobody is buying, like most low enchants. */
   private static Double known(String key) {
      double p = ItemValue.unitPrice(key, false);
      if (p > 0) return p;
      return ItemValue.onBazaar(key) ? 0.0 : null;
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
