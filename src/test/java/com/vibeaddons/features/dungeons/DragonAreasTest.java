package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vibeaddons.features.dungeons.F7Helpers.Drag;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class DragonAreasTest {
   @Test
   void everyDragonSpawnsInItsOwnAreaOnly() {
      for (Drag a : Drag.values()) {
         for (Drag b : Drag.values()) assertEquals(a == b, a.area.contains(b.x, 14, b.z), a + " " + b);
      }
   }

   @Test
   void areaStaysUntilTheDragonDies() {
      DragonAreas t = new DragonAreas();
      t.spawning(Drag.RED, 5000);
      t.spawning(Drag.PURPLE, 5000);
      assertEquals(Drag.RED, t.next("ROBPG"));
      assertEquals(Drag.PURPLE, t.next("PROBG"));
      Vec3 away = new Vec3(56, 30, 90);
      t.update(Map.of(1, new Vec3(27, 14, 59), 2, new Vec3(56, 14, 125)), 5100);
      assertNull(t.next("ROBPG"));
      t.update(Map.of(1, away, 2, away), 60_000); // flying around, long after spawning
      assertEquals(Set.of(Drag.RED, Drag.PURPLE), t.active());
      t.update(Map.of(2, away), 61_000);
      assertEquals(Set.of(Drag.PURPLE), t.active());
   }

   @Test
   void aDragonFlyingThroughIsNotTheOneSpawning() {
      DragonAreas t = new DragonAreas();
      t.update(Map.of(2, new Vec3(56, 30, 90)), 1000); // its own spawn was never seen
      t.spawning(Drag.RED, 6000);
      t.update(Map.of(2, new Vec3(27, 14, 59)), 3000);
      assertEquals(Drag.RED, t.next("ROBPG"));
      t.update(Map.of(2, new Vec3(27, 14, 59), 3, new Vec3(27, 14, 59)), 6100);
      t.update(Map.of(3, new Vec3(27, 14, 59)), 7000);
      assertEquals(Set.of(Drag.RED), t.active());
   }

   @Test
   void areaComesBackWithADragonThatWasOutOfSight() {
      DragonAreas t = new DragonAreas();
      t.spawning(Drag.GREEN, 5000);
      t.update(Map.of(1, new Vec3(27, 14, 94)), 5000);
      t.update(Map.of(), 9000);
      assertTrue(t.active().isEmpty());
      t.update(Map.of(1, new Vec3(56, 30, 90)), 10_000);
      assertEquals(Set.of(Drag.GREEN), t.active());
   }

   @Test
   void forgetsADragonThatNeverComes() {
      DragonAreas t = new DragonAreas();
      t.spawning(Drag.BLUE, 5000);
      t.update(Map.of(), 7000);
      assertEquals(Drag.BLUE, t.next("ROBPG")); // late because of lag
      t.update(Map.of(), 8001);
      assertTrue(t.active().isEmpty());
   }
}
