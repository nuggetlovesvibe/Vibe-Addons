package com.vibeaddons.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Every dungeon feature hangs off this: the floor must survive sidebars that drop the location line. */
class DungeonStateTest {
   private static final List<String> CLEAR = List.of("12/25/26 m12A", " ⏣ The Cata\uD83C\uDF20combs (M7)", "Time Elapsed: 04m 12s");
   private static final List<String> DRAGONS = List.of("12/25/26 m12A", "- Power Dragon 1.2B❤", "- Ice Dragon 900M❤");
   private static final List<String> HUB = List.of("12/25/26 m12A", " ⏣ Village");
   private static final List<String> NONE = List.of();

   private static DungeonState inRun() {
      DungeonState s = new DungeonState();
      for (int i = 0; i < 3; i++) {
         s.read(CLEAR, NONE, true, 1_000_000L + i * 1000L);
      }
      return s;
   }

   @Test
   void floorSurvivesTheBossSidebar() {
      DungeonState s = inRun();
      assertEquals(1_000_000L - 252_000L, s.runStart());
      for (int i = 0; i < 300; i++) {
         s.read(DRAGONS, NONE, true, 1_010_000L + i * 1000L);
      }
      assertTrue(s.in());
      assertTrue(s.master());
      assertEquals(7, s.floor());
   }

   @Test
   void otherPlacesAndNewWorldsEndIt() {
      DungeonState s = inRun();
      s.read(HUB, NONE, true, 0L);
      assertTrue(s.in());
      s.read(HUB, NONE, true, 0L);
      s.read(HUB, NONE, true, 0L);
      assertFalse(s.in());
      assertEquals(-1, s.floor());

      s = inRun();
      s.newWorld();
      s.read(NONE, List.of("Area: Dungeon Hub"), true, 0L);
      assertFalse(s.in());

      // The last server's sidebar lingering for one read must not stick.
      s.read(CLEAR, NONE, true, 0L);
      s.read(NONE, NONE, true, 0L);
      assertFalse(s.in());
   }

   @Test
   void chatFillsInAMissingFloor() {
      DungeonState s = new DungeonState();
      s.chat("-----------------------------\n[MVP+] Someone entered MM The Catacombs, Floor VII!\n-----------------------------", 1000L);
      s.newWorld();
      assertFalse(s.in());
      s.read(NONE, List.of("Dungeon: Catacombs"), true, 5000L);
      assertEquals(7, s.floor());
      assertTrue(s.master());

      s = new DungeonState();
      s.chat("[BOSS] Sadan: ENOUGH!", 0L);
      assertEquals(6, s.floor());
      assertFalse(s.master());

      s = new DungeonState();
      s.chat("Party > [MVP+] Someone: [BOSS] Necron: hi", 0L);
      assertFalse(s.in());
      s.chat("Someone picked the Corrupted Orange Relic!", 0L);
      assertEquals(7, s.floor());
      assertTrue(s.master());
   }
}
