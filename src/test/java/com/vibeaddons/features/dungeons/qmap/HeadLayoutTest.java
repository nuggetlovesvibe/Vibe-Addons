package com.vibeaddons.features.dungeons.qmap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeadLayoutTest {
   @Test
   void stackedHeadsEndUpApart() {
      List<float[]> p = List.of(new float[]{50, 50}, new float[]{50, 50}, new float[]{52, 51}, new float[]{49, 50});
      HeadLayout.spread(p, 10);
      for (int i = 0; i < p.size(); i++) {
         assertTrue(Math.hypot(p.get(i)[0] - 50, p.get(i)[1] - 50) < 16, "stays close to the real spot");
         for (int j = i + 1; j < p.size(); j++) {
            assertTrue(Math.hypot(p.get(i)[0] - p.get(j)[0], p.get(i)[1] - p.get(j)[1]) > 9, i + " and " + j);
         }
      }
   }

   @Test
   void headsWithRoomStayPut() {
      List<float[]> p = List.of(new float[]{10, 10}, new float[]{30, 10});
      HeadLayout.spread(p, 10);
      assertArrayEquals(new float[]{10, 10}, p.get(0));
      assertArrayEquals(new float[]{30, 10}, p.get(1));
   }

   @Test
   void namesFindAFreeSpot() {
      List<float[]> taken = new ArrayList<>();
      assertEquals(55, HeadLayout.nameTop(taken, 50, 50, 5, 20, 4));
      taken.add(new float[]{40, 55, 60, 59});
      assertEquals(41, HeadLayout.nameTop(taken, 50, 50, 5, 20, 4));
      taken.add(new float[]{40, 41, 60, 45});
      assertEquals(59, HeadLayout.nameTop(taken, 50, 50, 5, 20, 4));
   }
}
