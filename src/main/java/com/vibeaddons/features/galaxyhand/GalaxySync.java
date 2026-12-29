package com.vibeaddons.features.galaxyhand;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.License;
import com.vibeaddons.core.util.SafeEvents;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shares whether your Galaxy is on (held items / whole body) so other Vibe Addons users see it. */
public final class GalaxySync {
   public static final int HAND = 1;
   public static final int BODY = 2;
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final long REFRESH_MS = 60000L;
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;

   /** Overlay-texture rows free for other players' settings (vanilla samples rows 3 and 10 only; row 0 is yours). */
   public static final int[] ROWS = {1, 2, 4, 5, 6, 7};
   private static volatile Map<UUID, Integer> synced = Map.of();
   private static volatile Map<UUID, GalaxySettings> syncedSettings = Map.of();
   /** Entity id -> slot (index into ROWS) for the nearest galaxy players, rebuilt each tick. */
   private static volatile Map<Integer, Integer> slots = Map.of();
   private static volatile GalaxySettings[] slotSettings = new GalaxySettings[ROWS.length];
   private static volatile boolean fetching;
   private static long nextFetch;
   /** Upload once per session, then on every change. */
   private static volatile boolean pending = true;
   /** After a failed upload, try again at this time (0 = no retry pending). */
   private static volatile long retryAt;
   /** Doubles after each failed retry (30 s up to 10 min), reset on success. */
   private static long retryDelay = 30000L;
   private static String lastSent;
   public static volatile String syncStatus = "";

   private GalaxySync() {
   }

   public static void init() {
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null || !License.allowed()) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now >= nextFetch && GalaxySettings.get().showOthers) {
            nextFetch = now + REFRESH_MS;
            fetchAll();
         }
         assignSlots(mc);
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

   public static void share() {
      pending = true;
   }

   /** Your mode as others should see it. */
   private static int own() {
      if (!GalaxyHandFeature.INSTANCE.isEnabled()) {
         return 0;
      }
      return HAND | (GalaxySettings.get().wholeBody ? BODY : 0);
   }

   /** Mode bits for another player (0 if none or hidden). */
   public static int modeOf(int entityId) {
      Minecraft mc = Minecraft.getInstance();
      if (synced.isEmpty() || mc.level == null || mc.player == null || entityId == mc.player.getId()
         || !GalaxySettings.get().showOthers || !License.allowed()) {
         return 0;
      }
      Entity e = mc.level.getEntity(entityId);
      Integer m = e == null ? null : synced.get(e.getUUID());
      return m == null ? 0 : m;
   }

   /** Light tag for another player's galaxy: their own settings slot, or 0 if not drawn. */
   public static int tagFor(int entityId, boolean body, int packedLight) {
      int mode = modeOf(entityId);
      if ((mode & (body ? BODY : HAND)) == 0) {
         return packedLight;
      }
      Integer slot = slots.get(entityId);
      if (slot == null) {
         // Past the slot limit: fall back to your own settings.
         return body ? GalaxyTag.tagBody(packedLight) : GalaxyTag.item(GalaxyTag.tag(packedLight));
      }
      return (packedLight & -16) | (4 + slot * 2 + (body ? 1 : 0));
   }

   /** Settings for each slot this frame (null = unused). */
   public static GalaxySettings[] slotSettings() {
      return slotSettings;
   }

   private static void assignSlots(Minecraft mc) {
      if (synced.isEmpty() || mc.level == null || !GalaxySettings.get().showOthers) {
         slots = Map.of();
         slotSettings = new GalaxySettings[ROWS.length];
         return;
      }
      List<Player> list = new ArrayList<>();
      for (Player p : mc.level.players()) {
         if (p != mc.player && synced.containsKey(p.getUUID())) {
            list.add(p);
         }
      }
      list.sort(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)));
      Map<Integer, Integer> m = new HashMap<>();
      GalaxySettings[] ss = new GalaxySettings[ROWS.length];
      Map<UUID, GalaxySettings> all = syncedSettings;
      for (int i = 0; i < list.size() && i < ROWS.length; i++) {
         Player p = list.get(i);
         GalaxySettings s = all.get(p.getUUID());
         if (s == null) {
            continue;
         }
         m.put(p.getId(), i);
         ss[i] = s;
      }
      slots = m;
      slotSettings = ss;
   }

   /** Your look as a compact array, sent to others. */
   private static JsonArray ownSettings() {
      GalaxySettings s = GalaxySettings.get();
      JsonArray a = new JsonArray();
      a.add(s.style);
      a.add(s.brightness);
      a.add(s.vaporSpeed);
      a.add(s.vaporOpacity);
      // 1 = items look like the hand, otherwise 2 + their colour + 32 * their design. Until 1.34.88 this was the opacity
      // over the original texture, and versions from before that read any number from 1 up as "fully".
      a.add(s.itemOwn ? 2 + s.itemStyle + 32 * s.itemLook : 1);
      a.add(s.starDensity);
      a.add(s.vaporDirection);
      a.add(s.backgroundMode);
      a.add(s.starDrift);
      a.add(s.twinkle ? 1 : 0);
      a.add(s.twinkleBrightness);
      // 0 = off, otherwise outline style + 1. Versions before 1.34.88 read any other number as "on".
      a.add(s.outline ? s.lineStyle + 1 : 0);
      a.add(s.bodyOutline ? 1 : 0);
      a.add(s.outlineBrightness);
      a.add(s.look);
      a.add(s.transparency);
      return a;
   }

   private static GalaxySettings parseSettings(JsonArray a) {
      GalaxySettings s = new GalaxySettings();
      s.style = a.get(0).getAsInt();
      s.brightness = a.get(1).getAsFloat();
      s.vaporSpeed = a.get(2).getAsFloat();
      s.vaporOpacity = a.get(3).getAsFloat();
      int item = Math.round(a.get(4).getAsFloat()) - 2;
      if (item >= 0) {
         s.itemOwn = true;
         s.itemStyle = item % 32;
         s.itemLook = item / 32;
      }
      s.starDensity = a.get(5).getAsFloat();
      s.vaporDirection = a.get(6).getAsInt();
      s.backgroundMode = a.get(7).getAsInt();
      s.starDrift = a.get(8).getAsInt();
      s.twinkle = a.get(9).getAsInt() != 0;
      s.twinkleBrightness = a.get(10).getAsFloat();
      int outline = a.get(11).getAsInt();
      s.outline = outline != 0;
      s.lineStyle = Math.max(0, outline - 1);
      s.bodyOutline = a.get(12).getAsInt() != 0;
      if (a.size() > 13) {
         s.outlineBrightness = a.get(13).getAsFloat();
      }
      if (a.size() > 14) {
         s.look = a.get(14).getAsInt();
      }
      s.transparency = a.size() > 15 ? a.get(15).getAsFloat() : 0.0F;
      s.clamp();
      return s;
   }

   /** True when someone else's galaxy may be drawn, so the shader data must stay updated. */
   public static boolean anyOthers() {
      return !synced.isEmpty() && GalaxySettings.get().showOthers;
   }

   private static void fetchAll() {
      if (fetching) {
         return;
      }
      fetching = true;
      HttpRequest req = HttpRequest.newBuilder(com.vibeaddons.core.Api.uri("/v1/galaxy")).timeout(Duration.ofSeconds(10)).GET().build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         fetching = false;
         if (err != null || res.statusCode() != 200) {
            LOG.warn("Galaxy sync: fetch failed ({})", err != null ? err.toString() : res.statusCode());
            return;
         }
         try {
            Map<UUID, Integer> map = new HashMap<>();
            JsonObject all = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("galaxy");
            if (all != null) {
               for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                  try {
                     int m = e.getValue().getAsInt() & 3;
                     if (m != 0) {
                        map.put(UUID.fromString(e.getKey()), m);
                     }
                  } catch (Exception ignored) {
                  }
               }
            }
            Map<UUID, GalaxySettings> sets = new HashMap<>();
            JsonObject allSets = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("settings");
            if (allSets != null) {
               for (Map.Entry<String, JsonElement> e : allSets.entrySet()) {
                  try {
                     sets.put(UUID.fromString(e.getKey()), parseSettings(e.getValue().getAsJsonArray()));
                  } catch (Exception ignored) {
                  }
               }
            }
            syncedSettings = sets;
            synced = map;
         } catch (Exception e) {
            LOG.warn("Galaxy sync: bad response", e);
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
      if (mc.player == null || !License.canSync()) {
         syncStatus = "Not synced (no license key)";
         return;
      }
      int mode = own();
      JsonArray settings = ownSettings();
      String sig = mode + ":" + settings;
      if (sig.equals(lastSent)) {
         return;
      }
      syncStatus = "Syncing...";
      JsonObject body = new JsonObject();
      body.addProperty("key", key);
      body.addProperty("uuid", mc.player.getUUID().toString());
      body.addProperty("mode", mode);
      body.add("settings", settings);
      HttpRequest req = HttpRequest.newBuilder(com.vibeaddons.core.Api.uri("/v1/galaxy")).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         if (err != null) {
            syncStatus = "Sync failed (offline)";
            scheduleRetry();
            return;
         }
         String error = "";
         try {
            JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
            if (o.has("error")) {
               error = o.get("error").getAsString().replace('_', ' ');
            }
         } catch (Exception e) {
            error = "HTTP " + res.statusCode();
         }
         if (res.statusCode() == 200 && error.isEmpty()) {
            lastSent = sig;
            retryDelay = 30000L;
            syncStatus = mode == 0 ? "Off for everyone" : "Synced, others see it within a minute";
         } else {
            syncStatus = "Sync failed: " + error;
            if (res.statusCode() >= 500) {
               scheduleRetry();
            }
         }
      });
   }
}
