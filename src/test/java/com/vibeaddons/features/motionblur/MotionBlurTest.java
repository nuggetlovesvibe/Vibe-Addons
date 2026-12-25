package com.vibeaddons.features.motionblur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MotionBlurTest {
   @Test
   void sameTrailAtAnyFps() {
      double at60 = MotionBlur.keep(35, 1 / 60.0);
      assertEquals(0.21, at60, 0.001);
      assertEquals(at60, Math.pow(MotionBlur.keep(35, 1 / 120.0), 2), 0.001);
      assertTrue(MotionBlur.keep(100, 1 / 1000.0) <= 0.85F);
   }
}
