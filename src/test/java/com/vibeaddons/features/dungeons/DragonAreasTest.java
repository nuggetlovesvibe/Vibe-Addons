package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
      assertEquals(Drag.RED, t.next("ROBPG", 1000));
      assertEquals(Drag.PURPLE, t.next("PROBG", 1000));
      Vec3 away = new Vec3(56, 30, 90);
      t.update(Map.of(1, new Vec3(27, 14, 59), 2, new Vec3(56, 14, 125)), 5100);
      assertNull(t.next("ROBPG", 5100));
      t.update(Map.of(1, away, 2, away), 60_000); // flying around, long after spawning
      assertEquals(Set.of(Drag.RED, Drag.PURPLE), t.active());
      t.update(Map.of(2, away), 61_000);
      assertEquals(Set.of(Drag.PURPLE), t.active());
      t.spawning(Drag.RED, 70_000); // the same dragon again, another one is still flying through its area
      t.update(Map.of(2, new Vec3(27, 14, 59)), 66_000);
      assertEquals(Drag.RED, t.next("ROBPG", 66_000));
   }

   @Test
   void forgetsADragonThatNeverComes() {
      DragonAreas t = new DragonAreas();
      t.spawning(Drag.BLUE, 5000);
      t.update(Map.of(), 9000);
      assertFalse(t.active().isEmpty());
      t.update(Map.of(), 10_001);
      assertTrue(t.active().isEmpty());
   }
}
