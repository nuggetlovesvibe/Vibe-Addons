package com.vibeaddons.features.cape;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.License;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Custom cape from any image or GIF link, synced so every Vibe Addons user sees it. */
public final class CapeFeature extends Feature {
   public static final CapeFeature INSTANCE = new CapeFeature();
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final String API = "https://api.vibeaddons.workers.dev/v1/";
   private static final long REFRESH_MS = 300000L;
   private static final long UNUSED_MS = 120000L;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

   private final Map<String, CapeImage> images = new ConcurrentHashMap<>();
   /** Another player's synced link, split once: viewFor() runs for every player every frame (URI parse + crop parse). */
   private final Map<String, SharedLink> links = new ConcurrentHashMap<>();

   /** {@code base} is null when the link is not on an allowed host. */
   private record SharedLink(String base, CapeCrop crop) {
   }
   private volatile Map<UUID, String> synced = Map.of();
   private volatile boolean fetching;
   private long nextFetch;
   private long nextSweep;
   /** Shown on the settings screen. */
   public volatile String syncStatus = "";

   private CapeFeature() {
      super("cape", "Cape", "Wear any image or GIF (Discord, Giphy, Tenor, Imgur...) as a cape. Other Vibe Addons users see it too.", Category.COSMETICS, true);
   }

   @Override
   public void init() {
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
         if (renderer instanceof AvatarRenderer r) {
            helper.register(new CapeLayer(r));
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled()) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now >= this.nextFetch && CapeConfig.get().showOthers) {
            this.nextFetch = now + REFRESH_MS;
            this.fetchAll();
         }
         if (now >= this.nextSweep) {
            this.nextSweep = now + 30000L;
            this.sweep(now);
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         this.nextFetch = 0L;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CapeScreen(parent);
   }

   @Override
   public String icon() {
      return "⚑";
   }

   @Override
   public int iconColor() {
      return 0xFFB98CFF;
   }

   // ---------- lookups used by the layer ----------

   /** A player's cape image plus the part of it to show (null crop = default). */
   public record View(CapeImage img, CapeCrop crop) {
      /** {u0, u1, v0, v1} for the cape face. */
      public float[] uv() {
         int w = this.img.width;
         int h = this.img.height;
         CapeCrop c = this.crop == null ? CapeCrop.fill(w, h) : this.crop.clamp(w, h);
         return c.uv(w, h);
      }
   }

   /** The cape to draw on this player, or null. */
   public View viewFor(AvatarRenderState s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         return null;
      }
      if (s.id == mc.player.getId()) {
         CapeImage img = this.own();
         return img == null ? null : new View(img, CapeConfig.get().crop());
      }
      if (!CapeConfig.get().showOthers) {
         return null;
      }
      Entity e = mc.level.getEntity(s.id);
      String url = e == null ? null : this.synced.get(e.getUUID());
      if (url == null) {
         return null;
      }
      SharedLink link = this.links.get(url);
      if (link == null) {
         String base = CapeCrop.base(url);
         link = new SharedLink(CapeLoader.sharedHost(base) ? base : null, CapeCrop.parse(url));
         if (this.links.size() > 256) {
            this.links.clear();
         }
         this.links.put(url, link);
      }
      return link.base != null ? new View(this.image(link.base), link.crop) : null;
   }

   /** True when a Vibe cape is ready to draw on this player, so the vanilla cape should be hidden. */
   public boolean hasCape(AvatarRenderState s) {
      try {
         if (s.isInvisible || !this.isEnabled()) {
            return false;
         }
         View v = this.viewFor(s);
         return v != null && v.img().state == CapeImage.State.READY && v.img().frames() > 0;
      } catch (Throwable t) {
         return false;
      }
   }

   public CapeImage own() {
      String url = CapeConfig.get().url;
      return url.isEmpty() ? null : this.image(url);
   }

   private CapeImage image(String url) {
      return this.images.computeIfAbsent(url, u -> {
         CapeImage img = new CapeImage();
         CapeLoader.load(u, img);
         return img;
      });
   }

   /** Frees textures nobody has drawn for a while. */
   private void sweep(long now) {
      String mine = CapeConfig.get().url;
      this.images.entrySet().removeIf(e -> {
         CapeImage img = e.getValue();
         boolean stale = !e.getKey().equals(mine) && now - img.lastUsed > UNUSED_MS && img.state != CapeImage.State.LOADING;
         if (stale) {
            CapeLoader.release(img);
         }
         return stale;
      });
   }

   /** Drops a failed image so the next frame tries again. */
   public void retry(String url) {
      CapeImage img = this.images.remove(url);
      if (img != null) {
         CapeLoader.release(img);
      }
   }

   // ---------- sync ----------

   private void fetchAll() {
      if (this.fetching) {
         return;
      }
      this.fetching = true;
      HttpRequest req = HttpRequest.newBuilder(URI.create(API + "capes")).timeout(Duration.ofSeconds(10)).GET().build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         this.fetching = false;
         if (err != null || res.statusCode() != 200) {
            LOG.warn("Capes: fetch failed ({})", err != null ? err.toString() : res.statusCode());
            return;
         }
         try {
            Map<UUID, String> map = new HashMap<>();
            JsonObject capes = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("capes");
            if (capes != null) {
               for (Map.Entry<String, JsonElement> e : capes.entrySet()) {
                  try {
                     map.put(UUID.fromString(e.getKey()), e.getValue().getAsString());
                  } catch (Exception ignored) {
                  }
               }
            }
            this.synced = map;
         } catch (Exception e) {
            LOG.warn("Capes: bad response", e);
         }
      });
   }

   /**
    * Sets (or clears, with "") your cape: resolves page links, loads it locally, then uploads it so others see it.
    * Messages go to chat.
    */
   public void setCape(String raw) {
      String input = raw == null ? "" : raw.trim();
      if (input.isEmpty() || input.equalsIgnoreCase("off") || input.equalsIgnoreCase("none")) {
         this.apply("");
         say("§7Cape removed.");
         this.upload("");
         return;
      }
      say("§7Loading cape...");
      CompletableFuture.supplyAsync(() -> {
         try {
            return CapeLoader.resolve(input);
         } catch (Exception e) {
            throw new RuntimeException(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
         }
      }).whenComplete((url, err) -> Minecraft.getInstance().execute(() -> {
         if (err != null) {
            Throwable c = err.getCause() != null ? err.getCause() : err;
            say("§cCouldn't use that link: " + c.getMessage());
            return;
         }
         this.apply(url);
         say("§aCape set! §7Press F5 to see it.");
         if (CapeLoader.sharedHost(url)) {
            this.upload(url);
         } else {
            this.syncStatus = "Only you (site not shared)";
            say("§eOnly you will see this one. §7Other players only load capes from Discord, Giphy, Tenor, Imgur, Catbox, Gyazo, Postimg, ImgBB, GitHub, Pinterest, Reddit, Imgbox, Gifer, Tumblr or Klipy links.");
         }
      }));
   }

   /** Saves a new crop from the editor and shares it. */
   public void saveCrop(CapeCrop crop) {
      CapeConfig c = CapeConfig.get();
      c.setCrop(crop);
      c.save();
      if (c.savedIndex() >= 0) {
         this.saveCurrent();
      }
      if (!c.url.isEmpty() && CapeLoader.sharedHost(c.url)) {
         this.upload(c.url);
      }
   }

   private void apply(String url) {
      CapeConfig c = CapeConfig.get();
      c.setCrop(null);
      if (!c.url.isEmpty() && !c.url.equals(url)) {
         this.retry(c.url);
      }
      this.retry(url);
      c.url = url;
      c.save();
   }

   // ---------- wardrobe ----------

   /** Saves the cape you're wearing (link + fit) to the wardrobe, or updates its fit if already saved. */
   public boolean saveCurrent() {
      CapeConfig c = CapeConfig.get();
      if (c.url.isEmpty()) {
         return false;
      }
      int i = c.savedIndex();
      CapeConfig.Saved s = i >= 0 ? c.saved.get(i) : new CapeConfig.Saved();
      s.url = c.url;
      s.cropX = c.cropX;
      s.cropY = c.cropY;
      s.cropW = c.cropW;
      s.cropH = c.cropH;
      if (i < 0) {
         c.saved.add(s);
      }
      c.save();
      return true;
   }

   /** Removes the cape you're wearing from the wardrobe (you keep wearing it). */
   public void deleteCurrent() {
      CapeConfig c = CapeConfig.get();
      int i = c.savedIndex();
      if (i >= 0) {
         c.saved.remove(i);
         c.save();
      }
   }

   /** Puts on a saved cape locally. Call share() afterwards so others see it. */
   public void wear(CapeConfig.Saved s) {
      CapeConfig c = CapeConfig.get();
      c.url = s.url;
      c.cropX = s.cropX;
      c.cropY = s.cropY;
      c.cropW = s.cropW;
      c.cropH = s.cropH;
      c.save();
   }

   /** Uploads the cape you're wearing now (link + fit). */
   public void share() {
      String url = CapeConfig.get().url;
      if (url.isEmpty() || CapeLoader.sharedHost(url)) {
         this.upload(url);
      } else {
         this.syncStatus = "Only you (site not shared)";
      }
   }

   private void upload(String url) {
      Minecraft mc = Minecraft.getInstance();
      String key = License.key();
      if (mc.player == null || key.isEmpty()) {
         this.syncStatus = "Not shared (no key)";
         return;
      }
      this.syncStatus = "Syncing...";
      JsonObject body = new JsonObject();
      body.addProperty("key", key);
      body.addProperty("uuid", mc.player.getUUID().toString());
      CapeCrop crop = CapeConfig.get().crop();
      body.addProperty("url", url.isEmpty() || crop == null ? url : url + crop.suffix());
      HttpRequest req = HttpRequest.newBuilder(URI.create(API + "cape")).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         if (err != null) {
            this.syncStatus = "Offline";
            say("§cCouldn't reach the Vibe server, only you see your cape for now.");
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
            this.syncStatus = url.isEmpty() ? "Removed" : "Shared";
            this.nextFetch = 0L;
         } else {
            this.syncStatus = "Failed: " + error;
            say("§cCape not shared: " + error);
         }
      });
   }

   private static void say(String msg) {
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (mc.player != null) {
            mc.gui.hud.getChat().addClientSystemMessage(Component.literal(msg));
         }
      });
   }
}
