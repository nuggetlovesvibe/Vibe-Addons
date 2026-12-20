package com.vibeaddons.features.itemvalue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Full value of an Auction House item from SkyCofl's pricing breakdown: the clean item's lowest BIN plus the price of
 * everything applied to it (stars, recombobulator, gemstones, enchants, potato books, scrolls, reforge, ...).
 *
 * @param base   lowest BIN of the clean item (Cofl's "Base Item price"), 0 when unknown
 * @param groups modifiers grouped by kind ("Enchants", "Stars", ...), most expensive first
 * @param detail every priced entry on its own ("Sharpness 7", "Upgrade Level 5", ...), most expensive first
 */
record ValueBreakdown(long base, List<Part> groups, List<Part> detail) {
   record Part(String label, long price) {
   }

   long total() {
      long t = base;
      for (Part p : groups) {
         t += p.price;
      }
      return t;
   }

   long modifiers() {
      return total() - base;
   }

   /** Parses one element of /api/mod/pricing/breakdown ({craftPrice:[{price, itemTag, attribute, formattedReson, count}]}), or null. */
   static ValueBreakdown parse(JsonElement e) {
      if (e == null || !e.isJsonObject() || !e.getAsJsonObject().has("craftPrice") || !e.getAsJsonObject().get("craftPrice").isJsonArray()) {
         return null;
      }
      long base = 0L;
      Map<String, Long> groups = new LinkedHashMap<>();
      Map<String, Long> detail = new LinkedHashMap<>();
      for (JsonElement el : e.getAsJsonObject().getAsJsonArray("craftPrice")) {
         if (!el.isJsonObject()) {
            continue;
         }
         JsonObject p = el.getAsJsonObject();
         long price = (long) num(p, "price");
         String attr = str(p, "attribute");
         if (attr == null || attr.isEmpty()) {
            base = Math.max(base, price);
            continue;
         }
         // "id" is the cost to craft the clean item: an alternative to the base lowest BIN, not something on top of it
         if (attr.equals("id") || price <= 0) {
            continue;
         }
         groups.merge(group(attr), price, Long::sum);
         detail.merge(detailLabel(attr, p), price, Long::sum);
      }
      return new ValueBreakdown(base, sorted(groups), sorted(detail));
   }

   private static List<Part> sorted(Map<String, Long> m) {
      List<Part> out = new ArrayList<>();
      m.forEach((k, v) -> out.add(new Part(k, v)));
      out.sort((a, b) -> Long.compare(b.price, a.price));
      return out;
   }

   /** Which group an NBT attribute belongs to. */
   static String group(String attr) {
      String a = attr.toLowerCase(Locale.ROOT);
      if (a.startsWith("enchant_")) {
         return a.startsWith("enchant_ultimate_") ? "Ultimate Enchant" : "Enchants";
      }
      if (a.equals("upgrade_level") || a.equals("dungeon_item_level")) {
         return "Stars";
      }
      if (a.equals("unlocked_slots") || a.matches("[a-z]+_\\d+(_gem)?") || a.endsWith("_gem")) {
         return "Gemstones";
      }
      return switch (a) {
         case "rarity_upgrades" -> "Recombobulator";
         case "hot_potato_count" -> "Potato Books";
         case "art_of_war_count" -> "Art of War";
         case "farming_for_dummies_count" -> "Farming for Dummies";
         case "modifier" -> "Reforge";
         case "ability_scroll" -> "Ability Scrolls";
         case "power_ability_scroll" -> "Power Scroll";
         case "ethermerge" -> "Etherwarp";
         case "tuned_transmission" -> "Transmission Tuners";
         case "talisman_enrichment" -> "Enrichment";
         case "dye_item" -> "Dye";
         case "skin" -> "Skin";
         case "heldItem", "helditem" -> "Pet Item";
         case "mana_disintegrator_count" -> "Mana Disintegrators";
         case "jalapeno_count" -> "Jalapeno Book";
         case "wood_singularity_count" -> "Wood Singularity";
         case "divan_powder_coating" -> "Divan Powder Coating";
         case "polarvoid" -> "Polarvoid Books";
         case "thunder_charge" -> "Thunder Charge";
         case "drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module" -> "Drill Parts";
         default -> humanize(a.endsWith("_count") ? a.substring(0, a.length() - 6) : a);
      };
   }

   private static String detailLabel(String attr, JsonObject p) {
      String a = attr.toLowerCase(Locale.ROOT);
      if (a.startsWith("enchant_")) {
         String tag = str(p, "itemTag");
         // ENCHANTMENT_ULTIMATE_WISE_5 -> Ultimate Wise 5
         if (tag != null && tag.startsWith("ENCHANTMENT_")) {
            return humanize(tag.substring("ENCHANTMENT_".length()).toLowerCase(Locale.ROOT));
         }
         return humanize(a.substring("enchant_".length()));
      }
      String g = group(attr);
      String tag = str(p, "itemTag");
      long count = (long) num(p, "count");
      if (tag != null && !tag.isEmpty() && (g.equals("Gemstones") || g.equals("Stars") || g.equals("Ability Scrolls") || g.equals("Reforge") || g.equals("Drill Parts") || g.equals("Pet Item"))) {
         return g + ": " + (count > 1 ? count + "x " : "") + humanize(tag.toLowerCase(Locale.ROOT));
      }
      return g;
   }

   /** "ultimate_wise_5" -> "Ultimate Wise 5". */
   static String humanize(String s) {
      StringBuilder b = new StringBuilder();
      for (String w : s.split("_")) {
         if (w.isEmpty()) {
            continue;
         }
         if (b.length() > 0) {
            b.append(' ');
         }
         b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
      }
      return b.toString();
   }

   private static double num(JsonObject o, String k) {
      JsonElement e = o.get(k);
      return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? 0.0 : e.getAsDouble();
   }

   private static String str(JsonObject o, String k) {
      JsonElement e = o.get(k);
      return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? null : e.getAsString();
   }
}
