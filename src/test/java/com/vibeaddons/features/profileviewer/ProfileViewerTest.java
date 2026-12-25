package com.vibeaddons.features.profileviewer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class ProfileViewerTest {
   private static PvData data(String json) {
      return PvData.parse(JsonParser.parseString(json).getAsJsonObject(), "Steve", "aa");
   }

   @Test
   void readsHypixelProfiles() {
      PvData d = data("{\"profiles\":["
         + "{\"profile_id\":\"1\",\"cute_name\":\"Kiwi\",\"selected\":false,\"game_mode\":\"ironman\",\"members\":{\"aa\":{\"x\":3}}},"
         + "{\"profile_id\":\"2\",\"cute_name\":\"Mango\",\"selected\":true,\"banking\":{\"balance\":12.5},\"members\":{\"aa\":{\"x\":{\"y\":1}},\"bb\":{}}},"
         + "{\"cute_name\":\"Pear\",\"selected\":false,\"members\":{\"bb\":{}}}]}");
      assertEquals(2, d.profiles().size());
      PvProfile kiwi = d.profiles().get(0), mango = d.profiles().get(1);
      assertEquals("ironman", kiwi.mode);
      assertEquals(-1, kiwi.bank);
      assertEquals("normal", mango.mode);
      assertEquals(2, mango.members);
      assertEquals(12.5, mango.bank);
      assertEquals(1, mango.num("x.y"));
      assertEquals(0, mango.num("x.y.z"));
      assertEquals(0, mango.num("missing.path"));
      assertEquals(1, d.index(""));
      assertEquals(0, d.index("1"));
   }

   @Test
   void noProfiles() {
      assertTrue(data("{\"success\":true,\"profiles\":null}").profiles().isEmpty());
   }

   @Test
   void gardenLevels() {
      assertEquals(15, PvLevels.level(60120, PvLevels.GARDEN, PvLevels.GARDEN.length, 0));
      assertEquals(1, (int) PvLevels.level(69, PvLevels.GARDEN, PvLevels.GARDEN.length, 0));
   }

   @Test
   void slayerLevels() {
      assertEquals(9, PvLevels.slayerLevel("zombie", 1_000_000));
      assertEquals(5, PvLevels.slayerLevel("vampire", 2400));
      assertEquals(0, PvLevels.slayerLevel("wolf", 9));
   }
}
