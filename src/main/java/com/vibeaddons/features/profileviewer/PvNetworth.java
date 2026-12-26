package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.features.itemvalue.ItemValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Networth estimate for a profile: item base prices (Bazaar sell / lowest BIN through Item Value's price lists) plus the
 * main upgrades (recombobulator, hot/fuming potato books, art of war, enchantments, gemstones), pets, sacks, essence,
 * purse and bank. Our own calculation, so it won't match other sites exactly.
 */
final class PvNetworth {
   /** An item, what it's worth and the storage it's in. */
   record Valued(ItemStack stack, double value, String where) {
   }

   final Map<String, Double> categories = new LinkedHashMap<>();
   final List<Valued> top = new ArrayList<>();
   double total;

   void add(String cat, double v) {
      if (v > 0) {
         this.categories.merge(cat, v, Double::sum);
         this.total += v;
      }
   }

   void item(String cat, ItemStack s, double v, String where) {
      if (v > 0) {
         this.add(cat, v);
         this.top.add(new Valued(s, v, where));
      }
   }

   void done() {
      this.top.sort((a, b) -> Double.compare(b.value(), a.value()));
      if (this.top.size() > 60) {
         this.top.subList(60, this.top.size()).clear();
      }
   }

   static double price(String key) {
      if (SkyNetworth.ready()) {
         return SkyNetworth.pNew(key);
      }
      return ItemValue.unitPrice(key, false);
   }

   // ---- star costs from Hypixel's public items resource ----
   private static final java.util.Map<String, com.google.gson.JsonArray> UPGRADE_COSTS = new java.util.concurrent.ConcurrentHashMap<>();
   private static volatile boolean costsStarted;

   static void loadCosts() {
      if (costsStarted) {
         return;
      }
      costsStarted = true;
      var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://api.hypixel.net/v2/resources/skyblock/items")).timeout(java.time.Duration.ofSeconds(20)).GET().build();
      com.vibeaddons.core.util.Http.CLIENT.sendAsync(req, java.net.http.HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         try {
            for (var e : com.google.gson.JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonArray("items")) {
               var o = e.getAsJsonObject();
               if (o.has("upgrade_costs") && o.has("id")) {
                  UPGRADE_COSTS.put(o.get("id").getAsString(), o.getAsJsonArray("upgrade_costs"));
               }
            }
         } catch (Exception ex) {
            costsStarted = false;
         }
      });
   }

   private static double costList(com.google.gson.JsonArray tier) {
      double v = 0;
      for (var c : tier) {
         var o = c.getAsJsonObject();
         String type = o.has("type") ? o.get("type").getAsString() : "";
         int amt = o.has("amount") ? o.get("amount").getAsInt() : 1;
         if (type.equals("ESSENCE") && o.has("essence_type")) {
            v += amt * price("ESSENCE_" + o.get("essence_type").getAsString());
         } else if (o.has("item_id")) {
            v += amt * price(o.get("item_id").getAsString());
         }
      }
      return v;
   }

   private static final String[] MASTER_STARS = {"FIRST_MASTER_STAR", "SECOND_MASTER_STAR", "THIRD_MASTER_STAR", "FOURTH_MASTER_STAR", "FIFTH_MASTER_STAR"};

   /** Stars, master stars, scrolls, reforge-like extras and other applied upgrades. */
   private static double upgrades(String id, CompoundTag t) {
      loadCosts();
      double v = 0;
      int stars = Math.max(t.getIntOr("upgrade_level", 0), t.getIntOr("dungeon_item_level", 0));
      var costs = UPGRADE_COSTS.get(id);
      if (costs != null) {
         for (int i = 0; i < Math.min(stars, costs.size()); i++) {
            v += costList(costs.get(i).getAsJsonArray());
         }
      }
      for (int i = 0; i < Math.min(5, Math.max(0, stars - 5)); i++) {
         v += price(MASTER_STARS[i]);
      }
      var scrolls = t.getListOrEmpty("ability_scroll");
      for (int i = 0; i < scrolls.size(); i++) {
         v += price(scrolls.get(i).asString().orElse(""));
      }
      for (String k : new String[]{"dye_item", "skin", "power_ability_scroll", "drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module"}) {
         String item = t.getStringOr(k, "");
         if (!item.isEmpty()) {
            v += price(item);
         }
      }
      String enrich = t.getStringOr("talisman_enrichment", "");
      if (!enrich.isEmpty()) {
         v += price("TALISMAN_ENRICHMENT_" + enrich.toUpperCase(Locale.ROOT));
      }
      String[][] counts = {{"tuned_transmission", "TRANSMISSION_TUNER"}, {"mana_disintegrator_count", "MANA_DISINTEGRATOR"}, {"wood_singularity_count", "WOOD_SINGULARITY"},
         {"jalapeno_count", "JALAPENO_BOOK"}, {"farming_for_dummies_count", "FARMING_FOR_DUMMIES"}, {"polarvoid", "POLARVOID_BOOK"}, {"thunder_charge", "THUNDER_IN_A_BOTTLE"},
         {"stats_book", "BOOK_OF_STATS"}, {"art_of_peace_count", "THE_ART_OF_PEACE"}, {"divan_powder_coating", "DIVAN_POWDER_COATING"}};
      for (String[] c : counts) {
         int n = t.getIntOr(c[0], 0);
         if (c[0].equals("thunder_charge")) {
            n = n / 50_000;
         }
         if (n > 0 && !c[0].equals("stats_book")) {
            v += n * price(c[1]);
         } else if (n > 0) {
            v += price(c[1]);
         }
      }
      if (t.getIntOr("ethermerge", 0) > 0) {
         v += price("ETHERWARP_CONDUIT") + price("ETHERWARP_MERGER");
      }
      var unlocked = t.getCompoundOrEmpty("gems").getListOrEmpty("unlocked_slots");
      v += unlocked.size() * 0; // chamber unlock costs vary; not counted
      String modifier = t.getStringOr("modifier", "");
      if (!modifier.isEmpty()) {
         String stone = REFORGE_STONES.get(modifier);
         if (stone != null) {
            v += price(stone);
         }
      }
      return v;
   }

   /** Reforges that come from a reforge stone (the valuable ones). */
   private static final java.util.Map<String, String> REFORGE_STONES = java.util.Map.ofEntries(
      java.util.Map.entry("withered", "WITHER_BLOOD"), java.util.Map.entry("fabled", "DRAGON_CLAW"), java.util.Map.entry("ancient", "PRECURSOR_GEAR"),
      java.util.Map.entry("necrotic", "NECROMANCER_BROOCH"), java.util.Map.entry("giant", "GIANT_TOOTH"), java.util.Map.entry("renowned", "DRAGON_HORN"),
      java.util.Map.entry("spiritual", "SPIRIT_DECOY"), java.util.Map.entry("loving", "RED_SCARF"), java.util.Map.entry("jaded", "JADERALD"),
      java.util.Map.entry("submerged", "DEEP_SEA_ORB"), java.util.Map.entry("fleet", "DIAMONITE"), java.util.Map.entry("auspicious", "ROCK_GEMSTONE"),
      java.util.Map.entry("mossy", "OVERGROWN_GRASS"), java.util.Map.entry("bountiful", "GOLDEN_BALL"), java.util.Map.entry("blessed", "BLESSED_FRUIT"),
      java.util.Map.entry("toil", "TOIL_LOG"), java.util.Map.entry("strengthened", "SEARING_STONE"), java.util.Map.entry("mithraic", "PURE_MITHRIL"),
      java.util.Map.entry("glistening", "SHINY_PRISM"), java.util.Map.entry("waxed", "BLAZE_WAX"), java.util.Map.entry("bustling", "SKYMART_BROCHURE"),
      java.util.Map.entry("rooted", "BURROWING_SPORES"), java.util.Map.entry("snowy", "TERRY_SNOWGLOBE"), java.util.Map.entry("dirty", "DIRT_BOTTLE"),
      java.util.Map.entry("perfect", "DIAMOND_ATOM"), java.util.Map.entry("empowered", "SADAN_BROOCH"), java.util.Map.entry("reinforced", "RARE_DIAMOND"),
      java.util.Map.entry("refined", "REFINED_AMBER"), java.util.Map.entry("ambered", "AMBER_MATERIAL"), java.util.Map.entry("hyper", "ENDSTONE_GEODE"),
      java.util.Map.entry("lustrous", "SHINY_PRISM"), java.util.Map.entry("squeaky", "SQUEAKY_TOY"), java.util.Map.entry("stiff", "HARDENED_WOOD"));

   /** Pet value: lvl-100 (or 200) listing when the price list has one, else the plain tier price. */
   static double pet(String type, int tier, int level) {
      if (level >= 200) {
         double top = price(type + ";" + tier + "+200");
         if (top > 0) {
            return top;
         }
      }
      if (level >= 100) {
         double hi = price(type + ";" + tier + "+100");
         if (hi > 0) {
            return hi;
         }
      }
      return price(type + ";" + tier);
   }

   static double value(ItemStack s) {
      if (s == null || s.isEmpty()) {
         return 0;
      }
      if (SkyNetworth.ready()) {
         return SkyNetworth.item(s);
      }
      String key = ItemValue.priceKey(s);
      if (key == null) {
         return 0;
      }
      double v = price(key) * s.getCount();
      CompoundTag t = ItemData.tag(s);
      if (t.getIntOr("rarity_upgrades", 0) > 0) {
         v += price("RECOMBOBULATOR_3000");
      }
      int hpb = t.getIntOr("hot_potato_count", 0);
      if (hpb > 0) {
         v += Math.min(10, hpb) * price("HOT_POTATO_BOOK") + Math.max(0, hpb - 10) * price("FUMING_POTATO_BOOK");
      }
      if (t.getIntOr("art_of_war_count", 0) > 0) {
         v += price("THE_ART_OF_WAR");
      }
      if (!key.contains(";")) {
         CompoundTag ench = t.getCompoundOrEmpty("enchantments");
         for (String e : ench.keySet()) {
            v += price(e.toUpperCase(Locale.ROOT) + ";" + ench.getIntOr(e, 1));
         }
      }
      v += upgrades(key, t);
      CompoundTag gems = t.getCompoundOrEmpty("gems");
      for (String slot : gems.keySet()) {
         String q = gems.getStringOr(slot, "");
         if (q.isEmpty() || slot.endsWith("_gem")) {
            continue;
         }
         String type = slot.replaceAll("_\\d+$", "");
         String typeOverride = gems.getStringOr(slot + "_gem", "");
         if (!typeOverride.isEmpty()) {
            type = typeOverride;
         }
         v += price(q + "_" + type + "_GEM");
      }
      return v;
   }
}
