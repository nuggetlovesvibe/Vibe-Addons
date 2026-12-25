package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vibeaddons.core.util.SecretEvents;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class DungeonModulesTest {
   @Test
   void recapReadsDeathsAndRunEnd() {
      assertEquals("nug", DungeonRecap.died("☠ nug was killed by Lost Adventurer and became a ghost."));
      assertEquals("You", DungeonRecap.died("☠ You were killed by Withermancer and became a ghost."));
      assertNull(DungeonRecap.died("☠ Defeated Maxor, Storm, Goldor, and Necron in 06m 20s"));
      assertTrue(DungeonRecap.isEnd("☠ Defeated Bonzo in 02m 05s (NEW RECORD!)"));
      assertTrue(DungeonRecap.isEnd("☠ Defeated Maxor, Storm, Goldor, and Necron in 06m 20s"));
      assertFalse(DungeonRecap.isEnd("☠ nug was killed by Bonzo and became a ghost."));
   }

   @Test
   void recapLagIsRealTimeMinusTicks() {
      assertEquals(0, DungeonRecap.lagMs(1000, 21));
      assertEquals(500, DungeonRecap.lagMs(10_000, 190));
      assertEquals("2m 05s", DungeonRecap.time(125_900));
   }

   @Test
   void draftKnowsWhoFailed() {
      assertEquals("nug", ArchitectDraft.failedBy("PUZZLE FAIL! nug killed a Blaze in the wrong order! Yikes!"));
      assertEquals("nug", ArchitectDraft.failedBy("[STATUE] Oruo the Omniscient: nug chose the wrong answer! I shall never forget this moment of misrememberance."));
      assertNull(ArchitectDraft.failedBy("PUZZLE SOLVED! nug wasn't fooled by Baxter! Good job!"));
   }

   @Test
   void refillOnlyWhenLow() {
      assertEquals(0, SackRefill.need(9, 16, 50));
      assertEquals(8, SackRefill.need(8, 16, 50));
      assertEquals(16, SackRefill.need(0, 16, 50));
      assertEquals("ENDER_PEARL", SackRefill.key("Ender Pearl"));
   }

   @Test
   void bloodMobLandsAlongItsPath() {
      assertNull(BloodCampHelper.landing(new Vec3(1, 70, 1), new Vec3(1, 70, 1), true));
      Vec3 p = BloodCampHelper.landing(new Vec3(0, 70, 0), new Vec3(0.5, 70, 0), false);
      assertEquals(11.9, p.x, 1.0E-6);
      assertEquals(70, p.y, 1.0E-6);
      assertEquals("", BloodCampHelper.textureHash("not base64!"));
   }

   @Test
   void secretItemsAndMimicCharm() {
      assertTrue(SecretEvents.isSecretItem("Architect's First Draft"));
      assertTrue(SecretEvents.isSecretItem("Healing VIII Splash Potion"));
      assertFalse(SecretEvents.isSecretItem("Rotten Flesh"));
      assertTrue(MoreHelpers.Mimic.isCharm("CHARM You charmed a Mimic and captured 2 Shards from it."));
   }
}
