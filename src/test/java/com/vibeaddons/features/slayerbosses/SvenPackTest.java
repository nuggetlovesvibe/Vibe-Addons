package com.vibeaddons.features.slayerbosses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SvenPackTest {
   private static final double FAR = Double.MAX_VALUE;

   @Test
   void picksTheChiefTheBossSitsIn() {
      assertEquals(7, SvenPack.choose(-1, FAR, 7, 0.2, 3.0));
      assertEquals(7, SvenPack.choose(3, 2.0, 7, 0.2, 2.0), "clear contact switches");
      assertEquals(7, SvenPack.choose(-1, FAR, 7, 0.2, FAR), "last chief alive");
   }

   @Test
   void keepsTheChiefWhenAnotherWalksBy() {
      assertEquals(3, SvenPack.choose(3, 0.6, 7, 0.5, 0.6));
      assertEquals(3, SvenPack.choose(3, 5.9, 7, 2.0, 5.9));
      assertEquals(7, SvenPack.choose(3, 6.1, 7, 2.0, 6.1));
   }

   @Test
   void picksNothingWhenNoChiefIsNear() {
      assertEquals(-1, SvenPack.choose(-1, FAR, 7, 3.6, 9.0));
      assertEquals(-1, SvenPack.choose(-1, FAR, -1, FAR, FAR));
   }

   @Test
   void readsTags() {
      assertEquals("Howling", SvenPack.chiefName("[Lv400] Howling Wolf 8M/8M❤"));
      assertNull(SvenPack.chiefName("[Lv400] Follower Soul 3M/3M❤"));
      assertEquals(0.5, SvenPack.hpFraction("☠ Packmaster Soul 30M/60M❤"), 1e-9);
      assertEquals(0.01, SvenPack.hpFraction("☠ Packmaster Soul 600,000/60M❤"), 1e-9);
      assertEquals(-1.0, SvenPack.hpFraction("Packmaster Soul"));
   }

   @Test
   void readsOwners() {
      assertTrue(SlayerBosses.isName(SlayerBosses.owner("Steve's SLAYER BOSS"), "steve"));
      assertTrue(SlayerBosses.isName(SlayerBosses.owner("[MVP+] Steve's SLAYER BOSS"), "Steve"));
      assertTrue(SlayerBosses.isName(SlayerBosses.owner("Spawned by: Steve"), "Steve"));
      assertFalse(SlayerBosses.isName(SlayerBosses.owner("xSteve's SLAYER BOSS"), "Steve"));
      assertNull(SlayerBosses.owner("☠ Packmaster Soul 30M/60M❤"));
   }
}
