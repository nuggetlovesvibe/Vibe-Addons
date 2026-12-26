package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class TeleportMazeTest {
   private static final int X = -196;
   private static final int Z = -164;

   /** Seven cells with a pad in each corner, one pad in the start cell (0) and one in the middle. */
   private static List<BlockPos> room() {
      List<BlockPos> out = new ArrayList<>();
      for (int cx = 0; cx < 3; cx++) {
         for (int cz = 0; cz < 3; cz++) {
            int cell = cx * 3 + cz;
            int[][] at = cell == 0 || cell == 4 ? new int[][]{{3, 3}} : new int[][]{{0, 0}, {6, 0}, {0, 6}, {6, 6}};
            for (int[] a : at) {
               out.add(new BlockPos(X + cx * 8 + a[0], 69, Z + cz * 8 + a[1]));
            }
         }
      }
      return out;
   }

   private static TeleportMaze.Pad pad(TeleportMaze m, int x, int z) {
      return m.pads().stream().filter(p -> p.pos.getX() == X + x && p.pos.getZ() == Z + z).findFirst().orElseThrow();
   }

   @Test
   void cellsAtNegativeCoordinates() {
      TeleportMaze m = new TeleportMaze();
      m.update(room());
      for (TeleportMaze.Pad p : m.pads()) {
         assertEquals(p.cell, m.cell(p.pos.getX() + 0.5, p.pos.getZ() + 0.5));
      }
      assertEquals(-1, m.cell(X - 5, Z));
      assertNull(m.next(X + 12, Z + 12));
   }

   @Test
   void followsTheLookDirectionEvenWhenPastThePad() {
      TeleportMaze m = new TeleportMaze();
      m.update(room());
      m.walk(X + 3.5, Z + 3.5);
      // The teleport arrives when the player has run on; lands at (0, 16) in cell 2 looking along +x.
      m.teleport(X + 7.4, Z + 7.4, X + 0.5, Z + 16.5, -90.0F);
      assertTrue(pad(m, 0, 16).bad);
      assertEquals(pad(m, 6, 16), m.next(X + 1.0, Z + 17.0));
   }

   @Test
   void setbacksDoNotCount() {
      TeleportMaze m = new TeleportMaze();
      m.update(room());
      m.walk(X + 0.5, Z + 16.5);
      m.teleport(X + 1.0, Z + 17.0, X + 6.5, Z + 16.5, 0.0F);
      assertFalse(m.pads().stream().anyMatch(p -> p.bad));
   }

   @Test
   void padsLoadingLateKeepWhatWasLearned() {
      TeleportMaze m = new TeleportMaze();
      List<BlockPos> all = room();
      m.update(all.subList(10, all.size()));
      m.pads().get(0).bad = true;
      BlockPos bad = m.pads().get(0).pos;
      m.update(all);
      assertEquals(30, m.pads().size());
      assertTrue(m.pads().stream().filter(p -> p.pos.equals(bad)).findFirst().orElseThrow().bad);
      assertEquals(8, m.cell(X + 22.5, Z + 22.5));
   }
}
