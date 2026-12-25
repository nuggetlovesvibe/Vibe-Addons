package com.vibeaddons.features.hats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.features.catcosmetics.CatSync;
import org.junit.jupiter.api.Test;

class HatsTest {
   @Test
   void flagsRoundTripWithoutTouchingOtherCosmetics() {
      for (int h = 0; h < HatModels.NAMES.length; h++) {
         assertTrue(HatModels.get(h).length > 0, HatModels.NAMES[h]);
         for (int c = 0; c < Hats.COLORS.length; c++) {
            int f = Hats.pack(h, c);
            assertEquals(0, f & (CosmeticFlags.KIPPY_HAT | ~(CatSync.EARS - 1)), "bits 1-9 only");
            int look = Hats.unpack(f | CosmeticFlags.KIPPY_HAT | CatSync.EARS | CatSync.TAIL);
            assertEquals(h, look >> 24);
            if (c == 0) {
               assertEquals(HatModels.defaultColor(h), look & 0xFFFFFF);
            }
         }
      }
      assertEquals(-1, Hats.unpack(CosmeticFlags.KIPPY_HAT | CatSync.EARS));
      assertEquals(-1, Hats.unpack(31 << 1), "a hat from a newer version");
   }
}
