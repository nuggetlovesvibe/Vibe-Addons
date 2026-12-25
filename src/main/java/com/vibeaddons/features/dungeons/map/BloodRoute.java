package com.vibeaddons.features.dungeons.map;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntPredicate;

/** Shortest way from the entrance to the blood room over the 11x11 dungeon grid (rooms and doors share the grid). */
public final class BloodRoute {
   private BloodRoute() {
   }

   /** Grid cells from the entrance to blood, or empty while either isn't known or they aren't connected yet. */
   public static List<Integer> current() {
      int from = -1;
      int to = -1;
      for (int i = 0; i < DungeonScan.GRID.length; i++) {
         DungeonScan.Tile t = DungeonScan.GRID[i];
         if (t == null || t.door || t.data == null) {
            continue;
         }
         if (t.data.type() == RoomDb.Type.ENTRANCE) {
            from = i;
         } else if (t.data.type() == RoomDb.Type.BLOOD) {
            to = i;
         }
      }
      return from < 0 || to < 0 ? List.of() : find(i -> DungeonScan.GRID[i] != null, from, to);
   }

   /** Breadth-first search over the cells that exist. */
   static List<Integer> find(IntPredicate exists, int from, int to) {
      int[] prev = new int[121];
      java.util.Arrays.fill(prev, -1);
      ArrayDeque<Integer> q = new ArrayDeque<>();
      prev[from] = from;
      q.add(from);
      while (!q.isEmpty() && prev[to] < 0) {
         int c = q.poll();
         int x = c % 11;
         int z = c / 11;
         int[] next = {x < 10 ? c + 1 : -1, x > 0 ? c - 1 : -1, z < 10 ? c + 11 : -1, z > 0 ? c - 11 : -1};
         for (int n : next) {
            if (n >= 0 && prev[n] < 0 && exists.test(n)) {
               prev[n] = c;
               q.add(n);
            }
         }
      }
      if (prev[to] < 0) {
         return List.of();
      }
      List<Integer> out = new ArrayList<>();
      for (int c = to; c != from; c = prev[c]) {
         out.add(c);
      }
      out.add(from);
      Collections.reverse(out);
      return out;
   }
}
