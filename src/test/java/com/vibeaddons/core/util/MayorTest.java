package com.vibeaddons.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MayorTest {
   @Test
   void readsMayorAndMinisterButNotTheRunningElection() {
      String json = "{\"mayor\":{\"name\":\"Paul\",\"perks\":[{\"name\":\"Marauder\"},{\"name\":\"EZPZ\"}],"
         + "\"minister\":{\"name\":\"Diana\",\"perk\":{\"name\":\"Mythological Ritual\"}}},"
         + "\"current\":{\"candidates\":[{\"name\":\"Cole\",\"perks\":[{\"name\":\"Mining XP Buff\"}]}]}}";
      assertEquals(Set.of("Marauder", "EZPZ", "Mythological Ritual"), Mayor.parse(JsonParser.parseString(json).getAsJsonObject()));
      assertEquals(Set.of(), Mayor.parse(JsonParser.parseString("{\"success\":true}").getAsJsonObject()));
   }
}
