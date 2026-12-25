package com.vibeaddons.features.itemtools;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Which enchants an item could still get. Plain Java, so it can be tested without the game. */
final class EnchantRules {
   private EnchantRules() {
   }

   /** Item type from a rarity line: "LEGENDARY DUNGEON SWORD" → the key in types that matches, or null. */
   static String type(String rarityLine, Set<String> types) {
      String l = rarityLine.toUpperCase(Locale.ROOT);
      String best = null;
      for (String t : types) {
         // Longest match at the end of the line wins: FISHING ROD before ROD, LONGSWORD is not a SWORD.
         if ((l.equals(t) || l.endsWith(" " + t)) && (best == null || t.length() > best.length())) {
            best = t;
         }
      }
      return best;
   }

   /**
    * Enchants the item lacks. Enchants that can't go with one it already has are left out; ones that exclude each other
    * are one group, so a group is a choice. The ultimates are always one group.
    */
   static List<List<String>> missing(List<String> possible, List<Set<String>> pools, Set<String> owned) {
      Set<String> have = new HashSet<>();
      owned.forEach(o -> have.add(o.toLowerCase(Locale.ROOT)));
      boolean ultimate = have.stream().anyMatch(o -> o.startsWith("ultimate_"));
      List<String> open = new ArrayList<>();
      next:
      for (String raw : possible) {
         String e = raw.toLowerCase(Locale.ROOT);
         if (have.contains(e) || open.contains(e) || ultimate && e.startsWith("ultimate_")) {
            continue;
         }
         for (Set<String> pool : pools) {
            if (pool.contains(e) && pool.stream().anyMatch(have::contains)) {
               continue next;
            }
         }
         open.add(e);
      }
      List<List<String>> out = new ArrayList<>();
      Set<String> used = new HashSet<>();
      List<String> ults = open.stream().filter(e -> e.startsWith("ultimate_")).toList();
      for (String e : open) {
         if (e.startsWith("ultimate_") || !used.add(e)) {
            continue;
         }
         List<String> group = new ArrayList<>(List.of(e));
         for (Set<String> pool : pools) {
            // Pairs with an ultimate (One For All) say nothing about the normal enchants.
            if (pool.contains(e) && pool.stream().noneMatch(p -> p.startsWith("ultimate_"))) {
               for (String o : open) {
                  if (pool.contains(o) && used.add(o)) {
                     group.add(o);
                  }
               }
            }
         }
         out.add(group);
      }
      if (!ults.isEmpty()) {
         out.add(ults);
      }
      return out;
   }

   /** Enchants below their highest level, as name → {level, max}. */
   static Map<String, int[]> upgradable(Map<String, Integer> levels, Map<String, Integer> max) {
      Map<String, int[]> out = new java.util.TreeMap<>();
      levels.forEach((k, v) -> {
         Integer m = max.get(k.toLowerCase(Locale.ROOT));
         if (m != null && v < m) {
            out.put(k, new int[]{v, m});
         }
      });
      return out;
   }
}
