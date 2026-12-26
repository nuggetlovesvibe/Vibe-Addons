package com.vibeaddons.core.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/** The perks the current mayor and minister have active, from Hypixel's public election API (no key needed). */
public final class Mayor {
   private static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
   private static final long FRESH_MS = 10 * 60_000L;
   private static final long RETRY_MS = 60_000L;
   private static volatile Set<String> perks = Set.of();
   private static volatile boolean known;
   private static volatile long nextFetch;

   private Mayor() {
   }

   /** Whether a perk like "EZPZ" is active. Refreshes in the background, so the first call can still say no. */
   public static boolean hasPerk(String name) {
      refresh();
      return perks.contains(name);
   }

   /** False until the API has answered once. */
   public static boolean known() {
      return known;
   }

   private static void refresh() {
      long now = System.currentTimeMillis();
      if (now < nextFetch) {
         return;
      }
      nextFetch = now + RETRY_MS;
      HttpRequest req = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).header("User-Agent", "Vibe Addons").GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenAccept(r -> {
         try {
            if (r.statusCode() == 200) {
               perks = parse(JsonParser.parseString(r.body()).getAsJsonObject());
               known = true;
               nextFetch = System.currentTimeMillis() + FRESH_MS;
            }
         } catch (RuntimeException ignored) {
            // keep the last answer, the next call after RETRY_MS tries again
         }
      });
   }

   /** Only "mayor" counts: "current" in the same answer is the election still being voted on. */
   static Set<String> parse(JsonObject root) {
      Set<String> out = new HashSet<>();
      JsonObject mayor = root.getAsJsonObject("mayor");
      if (mayor == null) {
         return out;
      }
      JsonArray list = mayor.getAsJsonArray("perks");
      if (list != null) {
         for (JsonElement e : list) {
            out.add(e.getAsJsonObject().get("name").getAsString());
         }
      }
      JsonObject minister = mayor.getAsJsonObject("minister");
      if (minister != null && minister.has("perk")) {
         out.add(minister.getAsJsonObject("perk").get("name").getAsString());
      }
      return out;
   }
}
