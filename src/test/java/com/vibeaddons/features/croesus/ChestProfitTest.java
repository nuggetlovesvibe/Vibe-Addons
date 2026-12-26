package com.vibeaddons.features.croesus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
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
   void namesTheEnchantOfABook() {
      assertEquals("§d§lUltimate Wisdom I", ChestProfit.enchant(List.of("§8Combinable in Anvil", "", "§d§lUltimate Wisdom I", "§7Gain Intelligence.")));
      assertEquals("§9Infinite Quiver VI", ChestProfit.enchant(List.of("§9Infinite Quiver VI", "§7Saves arrows.")));
      assertNull(ChestProfit.enchant(List.of("§8Combinable in Anvil")));
   }

   @Test
   void otherItemsAreNotChests() {
      assertNull(read("Backpack", List.of("§7Contents", "§7Dirt")));
      assertNull(read("Obsidian", List.of("§7Cost", "§6100 Coins")));
   }

   /** Lore as on Hypixel (nug's screenshot, Dec 26 2026). */
   private static List<String> run(String opened, String kismet) {
      return List.of("§eFloor VII", "", "§7Players:", " §bSomeone§f: §eTank §b(34)", "", "§7Completed: §b59 mins ago", "", opened,
         "§8Chests expire in 2d 23h!", "", "§7Available Modifiers:", kismet, " §9Dungeon Chest Key", "", "§eClick to view chests!");
   }

   @Test
   void readsRunsInTheList() {
      assertEquals(CroesusRuns.State.UNOPENED, CroesusRuns.state(run("§cNo chests opened yet!", " §8§mKismet Feather")));
      assertEquals(CroesusRuns.State.UNOPENED_NO_KISMET, CroesusRuns.state(run("§cNo chests opened yet!", " §9Kismet Feather")));
      assertEquals(CroesusRuns.State.OPENED, CroesusRuns.state(run("§7Opened Chest: §5Obsidian", " §9Kismet Feather")));
      assertEquals(CroesusRuns.State.OPENED, CroesusRuns.state(List.of("§aNo more Chests to open!")));
      assertNull(CroesusRuns.state(List.of("§7Click to go back")));
   }
}
