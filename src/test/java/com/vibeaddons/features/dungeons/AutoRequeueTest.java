package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AutoRequeueTest {
   @Test
   void instanceNames() {
      assertEquals("CATACOMBS_ENTRANCE", AutoRequeue.instance(0, false));
      assertEquals("CATACOMBS_FLOOR_SEVEN", AutoRequeue.instance(7, false));
      assertEquals("MASTER_CATACOMBS_FLOOR_THREE", AutoRequeue.instance(3, true));
   }
}
