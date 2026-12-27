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

   private static String gzip(String json) throws Exception {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      try (java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(out)) {
         gz.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
      return java.util.Base64.getEncoder().encodeToString(out.toByteArray());
   }

   private static Waypoint made(int x, String name, boolean enabled, int color) {
      Waypoint w = new Waypoint();
      w.x = x;
      w.y = 70;
      w.z = 9;
      w.name = name;
      w.enabled = enabled;
      w.ownColor = color >= 0;
      w.color = Math.max(0, color);
      return w;
   }

   @Test
   void readsOdinPacks() throws Exception {
      String pack = gzip("{\"Admin\":[{\"blockPos\":{\"x\":4,\"y\":71,\"z\":12},\"color\":\"#FF8800FF\",\"filled\":true,\"depth\":false,\"title\":\"&aHere\"}]}");
      WaypointStore store = new WaypointStore();
      assertEquals(new WaypointShare.Result(1, 0, 1), WaypointShare.decode(store, pack, n -> n));
      Waypoint w = store.in("Admin").getFirst();
      assertEquals(new BlockPos(4, 71, 12), w.rel());
      assertEquals("Here", w.name);
      assertEquals(0xFF8800, com.vibeaddons.core.ui.Palette.rgb(w.color));
   }

   @Test
   void ownCodesKeepEverythingAndDontDouble() {
      WaypointStore from = new WaypointStore();
      from.merge("Admin", List.of(made(1, "Lever", true, -1), made(2, "", false, 12), made(3, "Third", true, 21)));
      from.merge("Boss F7", List.of(made(100, "Pad", true, -1)));
      from.in("Admin").getFirst().showNumber = false;
      from.in("Admin").get(1).showName = false;
      String code = WaypointShare.encode(from, from.rooms.keySet(), new DungeonWaypoints.Config());
      WaypointStore to = new WaypointStore();
      to.merge("Admin", List.of(made(3, "Mine", true, -1)));
      assertEquals(new WaypointShare.Result(3, 1, 2), WaypointShare.decode(to, "  " + code + "\n", n -> n));
      assertEquals(List.of("Mine", "Lever", ""), to.in("Admin").stream().map(w -> w.name).toList());
      Waypoint hidden = to.in("Admin").get(2);
      assertEquals(false, hidden.enabled);
      assertEquals(12, hidden.color);
      assertEquals(List.of(true, false, true), to.in("Admin").stream().map(w -> w.showNumber).toList());
      assertEquals(List.of(true, true, false), to.in("Admin").stream().map(w -> w.showName).toList());
      assertEquals(false, to.in("Admin").get(1).ownColor);
      assertEquals(1, to.in("Boss F7").size());
   }

   @Test
   void badCodesChangeNothing() {
      WaypointStore store = new WaypointStore();
      for (String bad : new String[]{null, "", "hello", "{}", "{\"Admin\":[{\"vibe\":-1}]}", "{\"Admin\":[{\"vibe\":-1,\"blockPos\":{\"x\":9999,\"y\":1,\"z\":1}}]}"}) {
         org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> WaypointShare.decode(store, bad, n -> n));
      }
      assertEquals(0, store.rooms.size());
   }
}
