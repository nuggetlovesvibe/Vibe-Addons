package com.vibeaddons.features.itemtools;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Accessory Power numbers and upgrade families. Plain Java, so it can be tested without the game. */
final class AccessoryMath {
   private static final String[] TIERS = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
   private static final int[] POWER = {3, 5, 8, 12, 16, 22};

   private AccessoryMath() {
   }

   /** Accessory Power for a rarity line like "LEGENDARY DUNGEON ACCESSORY". */
   static int powerOf(String rarityLine) {
      String l = rarityLine.toUpperCase(java.util.Locale.ROOT);
      if (l.contains("VERY SPECIAL")) {
         return 5;
      }
      if (l.contains("SPECIAL")) {
         return 3;
      }
      // Whole words: "UNCOMMON" also contains "COMMON".
      for (String w : l.split("[^A-Z]+")) {
         for (int i = 0; i < TIERS.length; i++) {
            if (TIERS[i].equals(w)) {
               return POWER[i];
            }
         }
      }
      return 0;
   }

   /** Accessories a Recombobulator 3000 can't be used on. */
   static boolean noRecomb(String id) {
      return id.startsWith("VOTER_BADGE") || Set.of("BEASTSLAYERS_CODEX", "BOOK_OF_PROGRESSION", "PANDORAS_BOX", "RUNEBOOK").contains(id);
   }

   /** Every known accessory this one can still become, over any number of upgrades. Empty for a max tier. */
   static Set<String> above(String id, Map<String, List<String>> upgrades, Set<String> known) {
      Set<String> seen = new HashSet<>(Set.of(id));
      Deque<String> todo = new ArrayDeque<>(seen);
      while (!todo.isEmpty()) {
         for (String n : upgrades.getOrDefault(todo.poll(), List.of())) {
            if (seen.add(n)) {
               todo.add(n);
            }
         }
      }
      seen.remove(id);
      seen.retainAll(known);
      return seen;
   }

   /** Accessory Power one rarity higher (what a recombobulator gives); the same number at the top or when unknown. */
   static int recombed(int power) {
      if (power == 32) {
         return 44; // Hegemony Artifact counts double
      }
      for (int i = 0; i < POWER.length - 1; i++) {
         if (POWER[i] == power) {
            return POWER[i + 1];
         }
      }
      return power;
   }

   /**
    * Groups accessories that replace each other: only the best one of a family counts. Every id gets its family's name.
    * upgrades: id → everything it upgrades into.
    */
   static Map<String, String> families(Collection<String> ids, Map<String, List<String>> upgrades) {
      Map<String, Set<String>> links = new HashMap<>();
      upgrades.forEach((from, tos) -> {
         for (String to : tos) {
            links.computeIfAbsent(from, k -> new HashSet<>()).add(to);
            links.computeIfAbsent(to, k -> new HashSet<>()).add(from);
         }
      });
      Map<String, String> out = new HashMap<>();
      for (String id : ids) {
         if (out.containsKey(id)) {
            continue;
         }
         Deque<String> todo = new ArrayDeque<>(List.of(id));
         out.put(id, id);
         while (!todo.isEmpty()) {
            for (String n : links.getOrDefault(todo.poll(), Set.of())) {
               if (out.putIfAbsent(n, id) == null) {
                  todo.add(n);
               }
            }
         }
      }
      // Only one Abicase counts.
      String abicase = null;
      for (Map.Entry<String, String> e : out.entrySet()) {
         if (e.getKey().startsWith("ABICASE_")) {
            abicase = "ABICASE";
            e.setValue(abicase);
         }
      }
      return out;
   }
}
