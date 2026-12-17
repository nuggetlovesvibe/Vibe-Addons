package com.vibeaddons.features.playerscale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.License;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Stretches or shrinks player models on each axis and can spin them. Synced so every Vibe Addons user sees it. */
public final class PlayerScale extends Feature {
   public static final PlayerScale INSTANCE = new PlayerScale();
   public static final float MIN = 0.1F;
   public static final float MAX = 3.0F;
   public static final float MAX_SPIN = 720.0F;
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final long REFRESH_MS = 60000L;
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;

   /** One player's look: x, y, z multipliers and spin in degrees per second (0 = none). */
   public record Look(float x, float y, float z, float spin) {
      static final Look NONE = new Look(1.0F, 1.0F, 1.0F, 0.0F);

      boolean isDefault() {
         return this.x == 1.0F && this.y == 1.0F && this.z == 1.0F && this.spin == 0.0F;
      }

      Look clamp() {
         return new Look(c(this.x), c(this.y), c(this.z), Math.max(-MAX_SPIN, Math.min(MAX_SPIN, this.spin)));
      }

      private static float c(float v) {
         return Float.isFinite(v) ? Math.max(MIN, Math.min(MAX, v)) : 1.0F;
      }
   }

   private volatile Map<UUID, Look> synced = Map.of();
   private volatile boolean fetching;
   private long nextFetch;
   /** Upload waiting for a player/key (e.g. settings changed from the title screen). */
   private volatile boolean pending = true;
   private volatile long retryAt;
   /** Doubles after each failed retry (30 s up to 10 min), reset on success. */
   private long retryDelay = 30000L;
   private Look lastSent;
   private boolean failed;
   /** Shown on the settings screen. */
   public volatile String syncStatus = "";

   private PlayerScale() {
      super("playerscale", "Player Scale", "Make your player wider, taller, deeper or smaller on each axis, and spin. Other Vibe Addons users see it too.", Category.VISUAL, false);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null || !License.allowed()) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now >= this.nextFetch && PlayerScaleConfig.get().showOthers) {
            this.nextFetch = now + REFRESH_MS;
            this.fetchAll();
         }
         if (this.retryAt != 0L && now >= this.retryAt) {
            this.retryAt = 0L;
            this.pending = true;
         }
         if (this.pending) {
            this.pending = false;
            this.upload();
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.share();
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new PlayerScaleScreen(parent);
   }

   @Override
   public String icon() {
      return "⇕";
   }

   @Override
   public int iconColor() {
      return 0xFF8CE0FF;
   }

   /** Your look as others should see it (NONE when the module is off). */
   private Look own() {
      if (!this.isEnabled()) {
         return Look.NONE;
      }
      PlayerScaleConfig c = PlayerScaleConfig.get();
      return new Look(c.x, c.y, c.z, c.spin ? c.spinSpeed : 0.0F).clamp();
   }

   private Look lookFor(AvatarRenderState s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null || !License.allowed()) {
         return null;
      }
      if (s.id == mc.player.getId()) {
         Look l = this.own();
         return l.isDefault() ? null : l;
      }
      if (!PlayerScaleConfig.get().showOthers) {
         return null;
      }
      Entity e = mc.level.getEntity(s.id);
      return e == null ? null : this.synced.get(e.getUUID());
   }

   /** Called from the living entity renderer right after the model's own scale, with the origin at the feet. */
   public void apply(AvatarRenderState s, PoseStack pose) {
      if (this.failed) {
         return;
      }
      try {
         Look l = this.lookFor(s);
         if (l == null) {
            return;
         }
         if (l.spin != 0.0F) {
            float deg = (float)((System.currentTimeMillis() % 3600000L) * (double)l.spin / 1000.0 % 360.0);
            pose.mulPose(Axis.YP.rotationDegrees(deg));
         }
         pose.scale(l.x, l.y, l.z);
      } catch (Throwable t) {
         this.failed = true;
         LOG.error("Player Scale disabled after error", t);
      }
   }

   // ---------- sync ----------

   private void fetchAll() {
      if (this.fetching) {
         return;
      }
      this.fetching = true;
      HttpRequest req = HttpRequest.newBuilder(com.vibeaddons.core.Api.uri("/v1/scales")).timeout(Duration.ofSeconds(10)).GET().build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         this.fetching = false;
         if (err != null || res.statusCode() != 200) {
            LOG.warn("Player Scale: fetch failed ({})", err != null ? err.toString() : res.statusCode());
            return;
         }
         try {
            Map<UUID, Look> map = new HashMap<>();
            JsonObject all = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("scales");
            if (all != null) {
               for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                  try {
                     JsonArray a = e.getValue().getAsJsonArray();
                     Look l = new Look(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()).clamp();
                     if (!l.isDefault()) {
                        map.put(UUID.fromString(e.getKey()), l);
                     }
                  } catch (Exception ignored) {
                  }
               }
            }
            this.synced = map;
         } catch (Exception e) {
            LOG.warn("Player Scale: bad response", e);
         }
      });
   }

   /** Uploads your current look (or clears it when off) on the next tick in a world. */
   public void share() {
      this.pending = true;
   }


   private void scheduleRetry() {
      this.retryAt = System.currentTimeMillis() + this.retryDelay;
      this.retryDelay = Math.min(this.retryDelay * 2L, 600000L);
   }
   private void upload() {
      Minecraft mc = Minecraft.getInstance();
      String key = License.key();
      if (mc.player == null || !License.canSync()) {
         this.syncStatus = "Not synced (no license key)";
         return;
      }
      Look l = this.own();
      if (l.equals(this.lastSent)) {
         return;
      }
      this.syncStatus = "Syncing...";
      JsonObject body = new JsonObject();
      body.addProperty("key", key);
      body.addProperty("uuid", mc.player.getUUID().toString());
      body.addProperty("x", l.x);
      body.addProperty("y", l.y);
      body.addProperty("z", l.z);
      body.addProperty("spin", l.spin);
      HttpRequest req = HttpRequest.newBuilder(com.vibeaddons.core.Api.uri("/v1/scale")).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         if (err != null) {
            this.syncStatus = "Sync failed (offline)";
            this.scheduleRetry();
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
            this.lastSent = l;
            this.retryDelay = 30000L;
            this.syncStatus = l.isDefault() ? "Normal size for everyone" : "Synced, others see it within a minute";
         } else {
            this.syncStatus = "Sync failed: " + error;
            if (res.statusCode() >= 500) {
               this.scheduleRetry();
            }
         }
      });
   }
}
