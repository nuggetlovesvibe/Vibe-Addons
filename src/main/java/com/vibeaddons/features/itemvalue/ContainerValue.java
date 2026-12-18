package com.vibeaddons.features.itemvalue;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.storageoverlay.StorageOverlay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

/**
 * Storage Value and Sack Value: a panel beside an open backpack / Ender Chest page / sack with the combined worth of
 * everything in it, then each item's value (most valuable first). Bazaar items use the Bazaar sell price, Auction House
 * items SkyCofl's lowest matching BIN (falls back to the item's raw lowest BIN).
 */
public final class ContainerValue {
   private static final Pattern ENDER = Pattern.compile("^Ender Chest \\(\\d+/\\d+\\)");
   private static final Pattern BACKPACK = Pattern.compile("Backpack.*\\(Slot #\\d+\\)");
   private static final Pattern STORED = Pattern.compile("Stored:\\s*([0-9,]+)");
   private static final Pattern GEM = Pattern.compile("^\\s*(Rough|Flawed|Fine|Flawless|Perfect):\\s*([0-9,]+)");
   private static boolean hooked;

   /** One line of the breakdown. */
   record Line(String name, long count, double value) {
   }

   private record Snapshot(Object screen, long at, String title, double total, List<Line> lines) {
   }

   private static Snapshot snap;

   private ContainerValue() {
   }

   static synchronized void hook() {
      if (hooked) {
         return;
      }
      hooked = true;
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> cs) {
            ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
               try {
                  draw(cs, g);
               } catch (Throwable ignored) {
               }
            });
         }
      });
   }

   private static void draw(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
      if (!Skyblock.inSkyblock()) {
         return;
      }
      String title = Skyblock.strip(s.getTitle().getString()).trim();
      boolean sack = title.contains("Sack");
      boolean storage = !sack && (ENDER.matcher(title).find() || BACKPACK.matcher(title).find());
      if (sack ? !SackValue.INSTANCE.isEnabled() : !storage || !StorageValue.INSTANCE.isEnabled()) {
         return;
      }
      boolean overlay = StorageOverlay.INSTANCE.takesOver(s);
      if (overlay && StorageOverlay.INSTANCE.panelX < 0) {
         return;
      }
      long now = System.currentTimeMillis();
      Snapshot sn = snap;
      if (sn == null || sn.screen != s || !sn.title.equals(title) || now - sn.at > 500L) {
         List<Line> lines = sack ? sackLines(s) : storageLines(s);
         double total = 0;
         for (Line l : lines) {
            total += l.value;
         }
         sn = snap = new Snapshot(s, now, title, total, lines);
      }
      if (sn.lines.isEmpty()) {
         return;
      }
      if (overlay) {
         // Full-screen Storage Overlay: to the left of its panel.
         render(s, g, sn, sack, StorageOverlay.INSTANCE.panelX, StorageOverlay.INSTANCE.panelY, -1);
      } else {
         render(s, g, sn, sack, ContainerHooks.left(s), ContainerHooks.top(s), ContainerHooks.left(s) + s.imageWidth);
      }
   }

   // ---- collecting ----

   private static List<Line> storageLines(AbstractContainerScreen<?> s) {
      Cfg c = Cfg.get();
      Map<String, Line> merged = new LinkedHashMap<>();
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory) {
            continue;
         }
         ItemStack st = slot.getItem();
         if (st.isEmpty()) {
            continue;
         }
         String key = ItemValue.priceKey(st);
         if (key == null) {
            continue;
         }
         double each = price(st, key, c);
         if (each <= 0) {
            continue;
         }
         String name = ItemData.formatted(st.getHoverName());
         add(merged, name, st.getCount(), each);
      }
      return sorted(merged);
   }

   private static List<Line> sackLines(AbstractContainerScreen<?> s) {
      Cfg c = Cfg.get();
      Map<String, Line> merged = new LinkedHashMap<>();
      for (Slot slot : s.getMenu().slots) {
         if (slot.container instanceof Inventory) {
            continue;
         }
         ItemStack st = slot.getItem();
         if (st.isEmpty()) {
            continue;
         }
         String plainName = Skyblock.strip(st.getHoverName().getString()).trim();
         for (String raw : ItemData.lore(st)) {
            String l = Skyblock.strip(raw);
            Matcher m = STORED.matcher(l);
            if (m.find()) {
               long n = parse(m.group(1));
               String key = ItemValue.priceKey(st);
               if (key == null) {
                  key = ItemValue.idByName(plainName);
               }
               double each = key == null ? 0 : ItemValue.unitPrice(key, c.sellOffer);
               if (n > 0 && each > 0) {
                  add(merged, ItemData.formatted(st.getHoverName()), n, each);
               }
               break;
            }
            Matcher gm = GEM.matcher(l);
            if (gm.find() && plainName.endsWith("Gemstones")) {
               long n = parse(gm.group(2));
               String gem = plainName.substring(0, plainName.length() - "Gemstones".length()).trim();
               String tier = gm.group(1);
               String key = (tier + "_" + gem + "_GEM").toUpperCase(Locale.ROOT).replace(' ', '_');
               double each = ItemValue.unitPrice(key, c.sellOffer);
               if (n > 0 && each > 0) {
                  add(merged, "§f" + tier + " " + gem + " Gemstone", n, each);
               }
            }
         }
      }
      return sorted(merged);
   }

   /** Price of one item: Bazaar sell, else SkyCofl lowest matching BIN, else raw lowest BIN of the id. */
   private static double price(ItemStack st, String key, Cfg c) {
      if (c.coflAh && CoflPrices.tagsLoaded()) {
         String tag = ItemValue.coflTag(st);
         if (tag != null && !CoflPrices.onBazaar(tag)) {
            CoflPrices.Ah ah = CoflPrices.ah(st, tag);
            if (ah != null && ah.lbin() > 0) {
               return ah.lbin();
            }
         }
      } else if (c.coflAh) {
         CoflPrices.start();
      }
      return ItemValue.unitPrice(key, c.sellOffer);
   }

   private static void add(Map<String, Line> merged, String name, long n, double each) {
      String k = name + "|" + Math.round(each);
      Line old = merged.get(k);
      merged.put(k, old == null ? new Line(name, n, each * n) : new Line(name, old.count + n, old.value + each * n));
   }

   private static List<Line> sorted(Map<String, Line> merged) {
      List<Line> out = new ArrayList<>(merged.values());
      out.sort((a, b) -> Double.compare(b.value, a.value));
      return out;
   }

   private static long parse(String s) {
      try {
         return Long.parseLong(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return 0;
      }
   }

   // ---- drawing ----

   /** Draws the panel left of {@code leftEdge} (or right of {@code rightEdge} when the left has no room and rightEdge >= 0). */
   private static void render(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Snapshot sn, boolean sack, int leftEdge, int top, int rightEdge) {
      Font font = Minecraft.getInstance().font;
      String head = "§6§l" + (sack ? "Sack Value" : "Storage Value");
      String total = "§eTotal: §6" + coins(sn.total);
      // Names shrink to fit when the space left of the GUI is narrow (Storage Overlay).
      int nameMax = rightEdge >= 0 ? 130 : Math.max(40, Math.min(130, leftEdge - 8 - 12 - 10 - 40 - 30));
      int maxRows = Math.max(1, Math.min(Cfg.get().maxRows, (s.height - top - 34) / 10));
      List<Line> lines = sn.lines;
      int shown = Math.min(lines.size(), lines.size() > maxRows ? maxRows - 1 : maxRows);
      List<String> left = new ArrayList<>();
      List<String> right = new ArrayList<>();
      for (int i = 0; i < shown; i++) {
         Line l = lines.get(i);
         String name = l.name;
         if (Fonts.width(font, name) > nameMax) {
            String plain = Skyblock.strip(name);
            String color = name.startsWith("§") && name.length() > 1 ? name.substring(0, 2) : "§f";
            while (plain.length() > 3 && Fonts.width(font, color + plain + "…") > nameMax) {
               plain = plain.substring(0, plain.length() - 1);
            }
            name = color + plain + "…";
         }
         left.add("§7" + shortCount(l.count) + "x " + name);
         right.add("§6" + coins(l.value));
      }
      if (shown < lines.size()) {
         double rest = 0;
         for (int i = shown; i < lines.size(); i++) {
            rest += lines.get(i).value;
         }
         left.add("§8+" + (lines.size() - shown) + " more");
         right.add("§7" + coins(rest));
      }
      int lw = 0;
      int rw = 0;
      for (int i = 0; i < left.size(); i++) {
         lw = Math.max(lw, Fonts.width(font, left.get(i)));
         rw = Math.max(rw, Fonts.width(font, right.get(i)));
      }
      int w = Math.max(Math.max(Fonts.width(font, head), Fonts.width(font, total)), lw + 10 + rw) + 12;
      int h = 28 + left.size() * 10 + 4;
      int x = leftEdge - w - 6;
      if (x < 2) {
         x = rightEdge >= 0 ? rightEdge + 6 : 2;
      }
      int y = top;
      Theme.panel(g, x, y, w, h);
      Fonts.text(g, font, head, x + 6, y + 5, 0xFFFFFFFF, true);
      Fonts.text(g, font, total, x + 6, y + 16, 0xFFFFFFFF, true);
      g.fill(x + 6, y + 27, x + w - 6, y + 28, 0x30FFFFFF);
      for (int i = 0; i < left.size(); i++) {
         int ly = y + 31 + i * 10;
         Fonts.text(g, font, left.get(i), x + 6, ly, 0xFFFFFFFF, true);
         String r = right.get(i);
         Fonts.text(g, font, r, x + w - 6 - Fonts.width(font, r), ly, 0xFFFFFFFF, true);
      }
   }

   private static String coins(double v) {
      return ItemValue.shortNum(v);
   }

   private static String shortCount(long n) {
      return n >= 10_000 ? ItemValue.shortNum(n) : String.format(Locale.ROOT, "%,d", n);
   }

   // ---- settings ----

   public static final class Cfg {
      private static Cfg instance;
      /** Bazaar items at sell offer price instead of instant sell. */
      public boolean sellOffer = false;
      /** Auction House items at SkyCofl's lowest matching BIN (counts reforges, stars, enchants) instead of raw lowest BIN. */
      public boolean coflAh = true;
      public int maxRows = 20;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("containervalue", Cfg.class, Cfg::new);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("containervalue", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private final Feature feature;

      SettingsScreen(Screen parent, Feature feature) {
         super(feature.name, parent);
         this.feature = feature;
      }

      @Override
      protected void buildRows() {
         Cfg c = Cfg.get();
         this.rows.add(new Toggle("Enabled", this.feature::isEnabled, this.feature::setEnabled));
         this.rows.add(new Toggle("Bazaar: sell offer price (off = instant sell)", () -> c.sellOffer, v -> c.sellOffer = v));
         if (this.feature == StorageValue.INSTANCE) {
            this.rows.add(new Toggle("AH items: SkyCofl lbin with modifiers (off = raw lbin)", () -> c.coflAh, v -> c.coflAh = v));
         }
         this.rows.add(new Slider("Max items listed", 3, 40, 1, () -> c.maxRows, v -> c.maxRows = (int) v, v -> String.valueOf((int) v)));
         this.rows.add(new Link("Prices provided by SkyCofl", () -> "sky.coflnet.com", () -> null));
      }

      @Override
      protected void save() {
         Cfg.get().save();
         snap = null;
      }
   }

   /** Storage Value: worth of an open backpack or Ender Chest page. */
   public static final class StorageValue extends Feature {
      public static final StorageValue INSTANCE = new StorageValue();

      private StorageValue() {
         super("storagevalue", "Storage Value", "When you open a backpack or Ender Chest page, shows the combined worth of everything in it and each item's value", Category.MISC, true);
      }

      @Override
      public String icon() {
         return "$";
      }

      @Override
      public int iconColor() {
         return 0xFFFFD700;
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new SettingsScreen(parent, this);
      }

      @Override
      public void init() {
         Cfg.get();
         hook();
      }
   }

   /** Sack Value: worth of an open sack, with each item's value. */
   public static final class SackValue extends Feature {
      public static final SackValue INSTANCE = new SackValue();

      private SackValue() {
         super("sackvalue", "Sack Value", "When you open a sack, shows the combined worth of everything in it and each item's value", Category.MISC, true);
      }

      @Override
      public String icon() {
         return "$";
      }

      @Override
      public int iconColor() {
         return 0xFFFFD700;
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new SettingsScreen(parent, this);
      }

      @Override
      public void init() {
         Cfg.get();
         hook();
      }
   }
}
