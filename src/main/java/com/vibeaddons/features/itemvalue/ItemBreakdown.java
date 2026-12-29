package com.vibeaddons.features.itemvalue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.features.itemlist.ItemRepo;
import com.vibeaddons.features.profileviewer.SkyNetworth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * What an item is made of: the clean item plus everything applied to it, each at its full current price. Worked out here
 * from the item's own data, so the Estimated Item Value panel appears at once instead of waiting for a request per item.
 *
 * @param base     price of the clean item (0 = unknown)
 * @param parts    applied upgrades, in reading order
 * @param enchants enchants, most expensive first
 */
record ItemBreakdown(double base, List<Part> parts, List<Part> enchants) {
   private static final String[] MASTER_STARS = {"FIRST_MASTER_STAR", "SECOND_MASTER_STAR", "THIRD_MASTER_STAR", "FOURTH_MASTER_STAR", "FIFTH_MASTER_STAR"};
   /** {data key, price id, label} of upgrades that are applied some number of times. */
   private static final String[][] COUNTED = {
      {"art_of_war_count", "THE_ART_OF_WAR", "Art of War"}, {"artOfPeaceApplied", "THE_ART_OF_PEACE", "Art of Peace"},
      {"wood_singularity_count", "WOOD_SINGULARITY", "Wood Singularity"}, {"jalapeno_count", "JALAPENO_BOOK", "Jalapeno Book"},
      {"tuned_transmission", "TRANSMISSION_TUNER", "Transmission Tuners"}, {"mana_disintegrator_count", "MANA_DISINTEGRATOR", "Mana Disintegrators"},
      {"farming_for_dummies_count", "FARMING_FOR_DUMMIES", "Farming for Dummies"}, {"polarvoid", "POLARVOID_BOOK", "Polarvoid Books"},
      {"bookworm_books", "BOOKWORM_BOOK", "Bookworm Books"}, {"levelable_overclocks", "OVERCLOCKER_3000", "Overclockers"},
      {"sack_pss", "POCKET_SACK_IN_A_SACK", "Pocket Sack-in-a-Sack"}};

   /** One upgrade: its name (with § codes) and price for all of it, 0 when nobody sells it right now. */
   record Part(String label, double price) {
   }

   double total() {
      double t = this.base;
      for (Part p : this.parts) {
         t += p.price;
      }
      return t + this.enchantTotal();
   }

   double enchantTotal() {
      double t = 0;
      for (Part p : this.enchants) {
         t += p.price;
      }
      return t;
   }

   /** True when something on the item has no price, so the total is too low. */
   boolean missing() {
      return this.parts.stream().anyMatch(p -> p.price <= 0) || this.enchants.stream().anyMatch(p -> p.price <= 0);
   }

   boolean plain() {
      return this.parts.isEmpty() && this.enchants.isEmpty();
   }

   /**
    * @param tag   the item's SkyBlock data
    * @param base  price of the clean item, 0 when unknown
    * @param info  Hypixel's item list entry by id (null results are fine)
    * @param price current price of one item / Bazaar product by id, 0 when unknown
    */
   static ItemBreakdown of(CompoundTag tag, double base, Function<String, JsonObject> info, ToDoubleFunction<String> price) {
      return of(tag, base, List.of(), info, price);
   }

   /** Same, for an item made from a clean one priced as {@code base} plus {@code frags} (see {@link #frags}). */
   static ItemBreakdown of(CompoundTag tag, double base, List<Part> frags, Function<String, JsonObject> info, ToDoubleFunction<String> price) {
      String id = tag.getStringOr("id", "");
      JsonObject item = info.apply(id);
      if (item == null) {
         item = info.apply(id.startsWith("STARRED_") ? id.substring(8) : id);
      }
      if (item == null) {
         item = new JsonObject();
      }
      List<Part> out = new ArrayList<>(frags);
      int coins = num(tag, "additional_coins");
      if (coins > 0) {
         add(out, "§7Coins added", coins); // fragged Midas weapons take coins on top of the winning bid
      }
      if (base <= 0 && SkyNetworth.PRESTIGES.containsKey(id)) {
         base = prestige(id, info, price);
      }

      String reforge = tag.getStringOr("modifier", "");
      String stone = SkyNetworth.REFORGES.get(reforge);
      boolean accessory = item.has("category") && item.get("category").getAsString().equals("ACCESSORY");
      if (stone != null && !accessory) {
         add(out, "§7Reforge: §9" + title(reforge), price.applyAsDouble(stone));
      }
      if (num(tag, "rarity_upgrades") > 0) {
         add(out, "§6Recombobulated", price.applyAsDouble("RECOMBOBULATOR_3000"));
      }
      stars(out, tag, item, price);
      int books = num(tag, "hot_potato_count");
      int hot = Math.min(books, 10);
      if (hot > 0) {
         add(out, "§7Hot Potato Books §e" + hot + "/10", hot * price.applyAsDouble("HOT_POTATO_BOOK"));
      }
      if (books > hot) {
         add(out, "§7Fuming Potato Books §e" + (books - hot) + "/5", (books - hot) * price.applyAsDouble("FUMING_POTATO_BOOK"));
      }
      for (String[] c : COUNTED) {
         int n = num(tag, c[0]);
         if (n > 0) {
            add(out, "§7" + c[2] + (n > 1 ? " §e" + n + "x" : ""), n * price.applyAsDouble(c[1]));
         }
      }
      var scrolls = tag.getListOrEmpty("ability_scroll");
      for (int i = 0; i < scrolls.size(); i++) {
         named(out, "Scroll", scrolls.get(i).asString().orElse(""), price);
      }
      named(out, "Power Scroll", tag.getStringOr("power_ability_scroll", ""), price);
      if (num(tag, "ethermerge") > 0) {
         add(out, "§7Etherwarp", price.applyAsDouble("ETHERWARP_CONDUIT") + price.applyAsDouble("ETHERWARP_MERGER"));
      }
      if (num(tag, "divan_powder_coating") > 0) {
         add(out, "§7Divan Powder Coating", price.applyAsDouble("DIVAN_POWDER_COATING"));
      }
      if (id.equals("PULSE_RING")) {
         int n = Math.min(num(tag, "thunder_charge"), 5_000_000) / 50_000;
         if (n > 0) {
            add(out, "§7Thunder in a Bottle §e" + n + "x", n * price.applyAsDouble("THUNDER_IN_A_BOTTLE"));
         }
      }
      gems(out, tag, item, price);
      String enrichment = tag.getStringOr("talisman_enrichment", "");
      if (!enrichment.isEmpty()) {
         add(out, "§7Enrichment: §f" + title(enrichment), price.applyAsDouble("TALISMAN_ENRICHMENT_" + enrichment.toUpperCase(Locale.ROOT)));
      }
      for (String part : new String[]{"drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module"}) {
         named(out, "Part", tag.getStringOr(part, ""), price);
      }
      for (String part : new String[]{"line", "hook", "sinker"}) {
         named(out, title(part), tag.getCompoundOrEmpty(part).getStringOr("part", ""), price);
      }
      var boosters = tag.getListOrEmpty("boosters");
      for (int i = 0; i < boosters.size(); i++) {
         named(out, "Booster", boosters.get(i).asString().orElse("") + "_BOOSTER", price);
      }
      if (!id.equals("RUNE") && !id.equals("UNIQUE_RUNE")) {
         CompoundTag runes = tag.getCompoundOrEmpty("runes");
         for (String r : runes.keySet()) {
            String key = r.toUpperCase(Locale.ROOT);
            double v = price.applyAsDouble("RUNE_" + key + "_" + num(runes, r));
            add(out, "§7Rune: §f" + title(r) + " " + num(runes, r), v > 0 ? v : price.applyAsDouble("UNIQUE_RUNE_" + key));
         }
      }
      named(out, "Skin", tag.getStringOr("skin", ""), price);
      named(out, "Dye", tag.getStringOr("dye_item", ""), price);
      return new ItemBreakdown(base, out, enchants(tag, id, price));
   }

   /**
    * A pet: {@code base} is the cheapest similar pet, which already comes with its level, skin and item. Those two are
    * taken out of it so the lines still add up to that price.
    */
   static ItemBreakdown pet(JsonObject pet, double base, ToDoubleFunction<String> price) {
      List<Part> out = new ArrayList<>();
      double left = base;
      for (String k : new String[]{"heldItem", "skin"}) {
         if (!pet.has(k) || pet.get(k).isJsonNull()) {
            continue;
         }
         String v = pet.get(k).getAsString();
         double each = price.applyAsDouble(k.equals("skin") ? "PET_SKIN_" + v : v);
         if (each > 0 && each < left) {
            left -= each;
            add(out, "§7" + (k.equals("skin") ? "Skin" : "Pet Item") + ": §f" + title(v.startsWith("PET_ITEM_") ? v.substring(9) : v), each);
         }
      }
      return new ItemBreakdown(left, out, List.of());
   }

   /**
    * What turning the clean item into its fragged version took, from the crafting recipe of the fragged one.
    *
    * @param inputs what the recipe takes (null = empty slot)
    * @param clean  id of the clean item, which has to be one of them
    * @return a line per ingredient, or an empty list when the recipe isn't "clean item + fragments"
    */
   static List<Part> frags(List<ItemRepo.Stack> inputs, String clean, Function<String, String> name, ToDoubleFunction<String> price) {
      Map<String, Double> need = new LinkedHashMap<>();
      for (ItemRepo.Stack s : inputs) {
         if (s != null) {
            need.merge(s.id(), s.amount(), Double::sum);
         }
      }
      List<Part> out = new ArrayList<>();
      if (need.remove(clean) == null) {
         return out;
      }
      need.forEach((id, n) -> add(out, "§7Fragged: §f" + Math.round(n) + "x " + name.apply(id), n * price.applyAsDouble(id)));
      return out;
   }

   private static void add(List<Part> out, String label, double price) {
      out.add(new Part(label, Math.max(0, price)));
   }

   private static void named(List<Part> out, String kind, String id, ToDoubleFunction<String> price) {
      if (!id.isEmpty()) {
         add(out, "§7" + kind + ": §f" + title(id), price.applyAsDouble(id.toUpperCase(Locale.ROOT)));
      }
   }

   private static void stars(List<Part> out, CompoundTag tag, JsonObject item, ToDoubleFunction<String> price) {
      if (num(tag, "dungeon_item") > 0 && item.has("dungeon_item_conversion_cost")) {
         add(out, "§7Dungeonized", cost(item.getAsJsonObject("dungeon_item_conversion_cost"), price));
      }
      int stars = Math.max(num(tag, "dungeon_item_level"), num(tag, "upgrade_level"));
      if (stars <= 0 || !item.has("upgrade_costs")) {
         return;
      }
      JsonArray costs = item.getAsJsonArray("upgrade_costs");
      int normal = Math.min(stars, costs.size());
      double v = 0;
      for (int i = 0; i < normal; i++) {
         v += costs(costs.get(i), price);
      }
      add(out, "§7Stars §e" + normal + "/" + costs.size(), v);
      if (costs.size() <= 5 && stars > 5) {
         int master = Math.min(stars - 5, 5);
         double m = 0;
         for (int i = 0; i < master; i++) {
            m += price.applyAsDouble(MASTER_STARS[i]);
         }
         add(out, "§7Master Stars §c" + master + "/5", m);
      }
   }

   private static double costs(JsonElement e, ToDoubleFunction<String> price) {
      if (!e.isJsonArray()) {
         return cost(e.getAsJsonObject(), price);
      }
      double v = 0;
      for (JsonElement c : e.getAsJsonArray()) {
         v += cost(c.getAsJsonObject(), price);
      }
      return v;
   }

   /** One entry of a cost list: essence, coins or items. */
   private static double cost(JsonObject c, ToDoubleFunction<String> price) {
      double n = c.has("amount") ? c.get("amount").getAsDouble() : 1;
      if (c.has("essence_type")) {
         return n * price.applyAsDouble("ESSENCE_" + c.get("essence_type").getAsString());
      }
      if (c.has("coins")) {
         return c.get("coins").getAsDouble();
      }
      return c.has("item_id") ? n * price.applyAsDouble(c.get("item_id").getAsString()) : 0;
   }

   /** Kuudra armor nobody is selling at this tier: the next lower tier that is sold plus the upgrades up to this one. */
   private static double prestige(String id, Function<String, JsonObject> info, ToDoubleFunction<String> price) {
      double v = 0;
      for (String lower : SkyNetworth.PRESTIGES.get(id)) {
         JsonObject o = info.apply(lower);
         if (o != null && o.has("upgrade_costs")) {
            v += all(o.getAsJsonArray("upgrade_costs"), price);
         }
         if (o != null && o.has("prestige") && o.getAsJsonObject("prestige").has("costs")) {
            v += all(o.getAsJsonObject("prestige").getAsJsonArray("costs"), price);
         }
         double sold = price.applyAsDouble(lower);
         if (sold > 0) {
            return v + sold;
         }
      }
      return 0;
   }

   private static double all(JsonArray a, ToDoubleFunction<String> price) {
      double v = 0;
      for (JsonElement e : a) {
         v += costs(e, price);
      }
      return v;
   }

   private static void gems(List<Part> out, CompoundTag tag, JsonObject item, ToDoubleFunction<String> price) {
      CompoundTag gems = tag.getCompoundOrEmpty("gems");
      Set<String> open = new HashSet<>();
      var unlocked = gems.getListOrEmpty("unlocked_slots");
      for (int i = 0; i < unlocked.size(); i++) {
         open.add(unlocked.get(i).asString().orElse(""));
      }
      List<String> keys = new ArrayList<>(gems.keySet());
      keys.sort(null);
      for (String k : keys) {
         if (k.equals("unlocked_slots") || k.endsWith("_gem")) {
            continue;
         }
         Tag t = gems.get(k);
         String quality = t instanceof CompoundTag c ? c.getStringOr("quality", "") : t == null ? "" : t.asString().orElse("");
         String slot = k.replaceAll("_\\d+$", "");
         String gem = SkyNetworth.GEMSTONE_SLOTS.contains(slot) ? gems.getStringOr(k + "_gem", "") : slot;
         if (quality.isEmpty() || gem.isEmpty()) {
            continue;
         }
         open.add(k);
         add(out, "§7Gem: §d" + title(quality + "_" + gem), price.applyAsDouble((quality + "_" + gem + "_GEM").toUpperCase(Locale.ROOT)));
      }
      if (!item.has("gemstone_slots") || open.isEmpty()) {
         return;
      }
      // Slots are saved as TYPE_n, counting each type from 0 in the order Hypixel lists them.
      java.util.Map<String, Integer> seen = new java.util.HashMap<>();
      int n = 0;
      double v = 0;
      for (JsonElement e : item.getAsJsonArray("gemstone_slots")) {
         JsonObject s = e.getAsJsonObject();
         String type = s.get("slot_type").getAsString();
         int i = seen.merge(type, 1, Integer::sum) - 1;
         if (s.has("costs") && open.contains(type + "_" + i)) {
            n++;
            v += all(s.getAsJsonArray("costs"), price);
         }
      }
      if (n > 0) {
         add(out, "§7Gem slots unlocked §e" + n, v);
      }
   }

   private static List<Part> enchants(CompoundTag tag, String id, ToDoubleFunction<String> price) {
      CompoundTag ench = tag.getCompoundOrEmpty("enchantments");
      List<Part> out = new ArrayList<>();
      // A single-enchant book is its own Bazaar product, priced as the base.
      if (id.equals("ENCHANTED_BOOK") && ench.size() == 1) {
         return out;
      }
      List<String> skip = SkyNetworth.BLOCKED_ENCHANTMENTS.getOrDefault(id, List.of());
      for (String raw : ench.keySet()) {
         String n = raw.toUpperCase(Locale.ROOT);
         int lv = num(ench, raw);
         // Scavenger 5 comes with most dungeon drops.
         if (skip.contains(n) || n.equals("SCAVENGER") && lv == 5 && !id.equals("ENCHANTED_BOOK")) {
            continue;
         }
         String color = n.startsWith("ULTIMATE_") ? "§d§l" : "§9";
         add(out, color + enchantName(n) + " " + lv, enchant(n, lv, id, price));
      }
      out.sort((a, b) -> Double.compare(b.price, a.price));
      return out;
   }

   /** Price of one enchant: its book, or for levels no book has, the best book plus the item that upgrades it. */
   private static double enchant(String n, int lv, String id, ToDoubleFunction<String> price) {
      if (SkyNetworth.STACKING.contains(n)) {
         return price.applyAsDouble("ENCHANTMENT_" + n + "_1"); // levels up by itself
      }
      if (n.equals("EFFICIENCY") && lv > 5) {
         int free = id.equals("STONK_PICKAXE") ? 6 : 5;
         return price.applyAsDouble("ENCHANTMENT_EFFICIENCY_5")
            + (SkyNetworth.IGNORE_SILEX.contains(id) ? 0 : Math.max(0, lv - free) * price.applyAsDouble("SIL_EX"));
      }
      double v = price.applyAsDouble("ENCHANTMENT_" + n + "_" + lv);
      if (v > 0) {
         return v;
      }
      int book = lv;
      for (String[] up : SkyNetworth.ENCHANT_UPGRADES.getOrDefault(n, new String[0][])) {
         int at = Integer.parseInt(up[1]);
         if (lv >= at) {
            v += price.applyAsDouble(up[0]);
            book = Math.min(book, at - 1);
         }
      }
      // Two books of one level combine into the next, up to level 5.
      for (int l = book; l >= 1 && book <= 5; l--) {
         double each = price.applyAsDouble("ENCHANTMENT_" + n + "_" + l);
         if (each > 0) {
            return v + each * (1 << book - l);
         }
      }
      return v;
   }

   private static String enchantName(String n) {
      return switch (n) {
         case "ULTIMATE_REITERATE" -> "Duplex";
         case "LOOTING_NEW" -> "Looting";
         case "ULTIMATE_WISE", "ULTIMATE_JERRY" -> title(n);
         default -> title(n.startsWith("ULTIMATE_") ? n.substring(9) : n);
      };
   }

   private static int num(CompoundTag t, String k) {
      Tag v = t.get(k);
      return v == null ? 0 : v.asNumber().map(Number::intValue).orElseGet(() -> {
         try {
            return Integer.parseInt(v.asString().orElse("0").trim());
         } catch (NumberFormatException e) {
            return 0;
         }
      });
   }

   /** "WITHER_SHIELD_SCROLL" → "Wither Shield Scroll". */
   static String title(String id) {
      StringBuilder sb = new StringBuilder();
      for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
         if (!w.isEmpty()) {
            sb.append(sb.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }
      return sb.toString();
   }

   /** The pet data of a pet item, or null. */
   static JsonObject petInfo(CompoundTag tag) {
      try {
         String s = tag.getStringOr("petInfo", "");
         return s.isEmpty() ? null : JsonParser.parseString(s).getAsJsonObject();
      } catch (RuntimeException e) {
         return null;
      }
   }
}
