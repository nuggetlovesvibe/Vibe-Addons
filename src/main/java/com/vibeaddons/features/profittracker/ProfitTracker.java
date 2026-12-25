package com.vibeaddons.features.profittracker;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * Profit Tracker: counts everything you gain (items landing in your inventory and items going straight to your sacks),
 * prices it with Bazaar / lowest BIN, and shows the total and the profit per hour. The clock only runs while you're
 * actually gaining things, so AFK time doesn't drag the rate down.
 */
public final class ProfitTracker extends Feature {
   public static final ProfitTracker INSTANCE = new ProfitTracker();
   private static final String ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items";
   private static final Pattern SACK_LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?) \\(.+\\)\\s*$");
   static final String[] PRICES = {"Highest (NPC or market)", "Bazaar instant sell / BIN", "Bazaar sell offer / BIN", "NPC sell price"};
   static final String[] GEM_PRICES = {"NPC (Rough & Flawed)", "NPC (all gemstones)", "Same as other items"};

   static final class Entry {
      final String key;
      String name;
      long count;

      Entry(String key, String name) {
         this.key = key;
         this.name = name;
      }
   }

   private final Map<String, Entry> gained = new LinkedHashMap<>();
   private Map<String, Integer> lastInv;
   private boolean screenWasOpen;
   private long activeMs;
   private long lastTick;
   private long lastGain;
   private boolean paused;
   private static volatile Map<String, String> nameToId;
   private static volatile Map<String, Double> npcPrices = Map.of();
   private static volatile boolean loadingNames;

   private ProfitTracker() {
      super("profittracker", "Profit Tracker", "Tracks everything you gain and your profit per hour", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "$";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Profit Tracker", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), this::isEnabled));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("profit_tracker"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         if (c().hideWhenEmpty && this.gained.isEmpty()) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         long now = System.currentTimeMillis();
         long dt = this.lastTick == 0L ? 0L : Math.min(1000L, now - this.lastTick);
         this.lastTick = now;
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.lastInv = null;
            return;
         }
         if (!this.paused && !this.gained.isEmpty() && now - this.lastGain < c().idleMinutes * 60_000L) {
            this.activeMs += dt;
         }
         this.diffInventory(mc);
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled() && !this.paused && c().sacks) {
            try {
               this.onChat(message);
            } catch (Exception ignored) {
            }
         }
      });
   }

   void reset() {
      this.gained.clear();
      this.activeMs = 0L;
      this.lastInv = null;
   }

   private void add(String key, String name, long count) {
      if (count <= 0 || key == null) {
         return;
      }
      Entry e = this.gained.computeIfAbsent(key, k -> new Entry(k, name));
      if (e.name == null || e.name.isEmpty()) {
         e.name = name;
      }
      e.count += count;
      this.lastGain = System.currentTimeMillis();
   }

   // ---------------------------------------------------------------- inventory

   private void diffInventory(Minecraft mc) {
      // Items moved in or out of chests, storage, trades etc. aren't gains: only compare while no screen is open,
      // and take a fresh snapshot once a screen closes.
      boolean open = mc.gui.screen() != null;
      if (open) {
         this.screenWasOpen = true;
         return;
      }
      LocalPlayer p = mc.player;
      Map<String, Integer> now = new HashMap<>();
      Map<String, String> names = new HashMap<>();
      for (int i = 0; i < 36; i++) {
         ItemStack st = p.getInventory().getItem(i);
         if (st.isEmpty()) {
            continue;
         }
         String key = ItemValue.priceKey(st);
         if (key == null) {
            continue;
         }
         now.merge(key, st.getCount(), Integer::sum);
         names.putIfAbsent(key, Skyblock.strip(st.getHoverName().getString()));
      }
      if (this.lastInv != null && !this.screenWasOpen && !this.paused && c().inventory) {
         for (Map.Entry<String, Integer> e : now.entrySet()) {
            int before = this.lastInv.getOrDefault(e.getKey(), 0);
            if (e.getValue() > before) {
               this.add(e.getKey(), names.get(e.getKey()), e.getValue() - before);
            }
         }
         // Items that left the inventory (compacted into enchanted items, used up, dropped) come off what was gained,
         // so 160 Mithril turning into 1 Enchanted Mithril isn't counted twice.
         for (Map.Entry<String, Integer> e : this.lastInv.entrySet()) {
            int after = now.getOrDefault(e.getKey(), 0);
            Entry g = this.gained.get(e.getKey());
            if (after < e.getValue() && g != null) {
               g.count = Math.max(0L, g.count - (e.getValue() - after));
               if (g.count == 0L) {
                  this.gained.remove(e.getKey());
               }
            }
         }
      }
      this.screenWasOpen = false;
      this.lastInv = now;
   }

   // ---------------------------------------------------------------- sacks

   private void onChat(Component message) {
      String plain = Skyblock.strip(message.getString());
      if (!plain.startsWith("[Sacks]")) {
         return;
      }
      List<Component> hovers = new ArrayList<>();
      collectHovers(message, hovers);
      Map<String, String> ids = names();
      for (Component hover : hovers) {
         for (String line : Skyblock.strip(hover.getString()).split("\n")) {
            Matcher m = SACK_LINE.matcher(line);
            if (!m.find() || !m.group(1).equals("+")) {
               continue;
            }
            String name = m.group(3).trim();
            String id = ids == null ? null : ids.get(name.toLowerCase(Locale.ROOT));
            if (id == null) {
               id = name.toUpperCase(Locale.ROOT).replace(' ', '_');
            }
            this.add(id, name, Long.parseLong(m.group(2).replace(",", "")));
         }
      }
   }

   private static void collectHovers(Component c, List<Component> out) {
      HoverEvent ev = c.getStyle().getHoverEvent();
      if (ev instanceof HoverEvent.ShowText st && !out.contains(st.value())) {
         out.add(st.value());
      }
      for (Component s : c.getSiblings()) {
         collectHovers(s, out);
      }
   }

   private static Path namesCache() {
      return FeatureConfig.dir().resolve("items_cache.json");
   }

   /** Item display name (lowercase) to SkyBlock id, from Hypixel's public item list; null until loaded. */
   public static Map<String, String> names() {
      if (nameToId == null && !loadingNames) {
         loadingNames = true;
         CompletableFuture.runAsync(() -> {
            String json = null;
            try {
               HttpClient http = com.vibeaddons.core.util.Http.CLIENT;
               HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(ITEMS_URL)).timeout(Duration.ofSeconds(20))
                  .header("User-Agent", "VibeAddons").GET().build(), HttpResponse.BodyHandlers.ofString());
               if (r.statusCode() == 200) {
                  json = r.body();
                  Files.createDirectories(FeatureConfig.dir());
                  Files.writeString(namesCache(), json);
               }
            } catch (Exception ignored) {
            }
            try {
               if (json == null && Files.exists(namesCache())) {
                  json = Files.readString(namesCache());
               }
               if (json == null) {
                  loadingNames = false;
                  return;
               }
               Map<String, String> out = new HashMap<>();
               Map<String, Double> npc = new HashMap<>();
               for (JsonElement el : new Gson().fromJson(json, JsonObject.class).getAsJsonArray("items")) {
                  JsonObject o = el.getAsJsonObject();
                  if (o.has("name") && o.has("id")) {
                     out.putIfAbsent(Skyblock.strip(o.get("name").getAsString()).toLowerCase(Locale.ROOT), o.get("id").getAsString());
                  }
                  if (o.has("id") && o.has("npc_sell_price")) {
                     npc.put(o.get("id").getAsString(), o.get("npc_sell_price").getAsDouble());
                  }
               }
               npcPrices = npc;
               nameToId = out;
            } catch (Exception e) {
               loadingNames = false;
            }
         });
      }
      return nameToId;
   }

   private static boolean isGem(String key) {
      return key.endsWith("_GEM") && (key.startsWith("ROUGH_") || key.startsWith("FLAWED_") || key.startsWith("FINE_")
         || key.startsWith("FLAWLESS_") || key.startsWith("PERFECT_"));
   }

   /** Value of one item with the chosen price source. */
   static double price(String key) {
      names(); // also loads NPC prices
      Config c = c();
      double npc = npcPrices.getOrDefault(key, 0.0);
      if (isGem(key) && npc > 0.0 && (c.gemPrice == 1 || c.gemPrice == 0 && (key.startsWith("ROUGH_") || key.startsWith("FLAWED_")))) {
         return npc;
      }
      return switch (c.priceSource) {
         case 1 -> ItemValue.unitPrice(key, false);
         case 2 -> ItemValue.unitPrice(key, true);
         case 3 -> npc;
         default -> Math.max(npc, ItemValue.unitPrice(key, false));
      };
   }

   // ---------------------------------------------------------------- drawing

   static String coins(double v) {
      if (v >= 1e9) return String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return String.format(Locale.ROOT, "%.2fM", v / 1e6);
      if (v >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return String.format(Locale.ROOT, "%.0f", v);
   }

   private static String time(long ms) {
      long s = ms / 1000L;
      return s >= 3600 ? s / 3600 + "h " + s / 60 % 60 + "m" : s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
   }

   /** Lines as {label, value, colourIndex}. */
   private List<Object[]> lines(boolean preview) {
      Config c = c();
      List<Entry> list = new ArrayList<>(this.gained.values());
      long active = this.activeMs;
      if (preview && list.isEmpty()) {
         Entry a = new Entry("MITHRIL_ORE", "Mithril");
         a.count = 4_820;
         Entry b = new Entry("TITANIUM_ORE", "Titanium");
         b.count = 31;
         list = List.of(a, b);
         active = 754_000L;
      }
      double total = 0.0;
      List<Object[]> items = new ArrayList<>();
      for (Entry e : list) {
         double v = price(e.key) * e.count;
         total += v;
         items.add(new Object[]{e, v});
      }
      items.sort((x, y) -> Double.compare((double)y[1], (double)x[1]));
      List<Object[]> out = new ArrayList<>();
      out.add(new Object[]{this.paused ? "Profit Tracker §7(paused)" : "Profit Tracker", "", c.titleColor});
      int n = 0;
      for (Object[] it : items) {
         if (n++ >= c.maxItems) {
            break;
         }
         Entry e = (Entry)it[0];
         double v = (double)it[1];
         out.add(new Object[]{String.format(Locale.ROOT, "%,dx ", e.count) + e.name, v > 0 ? " " + coins(v) : " ?", c.itemColor});
      }
      double hours = active / 3_600_000.0;
      out.add(new Object[]{"Total: ", coins(total), c.totalColor});
      // A rate from the first few seconds is meaningless (one drop / 2 seconds = millions per hour).
      out.add(new Object[]{"Per hour: ", active >= 60_000L ? coins(total / hours) + "/h" : "§7after 1m", c.totalColor});
      if (c.showTime) {
         out.add(new Object[]{"Time: ", time(active), c.itemColor});
      }
      return out;
   }

   private int[] size(boolean preview) {
      return size(this.lines(preview));
   }

   private static int[] size(List<Object[]> ls) {
      Font f = Minecraft.getInstance().font;
      int w = 0;
      for (Object[] l : ls) {
         w = Math.max(w, Fonts.width(f, (String)l[0]) + Fonts.width(f, (String)l[1]) + 6);
      }
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (ls.size() - 1) * 10};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      // Lines are built once per draw (sorting and number formatting), not once for the size and again to draw.
      List<Object[]> ls = this.lines(preview);
      int[] sz = size(ls);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int y = HudStyle.textY(HudStyle.lineBoxH());
      for (Object[] l : ls) {
         String label = (String)l[0];
         String value = (String)l[1];
         int color = Colors.argb((int)l[2]);
         text(g, f, label, HudStyle.padX(), y, color, c.textShadow);
         if (!value.isEmpty()) {
            text(g, f, value, sz[0] - HudStyle.padX() - Fonts.width(f, value), y, Colors.argb(c.valueColor), c.textShadow);
         }
         y += 10;
      }
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean inventory = true;
      public boolean sacks = true;
      public int priceSource = 0;
      public int gemPrice = 0;
      public int idleMinutes = 2;
      public int maxItems = 6;
      public boolean showTime = true;
      public boolean hideWhenEmpty = false;
      public int titleColor = 6;
      public int itemColor = 7;
      public int valueColor = 14;
      public int totalColor = 10;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.78F, 0.30F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("profittracker", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("profittracker", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Profit Tracker", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Paused", () -> INSTANCE.paused, v -> INSTANCE.paused = v));
         this.rows.add(new Link("Reset session", () -> "Reset", () -> {
            INSTANCE.reset();
            return null;
         }));
         this.rows.add(new Header("Tracking"));
         this.rows.add(new Toggle("Items in your inventory", () -> c.inventory, v -> c.inventory = v));
         this.rows.add(new Toggle("Items sent to sacks", () -> c.sacks, v -> c.sacks = v));
         this.rows.add(new Dropdown("Price", PRICES, () -> c.priceSource, v -> c.priceSource = v));
         this.rows.add(new Dropdown("Gemstone price", GEM_PRICES, () -> c.gemPrice, v -> c.gemPrice = v));
         this.rows.add(new Slider("Pause clock after", 1.0, 15.0, 1.0, () -> c.idleMinutes, v -> c.idleMinutes = (int)Math.round(v), v -> Math.round(v) + "m idle"));
         this.rows.add(new Header("HUD"));
         this.rows.add(new Slider("Items shown", 0.0, 15.0, 1.0, () -> c.maxItems, v -> c.maxItems = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Show time", () -> c.showTime, v -> c.showTime = v));
         this.rows.add(new Toggle("Hide until something is gained", () -> c.hideWhenEmpty, v -> c.hideWhenEmpty = v));
         this.rows.add(new ColorPicker("Title colour", () -> c.titleColor, v -> c.titleColor = v));
         this.rows.add(new ColorPicker("Item colour", () -> c.itemColor, v -> c.itemColor = v));
         this.rows.add(new ColorPicker("Value colour", () -> c.valueColor, v -> c.valueColor = v));
         this.rows.add(new ColorPicker("Total colour", () -> c.totalColor, v -> c.totalColor = v));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
