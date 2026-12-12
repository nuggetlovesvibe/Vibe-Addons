package com.vibeaddons.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.features.kippyhat.KippyHatFeature;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** On/off cosmetics shared with every Vibe Addons user, one bit each (synced via /v1/flags). */
public final class CosmeticFlags {
   public static final int KIPPY_HAT = 1;
   /** Body Shape on; its two 0-15 sizes ride in bits 2-5 (chest) and 6-9 (hips). */
   public static final int BODY_SHAPE = 2;
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final String API = "https://api.vibeaddons.workers.dev/v1/flags";
   private static final long REFRESH_MS = 60000L;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

   private static volatile Map<UUID, Integer> synced = Map.of();
   private static volatile boolean fetching;
   private static long nextFetch;
   private static volatile boolean pending = true;
   /** After a failed upload, try again at this time (0 = no retry pending). */
   private static volatile long retryAt;
   /** Doubles after each failed retry (30 s up to 10 min), reset on success. */
   private static long retryDelay = 30000L;
   private static Integer lastSent;

   private CosmeticFlags() {
   }

   private static boolean inited;

   public static void init() {
      if (inited) {
         return;
      }
      inited = true;
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null || !License.allowed()) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now >= nextFetch) {
            nextFetch = now + REFRESH_MS;
            fetchAll();
         }
         if (retryAt != 0L && now >= retryAt) {
            retryAt = 0L;
            pending = true;
         }
         if (pending) {
            pending = false;
            upload();
         }
      });
   }

   /** Call when a synced cosmetic is toggled. */
   public static void share() {
      pending = true;
   }

   private static int own() {
      return (KippyHatFeature.INSTANCE.isEnabled() ? KIPPY_HAT : 0) | com.vibeaddons.features.bodyshape.BodyShape.INSTANCE.flags();
   }

   /** Whether another player (by entity id) has this cosmetic on. */
   public static boolean has(int entityId, int flag) {
      return (of(entityId) & flag) != 0;
   }

   /** Another player's raw flags (0 = none). */
   public static int of(int entityId) {
      Minecraft mc = Minecraft.getInstance();
      if (synced.isEmpty() || mc.level == null || !License.allowed()) {
         return 0;
      }
      Entity e = mc.level.getEntity(entityId);
      Integer f = e == null ? null : synced.get(e.getUUID());
      return f == null ? 0 : f;
   }

   private static void fetchAll() {
      if (fetching) {
         return;
      }
      fetching = true;
      HttpRequest req = HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(10)).GET().build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         fetching = false;
         if (err != null || res.statusCode() != 200) {
            LOG.warn("Cosmetic sync: fetch failed ({})", err != null ? err.toString() : res.statusCode());
            return;
         }
         try {
            Map<UUID, Integer> map = new HashMap<>();
            JsonObject all = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("flags");
            if (all != null) {
               for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                  try {
                     int f = e.getValue().getAsInt();
                     if (f != 0) {
                        map.put(UUID.fromString(e.getKey()), f);
                     }
                  } catch (Exception ignored) {
                  }
               }
            }
            synced = map;
         } catch (Exception e) {
            LOG.warn("Cosmetic sync: bad response", e);
         }
      });
   }


   private static void scheduleRetry() {
      retryAt = System.currentTimeMillis() + retryDelay;
      retryDelay = Math.min(retryDelay * 2L, 600000L);
   }
   private static void upload() {
      Minecraft mc = Minecraft.getInstance();
      String key = License.key();
      int flags = own();
      if (mc.player == null || key.isEmpty() || (lastSent != null && lastSent == flags)) {
         return;
      }
      JsonObject body = new JsonObject();
      body.addProperty("key", key);
      body.addProperty("uuid", mc.player.getUUID().toString());
      body.addProperty("flags", flags);
      HttpRequest req = HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         if (err == null && res.statusCode() == 200) {
            lastSent = flags;
            retryDelay = 30000L;
         } else {
            LOG.warn("Cosmetic sync: upload failed ({})", err != null ? err.toString() : res.statusCode());
            if (err != null || res.statusCode() >= 500) {
               scheduleRetry();
            }
         }
      });
   }
}
