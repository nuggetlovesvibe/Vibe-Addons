package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.util.Http;
import com.vibeaddons.core.util.ItemData;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Networth calculation ported from skyhelper-networth (https://github.com/Altpapier/SkyHelper-Networth, MIT License,
 * Copyright (c) 2022 Altpapier), the calculator used by SkyHelper and other SkyBlock bots. Prices come from the same
 * source it uses (SkyHelperBot/Prices pricesV2.json), item data (stars, gem slots, categories) from Hypixel's items
 * resource. Same rules: base price, then each applied upgrade at its "application worth" share.
 */
public final class SkyNetworth {
   private static final String PRICES = "https://raw.githubusercontent.com/SkyHelperBot/Prices/main/pricesV2.json";
   private static final String ITEMS = "https://api.hypixel.net/v2/resources/skyblock/items";
   private static volatile Map<String, Double> prices = Map.of();
   private static volatile Map<String, JsonObject> items = Map.of();
   private static volatile long pricesAt;
   private static volatile boolean pricesBusy;
   private static volatile boolean itemsBusy;

   private SkyNetworth() {
   }

   /** True once both price list and item data are loaded (starts loading them). */
   static boolean ready() {
      load();
      return !prices.isEmpty() && !items.isEmpty();
   }

   static void load() {
      if (!pricesBusy && System.currentTimeMillis() - pricesAt > 300_000L) {
         pricesBusy = true;
         get(PRICES, body -> {
            Map<String, Double> m = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : JsonParser.parseString(body).getAsJsonObject().entrySet()) {
               if (e.getValue().isJsonPrimitive()) {
                  m.put(e.getKey(), e.getValue().getAsDouble());
               }
            }
            prices = m;
            pricesAt = System.currentTimeMillis();
         }, () -> pricesBusy = false);
      }
      if (!itemsBusy && items.isEmpty()) {
         itemsBusy = true;
         get(ITEMS, body -> {
            Map<String, JsonObject> m = new HashMap<>();
            for (JsonElement e : JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("items")) {
               JsonObject o = e.getAsJsonObject();
               if (o.has("id")) {
                  m.put(o.get("id").getAsString(), o);
               }
            }
            items = m;
         }, () -> itemsBusy = false);
      }
   }

   private static void get(String url, java.util.function.Consumer<String> ok, Runnable done) {
      HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         try {
            if (err == null && res.statusCode() == 200) {
               ok.accept(res.body());
            }
         } catch (Exception ignored) {
         } finally {
            done.run();
         }
      });
   }

   static double p(String id) {
      Double v = id == null ? null : prices.get(id);
      return v == null ? 0 : v;
   }

   /** Like {@link #p}, but an item too new for the price list falls back to its lowest BIN / Bazaar price. */
   static double pNew(String id) {
      return id == null || prices.containsKey(id) ? p(id) : com.vibeaddons.features.itemvalue.ItemValue.unitPrice(id, false);
   }

   // ---------------------------------------------------------------- application worth
   private static final Map<String, Double> AW = Map.ofEntries(
      Map.entry("enrichment", 0.5), Map.entry("farmingForDummies", 0.5), Map.entry("overclocker3000", 0.9), Map.entry("gemstonePowerScroll", 0.5),
      Map.entry("woodSingularity", 0.5), Map.entry("artOfWar", 0.6), Map.entry("fumingPotatoBook", 0.6), Map.entry("gemstoneSlots", 0.6), Map.entry("runes", 0.6),
      Map.entry("tunedTransmission", 0.7), Map.entry("pocketSackInASack", 0.7), Map.entry("essence", 0.75), Map.entry("silex", 0.75), Map.entry("artOfPeace", 0.8),
      Map.entry("divanPowderCoating", 0.8), Map.entry("enchantmentUpgrades", 0.8), Map.entry("jalapenoBook", 0.8), Map.entry("manaDisintegrator", 0.8),
      Map.entry("recombobulator", 0.8), Map.entry("thunderInABottle", 0.8), Map.entry("enchantments", 0.85), Map.entry("booster", 0.8), Map.entry("dye", 0.9),
      Map.entry("gemstoneChambers", 0.9), Map.entry("petCandy", 0.65), Map.entry("soulboundPetSkins", 0.8), Map.entry("soulboundSkins", 0.8));

   private static double aw(String k) {
      return AW.getOrDefault(k, 1.0);
   }

   private static final Map<String, Double> ENCHANTMENTS_WORTH = Map.of("COUNTER_STRIKE", 0.2, "BIG_BRAIN", 0.35, "ULTIMATE_INFERNO", 0.35, "OVERLOAD", 0.35,
      "ULTIMATE_SOUL_EATER", 0.35, "ULTIMATE_FATAL_TEMPO", 0.65);
   public static final Map<String, List<String>> BLOCKED_ENCHANTMENTS = Map.of("BONE_BOOMERANG", List.of("OVERLOAD", "POWER", "ULTIMATE_SOUL_EATER"),
      "DEATH_BOW", List.of("OVERLOAD", "POWER", "ULTIMATE_SOUL_EATER"), "GARDENING_AXE", List.of("REPLENISH"), "GARDENING_HOE", List.of("REPLENISH"),
      "ADVANCED_GARDENING_AXE", List.of("REPLENISH"), "ADVANCED_GARDENING_HOE", List.of("REPLENISH"));
   public static final Set<String> STACKING = Set.of("EXPERTISE", "COMPACT", "ABSORB", "CULTIVATING", "CHAMPION", "HECATOMB", "TOXOPHILITE");
   public static final Set<String> IGNORE_SILEX = Set.of("PROMISING_SPADE", "PROMISING_AXE");
   private static final String[] MASTER_STARS = {"FIRST_MASTER_STAR", "SECOND_MASTER_STAR", "THIRD_MASTER_STAR", "FOURTH_MASTER_STAR", "FIFTH_MASTER_STAR"};
   private static final Set<String> RECOMB_CATEGORIES = Set.of("ACCESSORY", "NECKLACE", "GLOVES", "BRACELET", "BELT", "CLOAK", "VACUUM");
   private static final Set<String> RECOMB_IDS = Set.of("DIVAN_HELMET", "DIVAN_CHESTPLATE", "DIVAN_LEGGINGS", "DIVAN_BOOTS", "FERMENTO_HELMET", "FERMENTO_CHESTPLATE",
      "FERMENTO_LEGGINGS", "FERMENTO_BOOTS", "SHADOW_ASSASSIN_CLOAK", "STARRED_SHADOW_ASSASSIN_CLOAK");
   public static final Set<String> GEMSTONE_SLOTS = Set.of("COMBAT", "OFFENSIVE", "DEFENSIVE", "MINING", "UNIVERSAL", "CHISEL");
   private static final String[][] TURBO = {{"TURBO_GOURD", "6", "1"}, {"ENCHANTED_TURBO_GOURD", "7", "1"}};
   public static final Map<String, String[][]> ENCHANT_UPGRADES = new HashMap<>();

   static {
      String[][] simple = {{"SCAVENGER", "GOLDEN_BOUNTY", "6"}, {"PESTERMINATOR", "PESTHUNTING_GUIDE", "6"}, {"LUCK_OF_THE_SEA", "GOLD_BOTTLE_CAP", "7"},
         {"PISCARY", "TROUBLED_BUBBLE", "7"}, {"FRAIL", "SEVERED_PINCER", "7"}, {"SPIKED_HOOK", "OCTOPUS_TENDRIL", "7"}, {"CHARM", "CHAIN_END_TIMES", "6"},
         {"SMITE", "SEVERED_HAND", "7"}, {"ENDER_SLAYER", "ENDSTONE_IDOL", "7"}, {"BANE_OF_ARTHROPODS", "ENSNARED_SNAIL", "7"}, {"VENOMOUS", "FATEFUL_STINGER", "7"},
         {"THORNS", "PRICKLY_CREEPER", "4"}, {"SCUBA", "VIBRANT_CORAL", "6"}, {"FOREST_PLEDGE", "WATER_HYACINTH", "6"}, {"KARMA", "FORESTS_FAVOR", "6"},
         {"STEALTH", "DISTANT_ECHO", "6"}, {"BUTCHER", "NATURE_SPIRIT", "7"}, {"CRITICAL", "POINTY_EYE", "7"}};
      for (String[] s : simple) {
         ENCHANT_UPGRADES.put(s[0], new String[][]{{s[1], s[2], "0"}});
      }
      for (String c : new String[]{"WHEAT", "CARROT", "POTATO", "PUMPKIN", "MELON", "MUSHROOMS", "COCOA", "CACTI", "CANE", "WARTS", "SUNFLOWER", "MOONFLOWER", "ROSE"}) {
         ENCHANT_UPGRADES.put("TURBO_" + c, TURBO);
      }
   }

   // ---------------------------------------------------------------- items
   private static String str(CompoundTag t, String k) {
      return t.getStringOr(k, "");
   }

   private static int num(CompoundTag t, String k) {
      Tag v = t.get(k);
      if (v == null) {
         return 0;
      }
      return v.asNumber().map(Number::intValue).orElseGet(() -> {
         try {
            return Integer.parseInt(v.asString().orElse("0").replaceAll("\\D", ""));
         } catch (Exception e) {
            return 0;
         }
      });
   }

   private static List<String> lore(ItemStack s) {
      List<String> out = new ArrayList<>();
      ItemLore l = s.get(DataComponents.LORE);
      if (l != null) {
         for (var c : l.lines()) {
            out.add(com.vibeaddons.core.util.Skyblock.strip(c.getString()));
         }
      }
      return out;
   }

   private static double starCosts(JsonArray upgrades, int count) {
      double v = 0;
      for (int i = 0; i < Math.min(count, upgrades.size()); i++) {
         JsonElement up = upgrades.get(i);
         List<JsonObject> costs = new ArrayList<>();
         if (up.isJsonArray()) {
            up.getAsJsonArray().forEach(c -> costs.add(c.getAsJsonObject()));
         } else {
            costs.add(up.getAsJsonObject());
         }
         for (JsonObject c : costs) {
            int amt = c.has("amount") ? c.get("amount").getAsInt() : 0;
            if (c.has("essence_type")) {
               v += amt * p("ESSENCE_" + c.get("essence_type").getAsString()) * aw("essence");
            } else if (c.has("item_id")) {
               v += amt * p(c.get("item_id").getAsString());
            }
         }
      }
      return v;
   }

   /** Networth of one item stack (from the profile viewer's decoded items), or 0. */
   static double item(ItemStack stack) {
      if (stack == null || stack.isEmpty()) {
         return 0;
      }
      CompoundTag ea = ItemData.tag(stack);
      String id = str(ea, "id");
      if (id.isEmpty()) {
         return 0;
      }
      String petInfo = str(ea, "petInfo");
      if (!petInfo.isEmpty()) {
         try {
            return pet(JsonParser.parseString(petInfo).getAsJsonObject());
         } catch (Exception e) {
            return 0;
         }
      }
      JsonObject sb = items.getOrDefault(id, new JsonObject());
      List<String> lore = lore(stack);
      String baseId = id;
      // ---- item id used for the base price
      String itemId = id;
      String skin = str(ea, "skin");
      CompoundTag runes = ea.getCompoundOrEmpty("runes");
      if (!skin.isEmpty() && p(id + "_SKINNED_" + skin) > p(id)) {
         itemId = id + "_SKINNED_" + skin;
      } else if (id.equals("PARTY_HAT_SLOTH") && !str(ea, "party_hat_emoji").isEmpty() && p(id + "_" + str(ea, "party_hat_emoji").toUpperCase(Locale.ROOT)) > 0) {
         itemId = id + "_" + str(ea, "party_hat_emoji").toUpperCase(Locale.ROOT);
      } else if ((id.equals("RUNE") || id.equals("UNIQUE_RUNE")) && !runes.isEmpty()) {
         String k = runes.keySet().iterator().next();
         itemId = ("RUNE_" + k + "_" + num(runes, k)).toUpperCase(Locale.ROOT);
      } else if (id.equals("NEW_YEAR_CAKE")) {
         itemId = "NEW_YEAR_CAKE_" + num(ea, "new_years_cake");
      } else if (List.of("PARTY_HAT_CRAB", "PARTY_HAT_CRAB_ANIMATED", "BALLOON_HAT_2024", "BALLOON_HAT_2025").contains(id) && !str(ea, "party_hat_color").isEmpty()) {
         itemId = id + "_" + str(ea, "party_hat_color").toUpperCase(Locale.ROOT);
      } else if (id.equals("DCTR_SPACE_HELM") && ea.contains("edition")) {
         itemId = "DCTR_SPACE_HELM_EDITIONED";
      } else if (id.equals("CREATIVE_MIND") && !ea.contains("edition")) {
         itemId = "CREATIVE_MIND_UNEDITIONED";
      } else if (id.equals("ANCIENT_ELEVATOR") && ea.contains("edition")) {
         itemId = "ANCIENT_ELEVATOR_EDITIONED";
      } else if (num(ea, "is_shiny") > 0 && p(id + "_SHINY") > 0) {
         itemId = id + "_SHINY";
      } else if (id.startsWith("STARRED_") && p(id) == 0 && p(id.substring(8)) > 0) {
         itemId = id.substring(8);
      }
      double base = (PRESTIGES.containsKey(itemId) ? p(itemId) : pNew(itemId)) * stack.getCount();
      double price = 0;
      // Pickonimbus durability
      if (itemId.equals("PICKONIMBUS") && ea.contains("pickonimbus_durability") && num(ea, "pickonimbus_durability") < 2000) {
         price += base * (num(ea, "pickonimbus_durability") / 2000.0 - 1);
      }
      // Prestige
      List<String> prestige = PRESTIGES.get(itemId);
      if (prestige != null && p(itemId) == 0) {
         for (String pi : prestige) {
            JsonObject f = items.get(pi);
            if (f != null && f.has("upgrade_costs")) {
               price += starCosts(f.getAsJsonArray("upgrade_costs"), 99);
            }
            if (f != null && f.has("prestige") && f.getAsJsonObject("prestige").has("costs")) {
               price += starCosts(f.getAsJsonObject("prestige").getAsJsonArray("costs"), 99);
            }
            if (p(pi) > 0) {
               price += p(pi);
               break;
            }
         }
      }
      // Midas weapons
      String[][] midas = {{"MIDAS_SWORD", "50000000", "MIDAS_SWORD_50M"}, {"STARRED_MIDAS_SWORD", "250000000", "STARRED_MIDAS_SWORD_250M"},
         {"MIDAS_STAFF", "100000000", "MIDAS_STAFF_100M"}, {"STARRED_MIDAS_STAFF", "500000000", "STARRED_MIDAS_STAFF_500M"}};
      for (String[] m : midas) {
         if (m[0].equals(itemId) && (long) num(ea, "winning_bid") + num(ea, "additional_coins") >= Long.parseLong(m[1]) && p(m[2]) > 0) {
            base = p(m[2]);
         }
      }
      // Crown of Avarice
      if (ea.contains("collected_coins")) {
         double coins = Math.min(ea.getDoubleOr("collected_coins", 0), 1e9);
         if (coins > 0) {
            base = p("CROWN_OF_AVARICE") + (p("CROWN_OF_AVARICE_1B") - p("CROWN_OF_AVARICE")) * (coins / 1e9);
         }
      }
      CompoundTag ench = ea.getCompoundOrEmpty("enchantments");
      // Enchanted books
      if (itemId.equals("ENCHANTED_BOOK") && !ench.isEmpty()) {
         boolean single = ench.size() == 1;
         double ep = 0;
         for (String n : ench.keySet()) {
            double v = p("ENCHANTMENT_" + n.toUpperCase(Locale.ROOT) + "_" + num(ench, n));
            ep += v * (single ? 1 : aw("enchantments"));
         }
         if (ep > 0) {
            base = ep;
         }
      }
      // Item enchantments
      if (!itemId.equals("ENCHANTED_BOOK") && !ench.isEmpty()) {
         Set<String> once = new HashSet<>();
         for (String raw : ench.keySet()) {
            String n = raw.toUpperCase(Locale.ROOT);
            int lv = num(ench, raw);
            if (BLOCKED_ENCHANTMENTS.getOrDefault(itemId, List.of()).contains(n) || (n.equals("SCAVENGER") && lv == 5)) {
               continue;
            }
            if (STACKING.contains(n)) {
               lv = 1;
            }
            if (n.equals("EFFICIENCY") && lv >= 6 && !IGNORE_SILEX.contains(itemId)) {
               int e = lv - (itemId.equals("STONK_PICKAXE") ? 6 : 5);
               if (e > 0) {
                  price += p("SIL_EX") * e * aw("silex");
               }
            }
            for (String[] up : ENCHANT_UPGRADES.getOrDefault(n, new String[0][])) {
               boolean onceOnly = up[2].equals("1");
               if (lv >= Integer.parseInt(up[1]) && (!onceOnly || once.add(up[0]))) {
                  price += p(up[0]) * aw("enchantmentUpgrades");
               }
            }
            price += p("ENCHANTMENT_" + n + "_" + lv) * ENCHANTMENTS_WORTH.getOrDefault(n, aw("enchantments"));
         }
      }
      price += num(ea, "sack_pss") * p("POCKET_SACK_IN_A_SACK") * aw("pocketSackInASack");
      price += num(ea, "wood_singularity_count") * p("WOOD_SINGULARITY") * aw("woodSingularity");
      price += num(ea, "jalapeno_count") * p("JALAPENO_BOOK") * aw("jalapenoBook");
      price += num(ea, "tuned_transmission") * p("TRANSMISSION_TUNER") * aw("tunedTransmission");
      price += num(ea, "mana_disintegrator_count") * p("MANA_DISINTEGRATOR") * aw("manaDisintegrator");
      if (itemId.equals("PULSE_RING") && num(ea, "thunder_charge") > 0) {
         price += Math.floor(Math.min(num(ea, "thunder_charge"), 5_000_000) / 50_000.0) * p("THUNDER_IN_A_BOTTLE") * aw("thunderInABottle");
      }
      if (!runes.isEmpty() && !itemId.startsWith("RUNE")) {
         String k = runes.keySet().iterator().next();
         price += p("RUNE_" + (k + "_" + num(runes, k)).toUpperCase(Locale.ROOT)) * aw("runes");
      }
      int hpb = num(ea, "hot_potato_count");
      if (hpb > 0) {
         price += p("HOT_POTATO_BOOK") * Math.min(hpb, 10);
         if (hpb > 10) {
            price += p("FUMING_POTATO_BOOK") * (hpb - 10) * aw("fumingPotatoBook");
         }
      }
      if (!str(ea, "dye_item").isEmpty()) {
         price += p(str(ea, "dye_item").toUpperCase(Locale.ROOT)) * aw("dye");
      }
      price += num(ea, "art_of_war_count") * p("THE_ART_OF_WAR") * aw("artOfWar");
      price += num(ea, "artOfPeaceApplied") * p("THE_ART_OF_PEACE") * aw("artOfPeace");
      price += num(ea, "farming_for_dummies_count") * p("FARMING_FOR_DUMMIES") * aw("farmingForDummies");
      price += num(ea, "polarvoid") * p("POLARVOID_BOOK");
      if (num(ea, "divan_powder_coating") > 0) {
         price += p("DIVAN_POWDER_COATING") * aw("divanPowderCoating");
      }
      if (!str(ea, "talisman_enrichment").isEmpty()) {
         price += p("ACCESSORY_ENRICHMENT") * aw("enrichment");
      }
      // Recombobulator
      String category = sb.has("category") ? sb.get("category").getAsString() : "";
      String last = lore.isEmpty() ? "" : lore.get(lore.size() - 1);
      if (num(ea, "rarity_upgrades") > 0 && !ea.contains("item_tier")
         && (!ench.isEmpty() || RECOMB_CATEGORIES.contains(category) || RECOMB_IDS.contains(itemId) || last.contains("ACCESSORY") || last.contains("HATCESSORY"))) {
         price += p("RECOMBOBULATOR_3000") * aw("recombobulator") * (itemId.equals("BONE_BOOMERANG") ? 0.5 : 1);
      }
      // Gemstones
      price += gems(ea, sb, baseId);
      if (!str(ea, "power_ability_scroll").isEmpty()) {
         price += p(str(ea, "power_ability_scroll")) * aw("gemstonePowerScroll");
      }
      // Reforge
      String mod = str(ea, "modifier");
      if (!mod.isEmpty() && !category.equals("ACCESSORY") && REFORGES.containsKey(mod)) {
         price += p(REFORGES.get(mod));
      }
      // Stars
      int stars = Math.max(num(ea, "dungeon_item_level"), num(ea, "upgrade_level"));
      if (sb.has("upgrade_costs") && stars > 0) {
         JsonArray uc = sb.getAsJsonArray("upgrade_costs");
         price += starCosts(uc, stars);
         if (stars > 5 && uc.size() <= 5) {
            for (int i = 0; i < Math.min(stars - 5, 5); i++) {
               price += p(MASTER_STARS[i]);
            }
         }
      }
      var scrolls = ea.getListOrEmpty("ability_scroll");
      for (int i = 0; i < scrolls.size(); i++) {
         price += p(scrolls.get(i).asString().orElse("").toUpperCase(Locale.ROOT));
      }
      for (String k : new String[]{"drill_part_upgrade_module", "drill_part_fuel_tank", "drill_part_engine"}) {
         if (!str(ea, k).isEmpty()) {
            price += p(str(ea, k).toUpperCase(Locale.ROOT));
         }
      }
      if (num(ea, "ethermerge") > 0) {
         price += p("ETHERWARP_CONDUIT");
      }
      boolean soulbound = num(ea, "donated_museum") > 0 || lore.contains("* Co-op Soulbound *") || lore.contains("* Soulbound *");
      if (!skin.isEmpty() && !itemId.contains(skin) && soulbound) {
         price += pNew(skin) * aw("soulboundSkins");
      } else if (!skin.isEmpty() && !itemId.contains(skin) && !prices.containsKey(skin)) {
         // A brand-new skin has no "helmet with skin" price yet, so count the skin itself.
         price += pNew(skin) * aw("soulboundSkins");
      }
      for (String k : new String[]{"line", "hook", "sinker"}) {
         String part = ea.getCompoundOrEmpty(k).getStringOr("part", "");
         if (!part.isEmpty()) {
            price += p(part.toUpperCase(Locale.ROOT));
         }
      }
      CompoundTag tiers = ea.getCompoundOrEmpty("booster_tiers");
      for (String b : tiers.keySet()) {
         String key = b.toUpperCase(Locale.ROOT) + "_BOOSTER";
         price += (p(key) > 0 ? p(key) : p(key + "_COMMON")) * aw("booster");
         for (int i = 1; i < Math.min(num(tiers, b), TIERS.length); i++) {
            price += p(key + "_" + TIERS[i]) * aw("booster");
         }
      }
      var boosters = ea.getListOrEmpty("boosters");
      for (int i = 0; tiers.isEmpty() && i < boosters.size(); i++) {
         price += p(boosters.get(i).asString().orElse("").toUpperCase(Locale.ROOT) + "_BOOSTER") * aw("booster");
      }
      price += num(ea, "levelable_overclocks") * p("OVERCLOCKER_3000") * aw("overclocker3000");
      // Cakes in a New Year Cake Bag
      byte[] cakes = ea.getByteArray("new_year_cake_bag_data").orElse(null);
      if (cakes != null) {
         for (CompoundTag c : PvTags.slots(PvTags.root(cakes))) {
            price += p("NEW_YEAR_CAKE_" + num(c.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes"), "new_years_cake"));
         }
      }
      return Math.max(0, base + price);
   }

   private static double gems(CompoundTag ea, JsonObject sb, String baseId) {
      CompoundTag gemsTag = ea.getCompoundOrEmpty("gems");
      if (gemsTag.isEmpty() || !sb.has("gemstone_slots")) {
         return 0;
      }
      JsonArray slots = sb.getAsJsonArray("gemstone_slots");
      Map<String, Tag> left = new HashMap<>();
      for (String k : gemsTag.keySet()) {
         left.put(k, gemsTag.get(k));
      }
      List<String> unlockedLeft = new ArrayList<>();
      boolean hasUnlocked = gemsTag.contains("unlocked_slots");
      var ul = gemsTag.getListOrEmpty("unlocked_slots");
      for (int i = 0; i < ul.size(); i++) {
         unlockedLeft.add(ul.get(i).asString().orElse(""));
      }
      left.remove("unlocked_slots");
      List<String> unlocked = new ArrayList<>();
      double v = 0;
      for (JsonElement se : slots) {
         JsonObject slot = se.getAsJsonObject();
         String type = slot.get("slot_type").getAsString();
         boolean costs = slot.has("costs");
         if (costs && hasUnlocked) {
            for (int i = 0; i < unlockedLeft.size(); i++) {
               if (unlockedLeft.get(i).startsWith(type)) {
                  unlocked.add(type);
                  unlockedLeft.remove(i);
                  break;
               }
            }
         }
         if (!costs) {
            unlocked.add(type);
         }
         String key = null;
         for (String k : left.keySet()) {
            if (k.startsWith(type) && !k.endsWith("_gem")) {
               key = k;
               break;
            }
         }
         if (key != null) {
            Tag t = left.get(key);
            String tier = t instanceof CompoundTag c ? c.getStringOr("quality", "") : t.asString().orElse("");
            String gemType = GEMSTONE_SLOTS.contains(type) ? (left.get(key + "_gem") == null ? "" : left.get(key + "_gem").asString().orElse("")) : type;
            v += p((tier + "_" + gemType + "_GEM").toUpperCase(Locale.ROOT));
            left.remove(key);
            if (costs && !hasUnlocked) {
               unlocked.add(type);
            }
         }
      }
      boolean divan = baseId.matches("DIVAN_(HELMET|CHESTPLATE|LEGGINGS|BOOTS|PENDANT)");
      boolean kuudra = baseId.matches("((HOT|FIERY|BURNING|INFERNAL)_)?(AURORA|CRIMSON|TERROR|HOLLOW|FERVOR)_(HELMET|CHESTPLATE|LEGGINGS|BOOTS)");
      if (divan || kuudra) {
         double app = divan ? aw("gemstoneChambers") : aw("gemstoneSlots");
         List<JsonObject> remaining = new ArrayList<>();
         slots.forEach(s -> remaining.add(s.getAsJsonObject()));
         for (String u : unlocked) {
            for (int i = 0; i < remaining.size(); i++) {
               JsonObject s = remaining.get(i);
               if (s.get("slot_type").getAsString().equals(u)) {
                  double total = 0;
                  if (s.has("costs")) {
                     for (JsonElement c : s.getAsJsonArray("costs")) {
                        JsonObject co = c.getAsJsonObject();
                        String ct = co.has("type") ? co.get("type").getAsString() : "";
                        if (ct.equals("COINS")) {
                           total += co.get("coins").getAsDouble();
                        } else if (ct.equals("ITEM")) {
                           total += p(co.get("item_id").getAsString().toUpperCase(Locale.ROOT)) * co.get("amount").getAsInt();
                        }
                     }
                  }
                  v += total * app;
                  remaining.remove(i);
                  break;
               }
            }
         }
      }
      return v;
   }

   // ---------------------------------------------------------------- pets
   private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY_SPECIAL", "ULTIMATE"};
   private static final Map<String, Integer> OFFSET = Map.of("COMMON", 0, "UNCOMMON", 6, "RARE", 11, "EPIC", 16, "LEGENDARY", 20, "MYTHIC", 20, "SPECIAL", 20,
      "VERY_SPECIAL", 20);
   private static final Set<String> CANDY_BLOCKED = Set.of("ENDER_DRAGON", "GOLDEN_DRAGON", "SCATHA", "JADE_DRAGON", "ROSE_DRAGON");
   private static final Set<String> SOULBOUND_PETS = Set.of("GRANDMA_WOLF", "KUUDRA", "BINGO");

   static double pet(JsonObject pet) {
      if (!pet.has("type") || !pet.has("tier") || !pet.has("exp")) {
         return 0;
      }
      String type = pet.get("type").getAsString();
      String tier = pet.get("tier").getAsString();
      double exp = pet.get("exp").getAsDouble();
      String held = pet.has("heldItem") && !pet.get("heldItem").isJsonNull() ? pet.get("heldItem").getAsString() : null;
      String skin = pet.has("skin") && !pet.get("skin").isJsonNull() ? pet.get("skin").getAsString() : null;
      int ti = java.util.Arrays.asList(TIERS).indexOf(tier);
      String boosted = "PET_ITEM_TIER_BOOST".equals(held) && !type.equals("PHOENIX") && ti >= 0 && ti + 1 < TIERS.length ? TIERS[ti + 1] : tier;
      int maxLevel = PvProfile.petMax(pet);
      int off = OFFSET.getOrDefault(type.equals("BINGO") ? "COMMON" : boosted, 0);
      int level = 1;
      long total = 0, xpMax = 0;
      for (int i = 0; i < maxLevel - 1; i++) {
         xpMax += PvLevels.petXp(off + i);
      }
      for (int i = 0; i < maxLevel; i++) {
         total += PvLevels.petXp(off + Math.min(i, maxLevel - 2));
         if (total > exp) {
            break;
         }
         level++;
      }
      level = Math.min(level, maxLevel);
      long xpTo100 = 0;
      int off100 = OFFSET.getOrDefault(boosted, 0);
      for (int i = 0; i < 99; i++) {
         xpTo100 += PvLevels.petXp(off100 + i);
      }
      String baseId = tier + "_" + type;
      String petId = baseId + (skin != null ? "_SKINNED_" + skin : "");
      double l1 = p("LVL_1_" + baseId), l100 = p("LVL_100_" + baseId), l200 = p("LVL_200_" + baseId);
      if (skin != null) {
         l1 = Math.max(p("LVL_1_" + petId), l1);
         l100 = Math.max(p("LVL_100_" + petId), l100);
         l200 = Math.max(p("LVL_200_" + petId), l200);
      }
      double base = level <= 100 ? l100 : (l200 != 0 ? l200 : l100);
      if (level < 100 && xpMax > 0) {
         double f = (l100 - l1) / xpTo100;
         if (f != 0) {
            base = f * exp + l1;
         }
      }
      if (level > 100 && level < 200) {
         int lv = Integer.parseInt(String.valueOf(level).substring(1));
         double f = (l200 - l100) / 100;
         if (f != 0) {
            base = f * lv + l100;
         }
      }
      double price = 0;
      if (held != null) {
         price += p(held);
      }
      if (skin != null && SOULBOUND_PETS.contains(type)) {
         price += pNew("PET_SKIN_" + skin) * aw("soulboundPetSkins");
      }
      if (type.equals("PRECURSOR_DRONE") && pet.get("extra") instanceof JsonObject extra) {
         for (String k : extra.keySet()) {
            if (k.endsWith("_mod") && !extra.get(k).isJsonNull()) {
               price += p(k.substring(0, k.length() - 4).toUpperCase(Locale.ROOT));
            }
         }
      }
      int candy = pet.has("candyUsed") ? pet.get("candyUsed").getAsInt() : 0;
      if (candy > 0 && !CANDY_BLOCKED.contains(type) && exp - candy * 1_000_000.0 < xpMax) {
         double reduce = Math.min(base * (1 - aw("petCandy")), level == 100 ? 5_000_000 : 2_500_000);
         price -= reduce;
      }
      return Math.max(0, base + price);
   }

   // ---------------------------------------------------------------- tables (from skyhelper-networth constants)
   public static final Map<String, String> REFORGES = Map.ofEntries(
      Map.entry("stiff", "HARDENED_WOOD"),
      Map.entry("trashy", "OVERFLOWING_TRASH_CAN"),
      Map.entry("salty", "SALT_CUBE"),
      Map.entry("aote_stone", "AOTE_STONE"),
      Map.entry("blazing", "BLAZEN_SPHERE"),
      Map.entry("waxed", "BLAZE_WAX"),
      Map.entry("rooted", "BURROWING_SPORES"),
      Map.entry("calcified", "CALCIFIED_HEART"),
      Map.entry("candied", "CANDY_CORN"),
      Map.entry("perfect", "DIAMOND_ATOM"),
      Map.entry("fleet", "DIAMONITE"),
      Map.entry("fabled", "DRAGON_CLAW"),
      Map.entry("spiked", "DRAGON_SCALE"),
      Map.entry("royal", "DWARVEN_TREASURE"),
      Map.entry("warped", "ENDSTONE_GEODE"),
      Map.entry("coldfusion", "ENTROPY_SUPPRESSOR"),
      Map.entry("blooming", "FLOWERING_BOUQUET"),
      Map.entry("fanged", "FULL_JAW_FANGING_KIT"),
      Map.entry("jaded", "JADERALD"),
      Map.entry("jerry_stone", "JERRY_STONE"),
      Map.entry("magnetic", "LAPIS_CRYSTAL"),
      Map.entry("earthy", "LARGE_WALNUT"),
      Map.entry("groovy", "MANGROVE_GEM"),
      Map.entry("fortified", "METEOR_SHARD"),
      Map.entry("gilded", "MIDAS_JEWEL"),
      Map.entry("cubic", "MOLTEN_CUBE"),
      Map.entry("moonglade", "MOONGLADE_JEWEL"),
      Map.entry("lunar", "MOONSTONE"),
      Map.entry("necrotic", "NECROMANCER_BROOCH"),
      Map.entry("fruitful", "ONYX"),
      Map.entry("precise", "OPTICAL_LENS"),
      Map.entry("mossy", "OVERGROWN_GRASS"),
      Map.entry("pitchin", "PITCHIN_KOI"),
      Map.entry("undead", "PREMIUM_FLESH"),
      Map.entry("blood_soaked", "PRESUMED_GALLON_OF_RED_PAINT"),
      Map.entry("mithraic", "PURE_MITHRIL"),
      Map.entry("reinforced", "RARE_DIAMOND"),
      Map.entry("ridiculous", "RED_NOSE"),
      Map.entry("loving", "RED_SCARF"),
      Map.entry("auspicious", "ROCK_GEMSTONE"),
      Map.entry("treacherous", "RUSTY_ANCHOR"),
      Map.entry("headstrong", "SALMON_OPAL"),
      Map.entry("strengthened", "SEARING_STONE"),
      Map.entry("glistening", "SHINY_PRISM"),
      Map.entry("bustling", "SKYMART_BROCHURE"),
      Map.entry("spiritual", "SPIRIT_DECOY"),
      Map.entry("squeaky", "SQUEAKY_TOY"),
      Map.entry("sunny", "SUNSTONE"),
      Map.entry("suspicious", "SUSPICIOUS_VIAL"),
      Map.entry("snowy", "TERRY_SNOWGLOBE"),
      Map.entry("dimensional", "TITANIUM_TESSERACT"),
      Map.entry("ambered", "AMBER_MATERIAL"),
      Map.entry("beady", "BEADY_EYES"),
      Map.entry("blessed", "BLESSED_FRUIT"),
      Map.entry("bulky", "BULKY_STONE"),
      Map.entry("buzzing", "CLIPPED_WINGS"),
      Map.entry("erudite", "DAEDALUS_NOTES"),
      Map.entry("submerged", "DEEP_SEA_ORB"),
      Map.entry("renowned", "DRAGON_HORN"),
      Map.entry("festive", "FROZEN_BAUBLE"),
      Map.entry("giant", "GIANT_TOOTH"),
      Map.entry("lustrous", "GLEAMING_CRYSTAL"),
      Map.entry("bountiful", "GOLDEN_BALL"),
      Map.entry("chomp", "KUUDRA_MANDIBLE"),
      Map.entry("lucky", "LUCKY_DICE"),
      Map.entry("mantid", "MANTID_CLAW"),
      Map.entry("stellar", "PETRIFIED_STARFALL"),
      Map.entry("scraped", "POCKET_ICEBERG"),
      Map.entry("ancient", "PRECURSOR_GEAR"),
      Map.entry("refined", "REFINED_AMBER"),
      Map.entry("empowered", "SADAN_BROOCH"),
      Map.entry("withered", "WITHER_BLOOD"),
      Map.entry("glacial", "FRIGID_HUSK"),
      Map.entry("heated", "HOT_STUFF"),
      Map.entry("blood_shot", "SHRIVELED_CORNEA"),
      Map.entry("overpriced", "OVERPRICED_DRINK"),
      Map.entry("deep_fried", "HASHBROWN"),
      Map.entry("geometric", "GEOMETRIC_ODDITY"),
      Map.entry("thorny", "BLOOMING_THORNS"),
      Map.entry("sticky", "EXTREMELY_MILD_ADHESIVE"),
      Map.entry("majestic", "MORNING_DEW"),
      Map.entry("marshy", "MARSHROOM"),
      Map.entry("oxidizing", "OXIDIZING_SUBSTANCE"),
      Map.entry("lively", "LIVING_ALLOY"),
      Map.entry("slimy", "SLIMERALD"),
      Map.entry("polished", "CROSSGUARD_POLISH"),
      Map.entry("dirty", "DIRT_BOTTLE"),
      Map.entry("moil", "MOIL_LOG"),
      Map.entry("toil", "TOIL_LOG"),
      Map.entry("greater_spook", "BOO_STONE"),
      Map.entry("knowledgeable", "WATERMENS_ENCYCLOPEDIA"),
      Map.entry("tangled", "GORDIAN_KNOT"),
      Map.entry("slippery", "BLADE_OIL"));
   public static final Map<String, List<String>> PRESTIGES = Map.ofEntries(
      Map.entry("HOT_CRIMSON_CHESTPLATE", List.of("CRIMSON_CHESTPLATE")),
      Map.entry("HOT_CRIMSON_HELMET", List.of("CRIMSON_HELMET")),
      Map.entry("HOT_CRIMSON_LEGGINGS", List.of("CRIMSON_LEGGINGS")),
      Map.entry("HOT_CRIMSON_BOOTS", List.of("CRIMSON_BOOTS")),
      Map.entry("BURNING_CRIMSON_CHESTPLATE", List.of("HOT_CRIMSON_CHESTPLATE", "CRIMSON_CHESTPLATE")),
      Map.entry("BURNING_CRIMSON_HELMET", List.of("HOT_CRIMSON_HELMET", "CRIMSON_HELMET")),
      Map.entry("BURNING_CRIMSON_LEGGINGS", List.of("HOT_CRIMSON_LEGGINGS", "CRIMSON_LEGGINGS")),
      Map.entry("BURNING_CRIMSON_BOOTS", List.of("HOT_CRIMSON_BOOTS", "CRIMSON_BOOTS")),
      Map.entry("FIERY_CRIMSON_CHESTPLATE", List.of("BURNING_CRIMSON_CHESTPLATE", "HOT_CRIMSON_CHESTPLATE", "CRIMSON_CHESTPLATE")),
      Map.entry("FIERY_CRIMSON_HELMET", List.of("BURNING_CRIMSON_HELMET", "HOT_CRIMSON_HELMET", "CRIMSON_HELMET")),
      Map.entry("FIERY_CRIMSON_LEGGINGS", List.of("BURNING_CRIMSON_LEGGINGS", "HOT_CRIMSON_LEGGINGS", "CRIMSON_LEGGINGS")),
      Map.entry("FIERY_CRIMSON_BOOTS", List.of("BURNING_CRIMSON_BOOTS", "HOT_CRIMSON_BOOTS", "CRIMSON_BOOTS")),
      Map.entry("INFERNAL_CRIMSON_CHESTPLATE", List.of("FIERY_CRIMSON_CHESTPLATE", "BURNING_CRIMSON_CHESTPLATE", "HOT_CRIMSON_CHESTPLATE", "CRIMSON_CHESTPLATE")),
      Map.entry("INFERNAL_CRIMSON_HELMET", List.of("FIERY_CRIMSON_HELMET", "BURNING_CRIMSON_HELMET", "HOT_CRIMSON_HELMET", "CRIMSON_HELMET")),
      Map.entry("INFERNAL_CRIMSON_LEGGINGS", List.of("FIERY_CRIMSON_LEGGINGS", "BURNING_CRIMSON_LEGGINGS", "HOT_CRIMSON_LEGGINGS", "CRIMSON_LEGGINGS")),
      Map.entry("INFERNAL_CRIMSON_BOOTS", List.of("FIERY_CRIMSON_BOOTS", "BURNING_CRIMSON_BOOTS", "HOT_CRIMSON_BOOTS", "CRIMSON_BOOTS")),
      Map.entry("HOT_TERROR_CHESTPLATE", List.of("TERROR_CHESTPLATE")),
      Map.entry("HOT_TERROR_HELMET", List.of("TERROR_HELMET")),
      Map.entry("HOT_TERROR_LEGGINGS", List.of("TERROR_LEGGINGS")),
      Map.entry("HOT_TERROR_BOOTS", List.of("TERROR_BOOTS")),
      Map.entry("BURNING_TERROR_CHESTPLATE", List.of("HOT_TERROR_CHESTPLATE", "TERROR_CHESTPLATE")),
      Map.entry("BURNING_TERROR_HELMET", List.of("HOT_TERROR_HELMET", "TERROR_HELMET")),
      Map.entry("BURNING_TERROR_LEGGINGS", List.of("HOT_TERROR_LEGGINGS", "TERROR_LEGGINGS")),
      Map.entry("BURNING_TERROR_BOOTS", List.of("HOT_TERROR_BOOTS", "TERROR_BOOTS")),
      Map.entry("FIERY_TERROR_CHESTPLATE", List.of("BURNING_TERROR_CHESTPLATE", "HOT_TERROR_CHESTPLATE", "TERROR_CHESTPLATE")),
      Map.entry("FIERY_TERROR_HELMET", List.of("BURNING_TERROR_HELMET", "HOT_TERROR_HELMET", "TERROR_HELMET")),
      Map.entry("FIERY_TERROR_LEGGINGS", List.of("BURNING_TERROR_LEGGINGS", "HOT_TERROR_LEGGINGS", "TERROR_LEGGINGS")),
      Map.entry("FIERY_TERROR_BOOTS", List.of("BURNING_TERROR_BOOTS", "HOT_TERROR_BOOTS", "TERROR_BOOTS")),
      Map.entry("INFERNAL_TERROR_CHESTPLATE", List.of("FIERY_TERROR_CHESTPLATE", "BURNING_TERROR_CHESTPLATE", "HOT_TERROR_CHESTPLATE", "TERROR_CHESTPLATE")),
      Map.entry("INFERNAL_TERROR_HELMET", List.of("FIERY_TERROR_HELMET", "BURNING_TERROR_HELMET", "HOT_TERROR_HELMET", "TERROR_HELMET")),
      Map.entry("INFERNAL_TERROR_LEGGINGS", List.of("FIERY_TERROR_LEGGINGS", "BURNING_TERROR_LEGGINGS", "HOT_TERROR_LEGGINGS", "TERROR_LEGGINGS")),
      Map.entry("INFERNAL_TERROR_BOOTS", List.of("FIERY_TERROR_BOOTS", "BURNING_TERROR_BOOTS", "HOT_TERROR_BOOTS", "TERROR_BOOTS")),
      Map.entry("HOT_FERVOR_CHESTPLATE", List.of("FERVOR_CHESTPLATE")),
      Map.entry("HOT_FERVOR_HELMET", List.of("FERVOR_HELMET")),
      Map.entry("HOT_FERVOR_LEGGINGS", List.of("FERVOR_LEGGINGS")),
      Map.entry("HOT_FERVOR_BOOTS", List.of("FERVOR_BOOTS")),
      Map.entry("BURNING_FERVOR_CHESTPLATE", List.of("HOT_FERVOR_CHESTPLATE", "FERVOR_CHESTPLATE")),
      Map.entry("BURNING_FERVOR_HELMET", List.of("HOT_FERVOR_HELMET", "FERVOR_HELMET")),
      Map.entry("BURNING_FERVOR_LEGGINGS", List.of("HOT_FERVOR_LEGGINGS", "FERVOR_LEGGINGS")),
      Map.entry("BURNING_FERVOR_BOOTS", List.of("HOT_FERVOR_BOOTS", "FERVOR_BOOTS")),
      Map.entry("FIERY_FERVOR_CHESTPLATE", List.of("BURNING_FERVOR_CHESTPLATE", "HOT_FERVOR_CHESTPLATE", "FERVOR_CHESTPLATE")),
      Map.entry("FIERY_FERVOR_HELMET", List.of("BURNING_FERVOR_HELMET", "HOT_FERVOR_HELMET", "FERVOR_HELMET")),
      Map.entry("FIERY_FERVOR_LEGGINGS", List.of("BURNING_FERVOR_LEGGINGS", "HOT_FERVOR_LEGGINGS", "FERVOR_LEGGINGS")),
      Map.entry("FIERY_FERVOR_BOOTS", List.of("BURNING_FERVOR_BOOTS", "HOT_FERVOR_BOOTS", "FERVOR_BOOTS")),
      Map.entry("INFERNAL_FERVOR_CHESTPLATE", List.of("FIERY_FERVOR_CHESTPLATE", "BURNING_FERVOR_CHESTPLATE", "HOT_FERVOR_CHESTPLATE", "FERVOR_CHESTPLATE")),
      Map.entry("INFERNAL_FERVOR_HELMET", List.of("FIERY_FERVOR_HELMET", "BURNING_FERVOR_HELMET", "HOT_FERVOR_HELMET", "FERVOR_HELMET")),
      Map.entry("INFERNAL_FERVOR_LEGGINGS", List.of("FIERY_FERVOR_LEGGINGS", "BURNING_FERVOR_LEGGINGS", "HOT_FERVOR_LEGGINGS", "FERVOR_LEGGINGS")),
      Map.entry("INFERNAL_FERVOR_BOOTS", List.of("FIERY_FERVOR_BOOTS", "BURNING_FERVOR_BOOTS", "HOT_FERVOR_BOOTS", "FERVOR_BOOTS")),
      Map.entry("HOT_HOLLOW_CHESTPLATE", List.of("HOLLOW_CHESTPLATE")),
      Map.entry("HOT_HOLLOW_HELMET", List.of("HOLLOW_HELMET")),
      Map.entry("HOT_HOLLOW_LEGGINGS", List.of("HOLLOW_LEGGINGS")),
      Map.entry("HOT_HOLLOW_BOOTS", List.of("HOLLOW_BOOTS")),
      Map.entry("BURNING_HOLLOW_CHESTPLATE", List.of("HOT_HOLLOW_CHESTPLATE", "HOLLOW_CHESTPLATE")),
      Map.entry("BURNING_HOLLOW_HELMET", List.of("HOT_HOLLOW_HELMET", "HOLLOW_HELMET")),
      Map.entry("BURNING_HOLLOW_LEGGINGS", List.of("HOT_HOLLOW_LEGGINGS", "HOLLOW_LEGGINGS")),
      Map.entry("BURNING_HOLLOW_BOOTS", List.of("HOT_HOLLOW_BOOTS", "HOLLOW_BOOTS")),
      Map.entry("FIERY_HOLLOW_CHESTPLATE", List.of("BURNING_HOLLOW_CHESTPLATE", "HOT_HOLLOW_CHESTPLATE", "HOLLOW_CHESTPLATE")),
      Map.entry("FIERY_HOLLOW_HELMET", List.of("BURNING_HOLLOW_HELMET", "HOT_HOLLOW_HELMET", "HOLLOW_HELMET")),
      Map.entry("FIERY_HOLLOW_LEGGINGS", List.of("BURNING_HOLLOW_LEGGINGS", "HOT_HOLLOW_LEGGINGS", "HOLLOW_LEGGINGS")),
      Map.entry("FIERY_HOLLOW_BOOTS", List.of("BURNING_HOLLOW_BOOTS", "HOT_HOLLOW_BOOTS", "HOLLOW_BOOTS")),
      Map.entry("INFERNAL_HOLLOW_CHESTPLATE", List.of("FIERY_HOLLOW_CHESTPLATE", "BURNING_HOLLOW_CHESTPLATE", "HOT_HOLLOW_CHESTPLATE", "HOLLOW_CHESTPLATE")),
      Map.entry("INFERNAL_HOLLOW_HELMET", List.of("FIERY_HOLLOW_HELMET", "BURNING_HOLLOW_HELMET", "HOT_HOLLOW_HELMET", "HOLLOW_HELMET")),
      Map.entry("INFERNAL_HOLLOW_LEGGINGS", List.of("FIERY_HOLLOW_LEGGINGS", "BURNING_HOLLOW_LEGGINGS", "HOT_HOLLOW_LEGGINGS", "HOLLOW_LEGGINGS")),
      Map.entry("INFERNAL_HOLLOW_BOOTS", List.of("FIERY_HOLLOW_BOOTS", "BURNING_HOLLOW_BOOTS", "HOT_HOLLOW_BOOTS", "HOLLOW_BOOTS")),
      Map.entry("HOT_AURORA_CHESTPLATE", List.of("AURORA_CHESTPLATE")),
      Map.entry("HOT_AURORA_HELMET", List.of("AURORA_HELMET")),
      Map.entry("HOT_AURORA_LEGGINGS", List.of("AURORA_LEGGINGS")),
      Map.entry("HOT_AURORA_BOOTS", List.of("AURORA_BOOTS")),
      Map.entry("BURNING_AURORA_CHESTPLATE", List.of("HOT_AURORA_CHESTPLATE", "AURORA_CHESTPLATE")),
      Map.entry("BURNING_AURORA_HELMET", List.of("HOT_AURORA_HELMET", "AURORA_HELMET")),
      Map.entry("BURNING_AURORA_LEGGINGS", List.of("HOT_AURORA_LEGGINGS", "AURORA_LEGGINGS")),
      Map.entry("BURNING_AURORA_BOOTS", List.of("HOT_AURORA_BOOTS", "AURORA_BOOTS")),
      Map.entry("FIERY_AURORA_CHESTPLATE", List.of("BURNING_AURORA_CHESTPLATE", "HOT_AURORA_CHESTPLATE", "AURORA_CHESTPLATE")),
      Map.entry("FIERY_AURORA_HELMET", List.of("BURNING_AURORA_HELMET", "HOT_AURORA_HELMET", "AURORA_HELMET")),
      Map.entry("FIERY_AURORA_LEGGINGS", List.of("BURNING_AURORA_LEGGINGS", "HOT_AURORA_LEGGINGS", "AURORA_LEGGINGS")),
      Map.entry("FIERY_AURORA_BOOTS", List.of("BURNING_AURORA_BOOTS", "HOT_AURORA_BOOTS", "AURORA_BOOTS")),
      Map.entry("INFERNAL_AURORA_CHESTPLATE", List.of("FIERY_AURORA_CHESTPLATE", "BURNING_AURORA_CHESTPLATE", "HOT_AURORA_CHESTPLATE", "AURORA_CHESTPLATE")),
      Map.entry("INFERNAL_AURORA_HELMET", List.of("FIERY_AURORA_HELMET", "BURNING_AURORA_HELMET", "HOT_AURORA_HELMET", "AURORA_HELMET")),
      Map.entry("INFERNAL_AURORA_LEGGINGS", List.of("FIERY_AURORA_LEGGINGS", "BURNING_AURORA_LEGGINGS", "HOT_AURORA_LEGGINGS", "AURORA_LEGGINGS")),
      Map.entry("INFERNAL_AURORA_BOOTS", List.of("FIERY_AURORA_BOOTS", "BURNING_AURORA_BOOTS", "HOT_AURORA_BOOTS", "AURORA_BOOTS")));
}
