package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.vibeaddons.features.dungeons.WaypointStore.Place;
import com.vibeaddons.features.dungeons.WaypointStore.Waypoint;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class WaypointStoreTest {
   /** The marked corner of a one-cell room centred at x/z, for each rotation (same order as DungeonScan's corners). */
   private static Place room(int x, int z, int rotation) {
      int[][] corners = {{-15, -15}, {15, -15}, {15, 15}, {-15, 15}};
      int[] c = corners[rotation / 90];
      return new Place("Test", new BlockPos(x + c[0], 0, z + c[1]), rotation);
   }

   @Test
   void sameBlockOfTheRoomInEveryRotation() {
      // 3 blocks along the wall and 7 into the room from the marked corner, clockwise.
      BlockPos[] expected = {new BlockPos(-15 + 3, 70, -15 + 7), new BlockPos(15 - 7, 70, -15 + 3), new BlockPos(15 - 3, 70, 15 - 7), new BlockPos(-15 + 7, 70, 15 - 3)};
      for (int placed = 0; placed < 4; placed++) {
         WaypointStore store = new WaypointStore();
         Place first = room(-185, -89, placed * 90);
         assertEquals(1, store.add(first, expected[placed].offset(-185, 0, -89)));
         Waypoint w = store.in("Test").getFirst();
         for (int next = 0; next < 4; next++) {
            Place later = room(-57, -153, next * 90);
            BlockPos world = expected[next].offset(-57, 0, -153);
            assertEquals(world, later.toWorld(w.rel()));
            assertSame(w, store.at(later, world));
            assertNull(store.at(later, world.above()));
         }
      }
   }

   @Test
   void numbersFollowTheListOrder() {
      WaypointStore store = new WaypointStore();
      Place p = room(-185, -185, 0);
      for (int i = 0; i < 3; i++) {
         assertEquals(i + 1, store.add(p, new BlockPos(-180 + i, 70, -180)));
      }
      List<Waypoint> before = List.copyOf(store.in("Test"));
      store.renumber("Test", before.get(2), 1);
      assertEquals(List.of(before.get(2), before.get(0), before.get(1)), store.in("Test"));
      store.remove("Test", before.get(0));
      assertEquals(2, store.number("Test", before.get(1)));
      store.remove("Test", before.get(1));
      store.remove("Test", before.get(2));
      assertEquals(0, store.rooms.size());
   }
}
