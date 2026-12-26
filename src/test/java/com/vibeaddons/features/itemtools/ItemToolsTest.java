package com.vibeaddons.features.itemtools;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ItemToolsTest {
   @Test
   void accessoryPowerByRarity() {
      assertEquals(3, AccessoryMath.powerOf("COMMON ACCESSORY"));
      assertEquals(5, AccessoryMath.powerOf("a UNCOMMON ACCESSORY a"));
      assertEquals(16, AccessoryMath.powerOf("LEGENDARY DUNGEON ACCESSORY"));
      assertEquals(5, AccessoryMath.powerOf("VERY SPECIAL ACCESSORY"));
      assertEquals(3, AccessoryMath.powerOf("SPECIAL ACCESSORY"));
      assertEquals(12, AccessoryMath.recombed(8));
      assertEquals(22, AccessoryMath.recombed(16));
      assertEquals(22, AccessoryMath.recombed(22));
   }

   @Test
   void accessoryFamilies() {
      Map<String, String> f = AccessoryMath.families(List.of("WOLF_TALISMAN", "WOLF_RING", "SPEED_TALISMAN", "ABICASE_REZAR", "ABICASE_BLUE_RED"),
         Map.of("WOLF_TALISMAN", List.of("WOLF_RING")));
      assertEquals(f.get("WOLF_TALISMAN"), f.get("WOLF_RING"));
      assertNotEquals(f.get("WOLF_TALISMAN"), f.get("SPEED_TALISMAN"));
      assertEquals("ABICASE", f.get("ABICASE_REZAR"));
      assertEquals("ABICASE", f.get("ABICASE_BLUE_RED"));
   }

   @Test
   void accessoryCost() {
      Map<String, Double> listed = new java.util.HashMap<>(Map.of("ARTIFACT", 11_300_000.0, "RING", 1_300_000.0, "TALISMAN", 0.0));
      Map<String, Double> usual = Map.of("ARTIFACT", 11_400_000.0, "RING", 1_200_000.0, "TALISMAN", 500.0);
      AccessoryCost.Prices p = new AccessoryCost.Prices() {
         public double bazaar(String id) {
            return id.equals("DUST") ? 10 : 0;
         }

         public double listed(String id) {
            return listed.getOrDefault(id, -1.0);
         }

         public double usual(String id) {
            return usual.getOrDefault(id, 0.0);
         }

         public boolean soulbound(String id) {
            return id.startsWith("BOUND");
         }
      };
      Map<String, List<AccessoryCost.Craft>> crafts = Map.of(
         "RING", List.of(new AccessoryCost.Craft(Map.of("TALISMAN", 8.0), 1)),
         "ARTIFACT", List.of(new AccessoryCost.Craft(Map.of("RING", 9.0), 1)),
         "BOUND", List.of(new AccessoryCost.Craft(Map.of("RING", 4.0, "DUST", 5.0), 1)));
      java.util.function.Function<String, List<AccessoryCost.Craft>> r = id -> crafts.getOrDefault(id, List.of());
      // The lowest BIN, never 9 rings of 8 talismans at 500 each.
      assertEquals(new AccessoryCost.Cost(11_300_000, false, false, false), new AccessoryCost(p, r, Set.of()).of("ARTIFACT"));
      assertEquals(new AccessoryCost.Cost(0, false, false, true), new AccessoryCost(p, r, Set.of()).of("TALISMAN"));
      assertEquals(new AccessoryCost.Cost(5_200_050, true, false, false), new AccessoryCost(p, r, Set.of()).of("BOUND"));
      // Owning one ring makes one free, not all four.
      assertEquals(3_900_050, new AccessoryCost(p, r, Set.of("RING")).of("BOUND").coins());
      // Not listed and its parts aren't either: no price.
      listed.put("RING", 0.0);
      assertEquals(new AccessoryCost.Cost(0, false, false, true), new AccessoryCost(p, r, Set.of()).of("RING"));
      listed.remove("ARTIFACT");
      assertEquals(new AccessoryCost.Cost(11_400_000, false, true, false), new AccessoryCost(p, r, Set.of()).of("ARTIFACT"));
   }

   @Test
   void accessoryRequirement() {
      assertTrue(ItemStore.locked(List.of("§7Accessory Power: §6+5", "§4☠ §cRequires §5Zombie Slayer 6§c.", "§a§lUNCOMMON ACCESSORY")));
      assertFalse(ItemStore.locked(List.of("§7Accessory Power: §6+5", "§7Requires quest progress!", "§a§lUNCOMMON ACCESSORY")));
   }

   @Test
   void accessoryTiers() {
      Map<String, List<String>> up = Map.of("RING", List.of("ARTIFACT"), "TALISMAN", List.of("RING"), "ARTIFACT", List.of("RELIC"));
      Set<String> known = Set.of("TALISMAN", "RING", "ARTIFACT");
      assertEquals(Set.of("RING", "ARTIFACT"), AccessoryMath.above("TALISMAN", up, known));
      assertEquals(Set.of(), AccessoryMath.above("ARTIFACT", up, known));
      assertEquals(0, ItemStore.power(List.of("§8Legacy Item", "§6§lLEGENDARY ACCESSORY")));
      assertTrue(AccessoryMath.noRecomb("VOTER_BADGE_SUPREME"));
   }

   @Test
   void enchantTypeIsTheWholeWord() {
      Set<String> types = Set.of("SWORD", "LONGSWORD", "FISHING ROD", "BOW");
      assertEquals("SWORD", EnchantRules.type("LEGENDARY DUNGEON SWORD", types));
      assertEquals("LONGSWORD", EnchantRules.type("MYTHIC DUNGEON LONGSWORD", types));
      assertEquals("FISHING ROD", EnchantRules.type("RARE FISHING ROD", types));
      assertNull(EnchantRules.type("RARE ACCESSORY", types));
   }

   @Test
   void missingEnchantsRespectConflicts() {
      List<String> possible = List.of("sharpness", "smite", "giant_killer", "titan_killer", "PROSECUTE", "execute", "ultimate_wise", "ultimate_soul_eater");
      List<Set<String>> pools = List.of(Set.of("giant_killer", "titan_killer"), Set.of("execute", "prosecute"), Set.of("ultimate_wise", "ultimate_soul_eater"),
         Set.of("ultimate_one_for_all", "sharpness"));
      assertEquals(List.of(List.of("smite"), List.of("prosecute", "execute")),
         EnchantRules.missing(possible, pools, Set.of("sharpness", "giant_killer", "ultimate_wise")));
      assertEquals(List.of("ultimate_wise", "ultimate_soul_eater"), EnchantRules.missing(possible, pools, Set.of("sharpness")).getLast());
   }

   @Test
   void upgradableEnchants() {
      Map<String, int[]> up = EnchantRules.upgradable(Map.of("sharpness", 5, "looting", 5), Map.of("sharpness", 7, "looting", 5));
      assertEquals(Set.of("sharpness"), up.keySet());
      assertArrayEquals(new int[]{5, 7}, up.get("sharpness"));
   }

   @Test
   void durations() {
      assertEquals(5_400_000L, Durations.parse("1h 30m"));
      assertEquals(86_400_000L + 1000L, Durations.parse("1d 1s"));
      assertEquals(3 * 86_400_000L, Durations.parse("3 days"));
      assertEquals(12 * 3_600_000L + 5 * 60_000L, Durations.parse("12 hours, 5 minutes"));
      assertEquals(-1, Durations.parse("Completed!"));
      assertEquals("1d 1h", Durations.shortText(90_000_000L));
      assertEquals("59s", Durations.shortText(59_900L));
   }

   @Test
   void museumCatalog() {
      MissingMuseum.Catalog c = MissingMuseum.load(JsonParser.parseString("""
         {"items":{"combat":["DIVER","ABYSSAL","CREEPER_HAT","NO_XP"]},"itemToXp":{"DIVER":3,"ABYSSAL":10,"CREEPER_HAT":1},
          "sets_to_items":{"DIVER":["DIVER_HELMET","DIVER_BOOTS"],"ABYSSAL":["ABYSSAL_HELMET"]},"children":{"ABYSSAL":"DIVER"},
          "mapped_ids":{"STARRED_CREEPER_HAT":"CREEPER_HAT"},"set_exceptions":{"DEEP":"ABYSSAL"}}""").getAsJsonObject());
      assertEquals(Set.of("DIVER", "ABYSSAL", "CREEPER_HAT"), c.xp().keySet());
      assertEquals("DIVER", c.byItem().get("DIVER_BOOTS"));
      assertEquals("CREEPER_HAT", c.byItem().get("STARRED_CREEPER_HAT"));
      assertEquals("DIVER", c.byName().get(MissingMuseum.squash("§aDiver Armor")));
      assertEquals("ABYSSAL", c.byName().get(MissingMuseum.squash("Deep Armor")));
      // A donated higher tier covers the lower one.
      assertTrue(MissingMuseum.covered(Set.of("ABYSSAL"), c.child()).contains("DIVER"));
   }

   private static PetsGrid.Pet pet(String id, String name, boolean favourite) {
      return new PetsGrid.Pet(id, name, 1, 0, null, PetsGrid.tier(id), PetsGrid.level(name), favourite);
   }

   @Test
   void petsMenuTitles() {
      assertTrue(PetsGrid.petsMenu("Pets"));
      assertTrue(PetsGrid.petsMenu("(1/3) Pets"));
      assertTrue(PetsGrid.petsMenu("Pets (2/3)"));
      assertFalse(PetsGrid.petsMenu("Pets: Exp Share"));
   }

   @Test
   void petsAreSortedAndSearched() {
      PetsGrid.Pet bee = pet("BEE;2", "§7[Lvl 5] §9Bee", true);
      PetsGrid.Pet wolf = pet("WOLF;4", "§7[Lvl 80] §6Wolf", false);
      PetsGrid.Pet lion = pet("LION;3", "§7[Lvl 100] §5Lion", false);
      java.util.List<PetsGrid.Pet> all = java.util.List.of(lion, wolf, bee);
      assertEquals(java.util.List.of(bee, wolf, lion), PetsGrid.arrange(all, "", false));
      assertEquals(java.util.List.of(bee, lion, wolf), PetsGrid.arrange(all, "", true));
      assertEquals(java.util.List.of(wolf), PetsGrid.arrange(all, "80 wol", false));
   }

   @Test
   void itemsThatSkipTheInventoryWentToASack() {
      SackPickups s = new SackPickups();
      s.taken("COBBLESTONE", "Cobblestone", 5, 10);
      s.gained("COBBLESTONE", 2, 11);
      assertTrue(s.sacked(13, 0).isEmpty());
      assertEquals(List.of(new SackPickups.Pickup("COBBLESTONE", "Cobblestone", 3)), s.sacked(14, 0));
      assertTrue(s.sacked(15, 0).isEmpty());
      // Hypixel's message for the same items only adds what wasn't shown yet.
      assertEquals(4, s.unseen("COBBLESTONE", 7, 5_000));
      assertEquals(7, s.unseen("COBBLESTONE", 7, 5_000));
   }

   @Test
   void itemsInTheInventoryAreNotSacked() {
      SackPickups s = new SackPickups();
      s.gained("COAL", 4, 10);
      s.taken("COAL", "Coal", 4, 11);
      assertTrue(s.sacked(30, 0).isEmpty());
      // A gain from long ago doesn't explain a new pickup, and an old credit no longer counts.
      s.gained("COAL", 1, 30);
      s.sacked(40, 0);
      s.taken("COAL", "Coal", 1, 41);
      assertEquals(1, s.sacked(45, 0).size());
      assertEquals(1, s.unseen("COAL", 1, SackPickups.CREDIT_MS + 1));
   }
}
