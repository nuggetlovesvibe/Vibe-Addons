package com.vibeaddons.features.raredrops;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class RareDropsTest {
   private static void drop(String line, int tier, int amount, String name) {
      assertEquals(new RareDrops.Drop(tier, amount, name), RareDrops.parse(line), line);
   }

   @Test
   void readsDropLines() {
      drop("§6§lRARE DROP! §r§5Beating Heart §r§b(+120% §r§b✯ Magic Find§r§b)", 0, 1, "Beating Heart");
      drop("RARE DROP! Beating Heart", 0, 1, "Beating Heart");
      drop("RARE DROP! You dug out a Griffin Feather!", 0, 1, "Griffin Feather");
      drop("VERY RARE DROP!  (3x Revenant Viscera) (+80 ✯ Magic Find!)", 1, 3, "Revenant Viscera");
      drop("CRAZY RARE DROP!  (Scythe Blade) (+245% ✯ Magic Find!)", 2, 1, "Scythe Blade");
      drop("INSANE DROP!  (Warden Heart) (+245% ✯ Magic Find!)", 3, 1, "Warden Heart");
      drop("PET DROP! Baby Yeti (+194 ✯ Magic Find)", 0, 1, "Baby Yeti");
      drop("RARE DROP! Enchanted Rotten Flesh x2 (+50% ✯ Magic Find)", 0, 2, "Enchanted Rotten Flesh");
   }

   @Test
   void ignoresOtherLines() {
      assertNull(RareDrops.parse("Party > Bob: RARE DROP! Beating Heart"));
      assertNull(RareDrops.parse("RARE REWARD! Necron's Handle"));
      assertNull(RareDrops.parse("RARE DROP!"));
   }
}
