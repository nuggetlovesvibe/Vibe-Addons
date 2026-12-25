package com.vibeaddons.features.profileviewer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class ProfileViewerTest {
   private static JsonArray profiles(String json) {
      return ProfileViewer.viewerData(JsonParser.parseString(json).getAsJsonObject(), "Steve", "aa").getAsJsonArray("profiles");
   }

   @Test
   void readsHypixelProfiles() {
      JsonArray a = profiles("{\"profiles\":["
         + "{\"cute_name\":\"Mango\",\"selected\":true,\"banking\":{\"balance\":12.5},\"members\":{\"aa\":{\"x\":1},\"bb\":{\"x\":2}}},"
         + "{\"cute_name\":\"Kiwi\",\"selected\":false,\"game_mode\":\"ironman\",\"members\":{\"aa\":{\"x\":3}}},"
         + "{\"cute_name\":\"Pear\",\"selected\":false,\"members\":{\"bb\":{}}}]}");
      assertEquals(2, a.size());
      JsonObject mango = a.get(0).getAsJsonObject(), kiwi = a.get(1).getAsJsonObject();
      assertTrue(mango.get("selected").getAsBoolean());
      assertEquals("normal", mango.get("mode").getAsString());
      assertEquals(2, mango.get("members").getAsInt());
      assertEquals(12.5, mango.get("bank").getAsDouble());
      assertEquals(1, mango.getAsJsonObject("member").get("x").getAsInt());
      assertEquals("ironman", kiwi.get("mode").getAsString());
      assertTrue(kiwi.get("bank").isJsonNull());
   }

   @Test
   void noProfiles() {
      assertTrue(profiles("{\"success\":true,\"profiles\":null}").isEmpty());
   }
}
