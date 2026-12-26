package com.vibeaddons.features.croesus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ChestProfitTest {
   private static final List<String> LORE = List.of("§7Contents", "§dUndead Essence §8x48", "§aEnchanted Book (§d§lUltimate Jerry I§a)", "", "§7Cost",
      "§61,250,000 Coins", "§9Dungeon Chest Key", "", "§eClick to open!");

   private static ChestProfit.Value read(String name, List<String> lore) {
      return ChestProfit.fromLore(name, lore, line -> line.contains("Key") ? Double.valueOf(400_000) : line.contains("Undead Essence") ? Double.valueOf(50_000) : null);
   }

   @Test
   void readsAChestWhateverItsNameIs() {
      for (String name : List.of("Obsidian Chest", "Obsidian", "Something New")) {
         ChestProfit.Value v = read(name, LORE);
         assertNotNull(v, name);
         assertEquals(1_650_000, v.cost(), 0.01);
         assertEquals(50_000, v.value(), 0.01);
         assertEquals(1, v.unknown());
         assertFalse(v.opened());
      }
      ChestProfit.Value free = read("Wood", List.of("§7Contents", "§dWither Essence §8x8", "", "§7Cost", "§aFREE"));
      assertEquals(0, free.cost(), 0.01);
      assertEquals(1, free.unknown());
      assertTrue(read("Gold", List.of("§7Contents", "§dWither Essence §8x8", "", "§aAlready opened!")).opened());
   }

   @Test
   void otherItemsAreNotChests() {
      assertNull(read("Backpack", List.of("§7Contents", "§7Dirt")));
      assertNull(read("Obsidian", List.of("§7Cost", "§6100 Coins")));
   }

   @Test
   void readsRunsInTheList() {
      assertEquals(false, CroesusRuns.opened(List.of("§7Floor VII", "", "§cNo Chests Opened!")));
      assertEquals(false, CroesusRuns.opened(List.of("§8No chests opened yet!")));
      assertEquals(true, CroesusRuns.opened(List.of("§7Floor VII", "§7Opened Chest: §5Obsidian")));
      assertEquals(true, CroesusRuns.opened(List.of("§aNo more Chests to open!")));
      assertNull(CroesusRuns.opened(List.of("§7Click to go back")));
      assertEquals(0, CroesusRuns.cell(10));
      assertEquals(27, CroesusRuns.cell(43));
      assertEquals(-1, CroesusRuns.cell(9));
      assertEquals(-1, CroesusRuns.cell(53));
   }

   private static Map<Integer, RunLog.Seen> menu(String... floors) {
      Map<Integer, RunLog.Seen> m = new HashMap<>();
      for (int i = 0; i < floors.length; i++) {
         m.put(i, new RunLog.Seen(floors[i].replace("*", ""), floors[i].endsWith("*")));
      }
      return m;
   }

   @Test
   void kismetStaysOnItsRun() {
      RunLog log = new RunLog();
      log.sync(menu("M7", "M6", "M7"), true);
      assertTrue(log.markKismet(1));
      assertFalse(log.markKismet(1));
      assertFalse(log.sync(menu("M7", "M6", "M7"), true));

      // A run the mod counted, and one it didn't.
      log.finished();
      log.sync(menu("M7", "M7", "M6", "M7"), true);
      assertTrue(log.kismet(2));
      log.sync(menu("F5", "M7", "M7", "M6", "M7"), true);
      assertTrue(log.kismet(3));
      assertFalse(log.kismet(2));

      // The oldest expired, others got opened.
      log.sync(menu("F5", "M7*", "M7", "M6*"), true);
      assertTrue(log.kismet(3));
      assertEquals(4, log.runs.size());
   }

   @Test
   void identicalFloorsUseTheCountedRuns() {
      RunLog log = new RunLog();
      log.sync(menu("M7", "M7"), true);
      log.markKismet(0);
      log.finished();
      log.finished();
      log.markKismet(0); // rerolled in the dungeon itself
      log.sync(menu("M7", "M7", "M7", "M7"), true);
      assertTrue(log.kismet(0));
      assertFalse(log.kismet(1));
      assertTrue(log.kismet(2));
   }

   @Test
   void countedRunThatNeverReachedCroesusIsDropped() {
      RunLog log = new RunLog();
      log.sync(menu("M7", "M6", "F5"), true);
      log.markKismet(1);
      log.finished();
      log.sync(menu("M7", "M6", "F5"), true);
      assertTrue(log.kismet(1));
      assertEquals(3, log.runs.size());
   }

   @Test
   void pagesKeepTheirPlace() {
      RunLog log = new RunLog();
      log.sync(menu("M7", "M6"), false);
      log.sync(Map.of(28, new RunLog.Seen("F1", false)), true);
      log.markKismet(28);
      log.sync(menu("M5", "M7", "M6"), false);
      assertTrue(log.kismet(29));
   }
}
