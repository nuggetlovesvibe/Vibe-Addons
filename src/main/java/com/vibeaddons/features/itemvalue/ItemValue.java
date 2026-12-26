package com.vibeaddons.features.itemvalue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Item Value: adds the item's price to the bottom of its tooltip, using SkyCofl (sky.coflnet.com) data.
 * Auction House items show the lowest matching BIN, Cofl's estimate from similar sales (median), its sell volume and the
 * full craft cost (base craft plus every modifier). Bazaar items show instant buy / sell for the stack, weekly buy / sell
 * volume and craft cost. See {@link CoflPrices} for fetching, caching and rate limits.
 *
 * <p>{@link #unitPrice} (used by the Profit Tracker) still reads bulk price lists.
 */
public final class ItemValue extends Feature {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_TRAILING_ZEROS = java.util.regex.Pattern.compile("0+$");
   public static final ItemValue INSTANCE = new ItemValue();
   private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
   private static final String[] BIN_SOURCES = {"https://sky.coflnet.com/api/prices/neu", "https://lb.tricked.dev/lowestbins"};
   private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;
   private static final Gson GSON = new Gson();

   /** id → {instant buy, instant sell}. */
   private static volatile Map<String, double[]> bazaar = Map.of();
   /** id → {lowest sell offer, highest buy order}. */
   private static volatile Map<String, double[]> tops = Map.of();
   private static volatile Map<String, Double> bins = Map.of();
   private static long bazaarAt;
   private static long binsAt;
   private static boolean bazaarBusy;
   private static boolean binsBusy;
   private static final String ITEMS = "https://api.hypixel.net/v2/resources/skyblock/items";
   /** id → motes sell price (Rift and Rift-transferable items). */
   private static volatile Map<String, Double> motes = Map.of();
   /** lowercase plain item name → SkyBlock id (for menu items without an id, like sack contents). */
   private static volatile Map<String, String> names = Map.of();
   private static volatile java.util.Set<String> itemIds = java.util.Set.of();
   private static final String[] UPGRADE_KEYS = {"category", "upgrade_costs", "gemstone_slots", "dungeon_item_conversion_cost", "prestige"};
   /** id → what Hypixel's item list says about upgrading it ({@link #UPGRADE_KEYS} only). */
   private static volatile Map<String, JsonObject> upgrades = Map.of();
   private static final java.util.regex.Pattern NEW_ID = java.util.regex.Pattern.compile(
      "(?!RUNE_|ENCHANTMENT_|NEW_YEAR_CAKE_|ESSENCE_|SHARD_|ATTRIBUTE_SHARD_|SKYBLOCK_)(?!.*_SKINNED_)[A-Z][A-Z0-9_]+");
   private static long motesAt;
   private static boolean motesBusy;

   private ItemValue() {
      super("itemvalue", "Item Value", "Adds SkyCofl prices to item tooltips: lowest BIN, value of similar auctions, volume and full craft cost, or Bazaar buy / sell", Category.MISC, false);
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
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      CoflPrices.start();
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         if (this.isEnabled() && Skyblock.inSkyblock()) {
            try {
               append(stack, lines);
            } catch (Throwable ignored) {
            }
         }
      });
   }

   /**
    * Price of one item by its price-list key (see {@link #key}): Bazaar instant-sell (or sell-offer) price, else lowest BIN,
    * else 0. Keeps the price lists loaded even when the tooltip module is off.
    */
   public static double unitPrice(String key, boolean sellOffer) {
      refresh(false);
      if (key == null) {
         return 0.0;
      }
      double[] bz = bazaar.get(key);
      if (bz == null && key.contains(";")) {
         String[] parts = key.split(";");
         bz = bazaar.get("ENCHANTMENT_" + parts[0] + "_" + parts[1]);
      }
      if (bz != null) {
         return sellOffer ? bz[0] : bz[1];
      }
      Double bin = bins.get(key);
      return bin != null ? bin : tooNew(key) ? CoflPrices.newItemBin(key) : 0.0;
   }

   /** Bazaar price of an item, 0 when the Bazaar doesn't sell it. */
   public static double bazaarPrice(String key) {
      return onBazaar(key) ? unitPrice(key, true) : 0.0;
   }

   /** What an item usually costs on the Auction House, whether or not one is listed now. 0 when it isn't sold there. */
   public static double usualBin(String key) {
      refresh(false);
      return bins.getOrDefault(key, 0.0);
   }

   /** Lowest BIN listed right now: 0 = none, -1 = not looked up yet (see {@link #wantListed}). */
   public static double listedBin(String key) {
      return CoflPrices.listed(key);
   }

   /** Looks up the lowest BIN of these items in the background, first ones first. */
   public static void wantListed(java.util.Collection<String> keys) {
      CoflPrices.wantListed(keys);
   }

   /** An item none of the bulk lists know, like a skin in its first days: its price has to be asked for by itself. */
   private static boolean tooNew(String key) {
      refreshMotes();
      return !bins.isEmpty() && !bazaar.isEmpty() && !itemIds.isEmpty() && !itemIds.contains(key) && NEW_ID.matcher(key).matches();
   }

   /** Star costs, gem slots and category of an item, or null (unknown item, or the list hasn't loaded yet). */
   static JsonObject upgradeInfo(String id) {
      refreshMotes();
      return upgrades.get(id);
   }

   /** Goes up when a new item gets its first price. */
   public static int newPrices() {
      return CoflPrices.newPrices();
   }

   static boolean binsLoaded() {
      return !bins.isEmpty();
   }

   /** Whether the Bazaar sells this price-list key (false until the price list has loaded). */
   public static boolean onBazaar(String key) {
      refresh(false);
      return key != null && bazaar.containsKey(bazaarId(key));
   }

   /** False until the Bazaar's product list has arrived, when {@link #onBazaar} can't tell yet. */
   public static boolean bazaarLoaded() {
      refresh(false);
      return !bazaar.isEmpty();
   }

   /** Bazaar product id of a price-list key: ENCHANTMENT_NAME_LEVEL for books, else the key itself. */
   static String bazaarId(String key) {
      String[] p = key.split(";");
      return p.length == 2 && !bazaar.containsKey(key) ? "ENCHANTMENT_" + p[0] + "_" + p[1] : key;
   }

   /** {lowest sell offer, highest buy order} on the Bazaar right now (up to a minute old), or null. 0 = no such order. */
   static double[] topOrders(String key) {
      refresh(false);
      return key == null ? null : tops.get(bazaarId(key));
   }

   private static double firstPrice(JsonObject product, String list) {
      return product.get(list) instanceof com.google.gson.JsonArray a && !a.isEmpty() ? a.get(0).getAsJsonObject().get("pricePerUnit").getAsDouble() : 0;
   }

   /** Price-list key of a stack, or null. */
   public static String priceKey(ItemStack stack) {
      try {
         return key(stack);
      } catch (Exception e) {
         return null;
      }
   }

   static void refresh(boolean force) {
      long now = System.currentTimeMillis();
      if (!bazaarBusy && (force || now - bazaarAt > 60_000L)) {
         bazaarBusy = true;
         bazaarAt = now;
         CompletableFuture.runAsync(ItemValue::loadBazaar).whenComplete((v, t) -> bazaarBusy = false);
      }
      if (!binsBusy && (force || now - binsAt > 300_000L)) {
         binsBusy = true;
         binsAt = now;
         CompletableFuture.runAsync(ItemValue::loadBins).whenComplete((v, t) -> binsBusy = false);
      }
   }

   private static void refreshMotes() {
      long now = System.currentTimeMillis();
      if (!motesBusy && now - motesAt > 3_600_000L) {
         motesBusy = true;
         motesAt = now;
         CompletableFuture.runAsync(ItemValue::loadMotes).whenComplete((v, t) -> motesBusy = false);
      }
   }

   private static void loadMotes() {
      try {
         String body = get(ITEMS);
         if (body == null) {
            motesAt = System.currentTimeMillis() - 3_540_000L;
            return;
         }
         Map<String, Double> out = new HashMap<>();
         Map<String, String> byName = new HashMap<>();
         java.util.Set<String> ids = new java.util.HashSet<>();
         Map<String, JsonObject> ups = new HashMap<>();
         for (JsonElement e : GSON.fromJson(body, JsonObject.class).getAsJsonArray("items")) {
            JsonObject o = e.getAsJsonObject();
            if (!o.has("id")) {
               continue;
            }
            String id = o.get("id").getAsString();
            ids.add(id);
            JsonObject up = new JsonObject();
            for (String k : UPGRADE_KEYS) {
               if (o.has(k)) {
                  up.add(k, o.get(k));
               }
            }
            if (up.size() > 0) {
               ups.put(id, up);
            }
            if (o.has("motes_sell_price")) {
               out.put(id, o.get("motes_sell_price").getAsDouble());
            }
            if (o.has("name")) {
               byName.putIfAbsent(com.vibeaddons.core.util.Skyblock.strip(o.get("name").getAsString()).toLowerCase(Locale.ROOT), id);
            }
         }
         motes = out;
         names = byName;
         itemIds = ids;
         upgrades = ups;
      } catch (Exception ignored) {
         motesAt = System.currentTimeMillis() - 3_540_000L; // retry in a minute
      }
   }

   /** SkyBlock id for a plain item name ("Enchanted Diamond" → ENCHANTED_DIAMOND), or null while unknown / not loaded. */
   public static String idByName(String plainName) {
      refreshMotes();
      if (plainName == null) {
         return null;
      }
      String name = plainName.trim().toLowerCase(Locale.ROOT);
      String id = names.get(name);
      // Hypixel's list leaves out skins; the item repo has them.
      return id != null || !name.endsWith(" skin") ? id : com.vibeaddons.features.itemlist.ItemRepo.skinId(name);
   }

   /** "Motes: 1.2K" line for Rift and Rift-transferable items, or null. */
   private static Component moteLine(ItemStack stack, int n) {
      refreshMotes();
      Double m = motes.get(ItemData.id(stack));
      if (m == null || m <= 0) {
         return null;
      }
      return Component.literal("§dMotes: §5" + (n > 1 ? shortNum(m * n) + " §7(§5" + shortNum(m) + " each§7)" : shortNum(m)));
   }

   private static String get(String url) throws Exception {
      HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
         .header("User-Agent", "VibeAddons").GET().build(), HttpResponse.BodyHandlers.ofString());
      return r.statusCode() == 200 ? r.body() : null;
   }

   private static void loadBazaar() {
      try {
         String body = get(BAZAAR);
         if (body == null) {
            return;
         }
         JsonObject products = GSON.fromJson(body, JsonObject.class).getAsJsonObject("products");
         Map<String, double[]> out = new HashMap<>();
         Map<String, double[]> best = new HashMap<>();
         for (Map.Entry<String, JsonElement> e : products.entrySet()) {
            // Hypixel names these from the buyer's side: buy_summary lists sell offers, sell_summary buy orders.
            JsonObject product = e.getValue().getAsJsonObject();
            best.put(e.getKey(), new double[]{firstPrice(product, "buy_summary"), firstPrice(product, "sell_summary")});
            JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
            if (q != null) {
               out.put(e.getKey(), new double[]{q.get("buyPrice").getAsDouble(), q.get("sellPrice").getAsDouble()});
            }
         }
         bazaar = out;
         tops = best;
      } catch (Exception ignored) {
         bazaarAt = System.currentTimeMillis() - 45_000L; // retry soon
      }
   }

   private static void loadBins() {
      Map<String, Double> out = new HashMap<>();
      for (String src : BIN_SOURCES) {
         try {
            String body = get(src);
            if (body == null) {
               continue;
            }
            JsonObject o = GSON.fromJson(body, JsonObject.class);
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
               if (e.getValue().isJsonPrimitive()) {
                  out.putIfAbsent(e.getKey(), e.getValue().getAsDouble());
               }
            }
         } catch (Exception ignored) {
         }
      }
      if (!out.isEmpty()) {
         bins = out;
      } else {
         binsAt = System.currentTimeMillis() - 240_000L;
      }
   }

   /** The price-list name of an item: its SkyBlock id, or NAME;tier for pets and NAME;level for single-enchant books. */
   static String key(ItemStack stack) {
      String id = ItemData.id(stack);
      if (id.isEmpty()) {
         return null;
      }
      CompoundTag tag = ItemData.tag(stack);
      if (id.equals("PET") && tag != null) {
         String info = tag.getStringOr("petInfo", "");
         if (!info.isEmpty()) {
            JsonObject p = GSON.fromJson(info, JsonObject.class);
            String type = p.has("type") ? p.get("type").getAsString() : "";
            String tier = p.has("tier") ? p.get("tier").getAsString() : "";
            for (int i = 0; i < TIERS.length; i++) {
               if (TIERS[i].equals(tier)) {
                  return type + ";" + i;
               }
            }
         }
      }
      if (id.equals("ENCHANTED_BOOK") && tag != null) {
         CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
         if (ench.size() == 1) {
            String name = ench.keySet().iterator().next();
            return name.toUpperCase(Locale.ROOT) + ";" + ench.getIntOr(name, 1);
         }
      }
      return id;
   }

   /** SkyCofl item tag: PET_TYPE for pets, ENCHANTMENT_NAME_LEVEL for single-enchant books, RUNE_TYPE for runes. */
   static String coflTag(ItemStack stack) {
      String id = ItemData.id(stack);
      if (id.isEmpty()) {
         return null;
      }
      CompoundTag tag = ItemData.tag(stack);
      if (id.equals("PET")) {
         String info = tag.getStringOr("petInfo", "");
         if (!info.isEmpty()) {
            JsonObject p = GSON.fromJson(info, JsonObject.class);
            if (p.has("type")) {
               return "PET_" + p.get("type").getAsString();
            }
         }
      }
      if (id.equals("ENCHANTED_BOOK")) {
         CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
         if (ench.size() == 1) {
            String name = ench.keySet().iterator().next();
            return "ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + ench.getIntOr(name, 1);
         }
      }
      if (id.equals("RUNE") || id.equals("UNIQUE_RUNE")) {
         CompoundTag runes = tag.getCompoundOrEmpty("runes");
         if (runes.size() == 1) {
            return "RUNE_" + runes.keySet().iterator().next().toUpperCase(Locale.ROOT);
         }
      }
      return id;
   }

   private static void append(ItemStack stack, List<Component> lines) {
      List<Component> before = new ArrayList<>(lines);
      appendPrices(stack, lines);
      Config c = c();
      if (!c.showMotes) {
         return;
      }
      Component mote = moteLine(stack, c.multiplyStack ? Math.max(1, stack.getCount()) : 1);
      if (mote != null) {
         if (c.blankLine && lines.size() == before.size()) {
            lines.add(Component.empty());
         }
         lines.add(mote);
      }
   }

   private static void appendPrices(ItemStack stack, List<Component> lines) {
      String tag = coflTag(stack);
      if (tag == null || !CoflPrices.tagsLoaded()) {
         CoflPrices.start();
         return;
      }
      Config c = c();
      int count = Math.max(1, stack.getCount());
      List<Component> out = new ArrayList<>();
      if (CoflPrices.onBazaar(tag)) {
         CoflPrices.Bz bz = CoflPrices.bz(stack, tag);
         if (bz == null) {
            return;
         }
         int n = c.multiplyStack ? count : 1;
         String buy = c.showBuy ? L + "Buy: " + V + priced(bz.buy(), n) : "";
         String sell = c.showSell ? L + "Sell: " + V + priced(bz.sell(), n) : "";
         if (!buy.isEmpty() || !sell.isEmpty()) {
            out.add(Component.literal(buy + (buy.isEmpty() || sell.isEmpty() ? "" : " ") + sell));
         }
         if (c.showVolume) {
            out.add(Component.literal(L + "Vol: " + V + shortNum(bz.buyWeek()) + "/" + shortNum(bz.sellWeek())));
         }
         if (c.showCraft && bz.craft() > 0) {
            out.add(Component.literal(L + "Full Craft Cost: " + V + priced(bz.craft(), n)));
         }
      } else {
         CoflPrices.Ah ah = CoflPrices.ah(stack, tag);
         if (ah == null) {
            return;
         }
         int n = c.multiplyStack ? count : 1;
         // Raw lbin: cheapest BIN listed right now for the item id, ignoring its modifiers. Falls back to the bulk
         // SkyCofl list (smoothed, can lag the live AH by a lot) until the live price loads.
         Long live = c.showRawLbin ? CoflPrices.liveBin(tag) : null;
         Double raw = live == null ? null : (double) live;
         if (raw == null) {
            refresh(false);
            String rawKey = key(stack);
            raw = rawKey == null ? null : bins.get(rawKey);
         }
         String lb = c.showLbin && ah.lbin() > 0 ? L + "lbin: " + V + big(ah.lbin() * (double) n) : "";
         String rl = c.showRawLbin && raw != null && raw > 0 ? L + "Raw lbin: " + V + big(raw * n) : "";
         if (!lb.isEmpty() || !rl.isEmpty()) {
            out.add(Component.literal(lb + (lb.isEmpty() || rl.isEmpty() ? "" : " ") + rl));
         }
         String med = c.showMedian && ah.median() > 0 ? L + "Med: " + V + big(ah.median() * (double) n) : "";
         String vol = c.showVolume ? L + "Vol: " + V + volume(ah.volume()) : "";
         if (!med.isEmpty() || !vol.isEmpty()) {
            out.add(Component.literal(med + (med.isEmpty() || vol.isEmpty() ? "" : " ") + vol));
         }
         if (c.showCraft && ah.craft() > 0) {
            out.add(Component.literal(L + "Full Craft Cost: " + V + shortNum(ah.craft() * (double) n)));
         }
      }
      if (out.isEmpty()) {
         return;
      }
      if (c.blankLine) {
         lines.add(Component.empty());
      }
      lines.addAll(out);
   }

   private static final String L = "§e";
   private static final String V = "§6";

   /** Stack total, with the per-item price in brackets when there is more than one. */
   private static String priced(double each, int n) {
      return n > 1 ? shortNum(each * n) + " §7(" + V + shortNum(each) + " each§7)" : shortNum(each);
   }

   /** Full number with commas (7,587,900), or short when "Short numbers" is on. */
   private static String big(double v) {
      return c().shortNumbers ? shortNum(v) : String.format(Locale.ROOT, "%,.0f", v);
   }

   private static String volume(double v) {
      return v >= 10 || v == Math.rint(v) ? shortNum(Math.round(v)) : trim(String.format(Locale.ROOT, "%.1f", v));
   }

   /** 7.5M, 32.5K, 28.13K, 984.9. */
   public static String shortNum(double v) {
      double a = Math.abs(v);
      if (a >= 1e12) return trim(String.format(Locale.ROOT, "%.2f", v / 1e12)) + "T";
      if (a >= 1e9) return trim(String.format(Locale.ROOT, "%.2f", v / 1e9)) + "B";
      if (a >= 1e6) return trim(String.format(Locale.ROOT, "%.2f", v / 1e6)) + "M";
      if (a >= 1e3) return trim(String.format(Locale.ROOT, "%.2f", v / 1e3)) + "K";
      return trim(String.format(Locale.ROOT, "%.1f", v));
   }

   private static String trim(String s) {
      if (s.indexOf('.') < 0) {
         return s;
      }
      s = RX_TRAILING_ZEROS.matcher(s).replaceAll("");
      return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
   }

   public static final class Config {
      private static Config instance;
      public boolean showBuy = true;
      public boolean showSell = true;
      public boolean showLbin = true;
      public boolean showRawLbin = true;
      public boolean showMedian = true;
      public boolean showVolume = true;
      public boolean showCraft = true;
      public boolean multiplyStack = true;
      /** Short lbin / median (7.59M) instead of full numbers (7,587,900). */
      public boolean shortNumbers = false;
      public boolean blankLine = true;
      /** Motes sell price on Rift and Rift-transferable items. */
      public boolean showMotes = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("itemvalue", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("itemvalue", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Item Value", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Lowest BIN (lbin)", () -> c.showLbin, v -> c.showLbin = v));
         this.rows.add(new Toggle("Raw lbin (lowest BIN of the base item)", () -> c.showRawLbin, v -> c.showRawLbin = v));
         this.rows.add(new Toggle("Value of similar auctions (Med)", () -> c.showMedian, v -> c.showMedian = v));
         this.rows.add(new Toggle("Volume", () -> c.showVolume, v -> c.showVolume = v));
         this.rows.add(new Toggle("Full craft cost", () -> c.showCraft, v -> c.showCraft = v));
         this.rows.add(new Toggle("Bazaar instant buy price", () -> c.showBuy, v -> c.showBuy = v));
         this.rows.add(new Toggle("Bazaar instant sell price", () -> c.showSell, v -> c.showSell = v));
         this.rows.add(new Toggle("Mote value (Rift items)", () -> c.showMotes, v -> c.showMotes = v));
         this.rows.add(new Toggle("Price for the whole stack", () -> c.multiplyStack, v -> c.multiplyStack = v));
         this.rows.add(new Toggle("Short lbin / Med (7.59M)", () -> c.shortNumbers, v -> c.shortNumbers = v));
         this.rows.add(new Toggle("Empty line above price", () -> c.blankLine, v -> c.blankLine = v));
         this.rows.add(new Link("Refresh prices now", () -> CoflPrices.cached() + " cached", () -> {
            CoflPrices.clear();
            refresh(true);
            return null;
         }));
         this.rows.add(new Link("Prices provided by SkyCofl", () -> "sky.coflnet.com", () -> null));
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
