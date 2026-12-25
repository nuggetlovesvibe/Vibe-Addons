package com.vibeaddons.features.dungeons.map;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BloodRouteTest {
   @Test
   void shortestWayAroundAGap() {
      // Two rows of cells: the direct way is cut at cell 2.
      Set<Integer> cells = Set.of(0, 1, 3, 4, 11, 12, 13, 14, 15);
      List<Integer> r = BloodRoute.find(cells::contains, 0, 4);
      assertEquals(7, r.size());
      assertEquals(0, r.getFirst());
      assertEquals(4, r.getLast());
   }

   @Test
   void rowEndsDoNotWrap() {
      assertEquals(List.of(), BloodRoute.find(Set.of(10, 11)::contains, 10, 11));
   }
}
