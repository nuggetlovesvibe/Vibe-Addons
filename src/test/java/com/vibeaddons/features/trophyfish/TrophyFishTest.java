package com.vibeaddons.features.trophyfish;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.regex.Matcher;
import org.junit.jupiter.api.Test;

class TrophyFishTest {
   @Test
   void readsCatchMessages() {
      Matcher m = TrophyCounts.CATCH.matcher("\uE02A TROPHY FISH! You caught Steaming-Hot Flounder BRONZE!");
      assertTrue(m.find());
      assertEquals(Fish.STEAMING_HOT_FLOUNDER, Fish.byName(m.group(1)));
      assertEquals("BRONZE", m.group(2));
      m = TrophyCounts.CATCH.matcher("TROPHY FISH! You caught a Obfuscated-2 DIAMOND.");
      assertTrue(m.find());
      assertEquals(Fish.OBFUSCATED_FISH_2, Fish.byName(m.group(1)));
   }

   @Test
   void readsOdgersMenu() {
      TrophyCounts.Profile p = new TrophyCounts.Profile();
      p.set(Fish.LAVA_HORSE, 3, 7);
      assertTrue(TrophyCounts.odger(p, "Lavahorse", List.of("Discovered", "Diamond ✖", " Gold ✔ (1)", "Silver ✔ (12)", "Bronze ✔ (1,204)")));
      assertArrayEquals(new int[]{1204, 12, 1, 0}, p.of(Fish.LAVA_HORSE));
      assertFalse(TrophyCounts.odger(p, "Close", List.of("Gold ✔ (1)")));
   }

   @Test
   void mergesApiCounts() {
      TrophyCounts.Data d = new TrophyCounts.Data();
      TrophyCounts.Profile kiwi = new TrophyCounts.Profile();
      kiwi.set(Fish.GUSHER, 0, 9); // caught since Hypixel last updated
      d.profiles.put("me/Kiwi", kiwi);
      TrophyCounts.merge(d, JsonParser.parseString("{\"profiles\":["
         + "{\"cute_name\":\"Kiwi\",\"selected\":true,\"members\":{\"aa\":{\"trophy_fish\":{\"rewards\":[1],\"gusher\":8,\"gusher_bronze\":8,\"gusher_gold\":2}}}},"
         + "{\"cute_name\":\"Mango\",\"selected\":false,\"members\":{\"aa\":{},\"bb\":{\"trophy_fish\":{\"gusher_bronze\":50}}}}]}").getAsJsonObject(), "me", "aa", 5);
      assertArrayEquals(new int[]{9, 0, 2, 0}, kiwi.of(Fish.GUSHER));
      assertEquals(1, kiwi.species(2));
      assertEquals(5, kiwi.synced);
      assertEquals(0, d.profiles.get("me/Mango").total(Fish.GUSHER));
      assertEquals("Kiwi", d.last.get("me"));
   }
}
