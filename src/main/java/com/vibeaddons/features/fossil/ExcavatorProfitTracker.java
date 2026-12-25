package com.vibeaddons.features.fossil;

import com.google.gson.Gson;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.ContainerHooks;
import com.vibeaddons.core.util.SafeFiles;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import com.vibeaddons.features.tunnelmaps.Area;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Excavator Profit Tracker: reads the "EXCAVATION COMPLETE" loot summary, prices the drops, subtracts the Suspicious
 * Scrap used and shows the profit. Also counts Fossil Dust (valued at 1/500 of a scrap) and Glacite Powder.
 * Ported from SkyHanni (LGPL-2.1).
 */
public final class ExcavatorProfitTracker extends Feature {
   public static final ExcavatorProfitTracker INSTANCE = new ExcavatorProfitTracker();
   private static final Gson GSON = new Gson();
   /** "Glacite Powder x1,200", "1,200x Glacite Powder" or just "Tusk Fossil". */
   private static final Pattern AMOUNT = Pattern.compile("^(?:([\\d,]+)x )?(.+?)(?: x([\\d,]+))?$");
   private static final Pattern BOOK = Pattern.compile("^(.+ [IVX]+) Book$");
   private static final Pattern ROMAN = Pattern.compile("^(.+) ([IVX]+)$");
   static final String[] MODES = {"Total", "This session"};
   static final String[] PRICES = {"Bazaar instant sell / BIN", "Bazaar sell offer / BIN"};

   /** Tracked numbers; one copy saved to disk (total), one kept for this game session. */
   public static final class Data {
      public long excavations;
      public long powder;
      public long dust;
      /** SkyBlock id -> count. */
      public Map<String, Long> items = new LinkedHashMap<>();
      /** SkyBlock id -> display name. */
      public Map<String, String> names = new LinkedHashMap<>();
   }

   private Data total = new Data();
   private Data session = new Data();
   private boolean loaded;
   private boolean inLoot;
   private final List<String[]> loot = new ArrayList<>();

   private ExcavatorProfitTracker() {
      super("excavatortracker", "Excavator Profit Tracker", "Fossil Excavator: tracks your drops, the scrap you used and your profit", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   public static final class Config {
      private static Config instance;
      public int mode = 0;
      public int priceSource = 0;
      public boolean fossilDust = true;
      public boolean glacitePowder = true;
      public int maxItems = 10;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public HudPos pos = new HudPos(0.02F, 0.30F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("excavatortracker", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("excavatortracker", this);
      }
   }

   private static Config c() {
      return Config.get();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Excavator Profit Tracker", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
            this.rows.add(new Dropdown("Show", MODES, () -> c.mode, v -> c.mode = v));
            this.rows.add(new Link("Reset session", () -> "Reset", () -> {
               INSTANCE.session = new Data();
               return null;
            }));
            this.rows.add(new Link("Reset total", () -> "Reset", () -> {
               INSTANCE.total = new Data();
               INSTANCE.saveData();
               return null;
            }));
            this.rows.add(new Dropdown("Price", PRICES, () -> c.priceSource, v -> c.priceSource = v));
            this.rows.add(new Toggle("Track Fossil Dust", () -> c.fossilDust, v -> c.fossilDust = v));
            this.rows.add(new Toggle("Track Glacite Powder", () -> c.glacitePowder, v -> c.glacitePowder = v));
            this.rows.add(new Slider("Items shown", 0.0, 30.0, 1.0, () -> c.maxItems, v -> c.maxItems = (int) Math.round(v), v -> String.valueOf(Math.round(v))));
            this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
            this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
            this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int) Math.round(v), v -> Math.round(v) + "%"));
            this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         }

         @Override
         protected void save() {
            c().save();
         }
      };
   }

   // ---------------------------------------------------------------- data

   private static Path file() {
      return FeatureConfig.dir().resolve("excavator_tracker.json");
   }

   private Data data() {
      if (!this.loaded) {
         this.loaded = true;
         try {
            if (Files.exists(file())) {
               Data d = GSON.fromJson(Files.readString(file()), Data.class);
               if (d != null) {
                  if (d.items == null) d.items = new LinkedHashMap<>();
                  if (d.names == null) d.names = new LinkedHashMap<>();
                  this.total = d;
               }
            }
         } catch (Exception ignored) {
         }
      }
      return c().mode == 1 ? this.session : this.total;
   }

   private void saveData() {
      try {
         Files.createDirectories(FeatureConfig.dir());
         SafeFiles.writeString(file(), GSON.toJson(this.total));
      } catch (Exception ignored) {
      }
   }

   // ---------------------------------------------------------------- chat

   @Override
   public void init() {
      Config.get();
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         try {
            this.onChat(msg.getString());
         } catch (Exception ignored) {
         }
      });
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Excavator Profit Tracker", () -> c().pos, def, () -> size(this.lines(true))[0], () -> size(this.lines(true))[1],
         g -> this.draw(g, this.lines(true)), () -> c().save(), this::isEnabled));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("excavator_tracker"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() != null) return;
         if (!"Fossil Research Center".equals(Area.current())) return;
         this.drawAt(g, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
      });
      // In the excavator's start menu too (SkyHanni shows it there), at the same spot.
      ContainerHooks.OVERLAYS.add((s, g, mx, my) -> {
         if (this.isEnabled() && Excavator.inStartMenu(s)) this.drawAt(g, s.width, s.height);
      });
   }

   private void onChat(String raw) {
      String plain = Skyblock.strip(raw);
      String t = plain.trim();
      if (t.equals("You didn't find anything. Maybe next time!")) {
         this.record(List.of());
         return;
      }
      if (t.equals("EXCAVATION COMPLETE")) {
         this.inLoot = true;
         this.loot.clear();
         return;
      }
      if (!this.inLoot) return;
      if (t.length() >= 20 && t.chars().allMatch(ch -> ch == '▬')) {
         this.inLoot = false;
         this.record(new ArrayList<>(this.loot));
         this.loot.clear();
         return;
      }
      if (!plain.startsWith("    ") || t.isEmpty()) return;
      Matcher m = AMOUNT.matcher(t);
      if (!m.matches()) return;
      String amt = m.group(1) != null ? m.group(1) : m.group(3);
      this.loot.add(new String[]{m.group(2).trim(), amt == null ? "1" : amt.replace(",", "")});
   }

   private void record(List<String[]> drops) {
      Config c = c();
      this.data(); // loads the saved total first
      for (Data d : new Data[]{this.total, this.session}) {
         d.excavations++;
         for (String[] drop : drops) {
            String name = drop[0];
            long n;
            try {
               n = Long.parseLong(drop[1]);
            } catch (NumberFormatException e) {
               n = 1;
            }
            if (name.equals("Glacite Powder")) {
               if (c.glacitePowder) d.powder += n;
               continue;
            }
            if (name.equals("Fossil Dust")) {
               if (c.fossilDust) d.dust += n;
               continue;
            }
            String id = idFor(name);
            d.items.merge(id, n, Long::sum);
            d.names.putIfAbsent(id, name);
         }
      }
      this.saveData();
   }

   /** SkyBlock id for a loot line's item name. */
   static String idFor(String name) {
      String n = null;
      Matcher b = BOOK.matcher(name);
      if (b.matches()) n = b.group(1);
      else if (name.startsWith("Enchanted Book (") && name.endsWith(")")) n = name.substring(16, name.length() - 1);
      Matcher r = n == null ? null : ROMAN.matcher(n);
      if (r != null && r.matches()) {
         return "ENCHANTMENT_" + r.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "") + "_" + roman(r.group(2));
      }
      String id = ItemValue.idByName(name);
      return id != null ? id : name.toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "");
   }

   private static int roman(String s) {
      int total = 0, prev = 0;
      for (int i = s.length() - 1; i >= 0; i--) {
         int v = switch (s.charAt(i)) {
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

   // ---------------------------------------------------------------- drawing

   private static double price(String id) {
      return ItemValue.unitPrice(id, c().priceSource == 1);
   }

   static String coins(double v) {
      String sign = v < 0 ? "-" : "";
      v = Math.abs(v);
      if (v >= 1e9) return sign + String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return sign + String.format(Locale.ROOT, "%.2fM", v / 1e6);
      if (v >= 1e3) return sign + String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return sign + String.format(Locale.ROOT, "%.0f", v);
   }

   /** {label, value} pairs. */
   private List<String[]> lines(boolean preview) {
      Config c = c();
      Data d = this.data();
      if (preview && d.excavations == 0) {
         d = new Data();
         d.excavations = 12;
         d.items.put("TUSK_FOSSIL", 1L);
         d.names.put("TUSK_FOSSIL", "Tusk Fossil");
         d.dust = 2_400;
         d.powder = 9_600;
      }
      List<String[]> out = new ArrayList<>();
      out.add(new String[]{"§e§lExcavation Profit" + (c.mode == 1 ? " §7(session)" : ""), ""});
      double profit = 0;
      List<Object[]> items = new ArrayList<>();
      for (Map.Entry<String, Long> e : d.items.entrySet()) {
         double v = price(e.getKey()) * e.getValue();
         profit += v;
         items.add(new Object[]{e.getKey(), e.getValue(), v});
      }
      items.sort((a, b) -> Double.compare((double) b[2], (double) a[2]));
      int shown = 0;
      for (Object[] it : items) {
         if (shown++ >= c.maxItems) break;
         double v = (double) it[2];
         out.add(new String[]{"§7" + String.format(Locale.ROOT, "%,d", (long) it[1]) + "x §f" + d.names.getOrDefault((String) it[0], (String) it[0]), v > 0 ? "§6" + coins(v) : "§8?"});
      }
      double scrap = price(Excavator.SCRAP);
      if (c.fossilDust && d.dust > 0) {
         double v = scrap / 500.0 * d.dust;
         profit += v;
         out.add(new String[]{"§7" + String.format(Locale.ROOT, "%,d", d.dust) + "x §fFossil Dust", "§6" + coins(v)});
      }
      if (c.glacitePowder && d.powder > 0) {
         out.add(new String[]{"§bGlacite Powder", "§e" + String.format(Locale.ROOT, "%,d", d.powder)});
      }
      out.add(new String[]{"§7Times excavated", "§e" + String.format(Locale.ROOT, "%,d", d.excavations)});
      double cost = scrap * d.excavations;
      profit -= cost;
      out.add(new String[]{"§7Scrap used", "§c-" + coins(cost)});
      out.add(new String[]{"§eTotal profit", (profit >= 0 ? "§a" : "§c") + coins(profit)});
      if (d.excavations > 0) {
         double per = profit / d.excavations;
         out.add(new String[]{"§ePer excavation", (per >= 0 ? "§a" : "§c") + coins(per)});
      }
      return out;
   }

   private static int[] size(List<String[]> ls) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (String[] l : ls) w = Math.max(w, Fonts.width(f, l[0]) + Fonts.width(f, l[1]) + 10);
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (ls.size() - 1) * 10};
   }

   private void drawAt(GuiGraphicsExtractor g, int w, int h) {
      HudPos p = c().pos;
      g.pose().pushMatrix();
      g.pose().translate(p.x(w), p.y(h));
      g.pose().scale(p.scale, p.scale);
      this.draw(g, this.lines(false));
      g.pose().popMatrix();
   }

   private void draw(GuiGraphicsExtractor g, List<String[]> ls) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      int[] sz = size(ls);
      if (c.background || HudStyle.themed()) HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      int y = HudStyle.textY(HudStyle.lineBoxH());
      for (String[] l : ls) {
         Fonts.text(g, f, l[0], HudStyle.padX(), y, 0xFFFFFFFF, true);
         if (!l[1].isEmpty()) Fonts.text(g, f, l[1], sz[0] - HudStyle.padX() - Fonts.width(f, l[1]), y, 0xFFFFFFFF, true);
         y += 10;
      }
   }
}
