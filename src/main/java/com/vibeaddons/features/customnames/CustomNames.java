package com.vibeaddons.features.customnames;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.Api;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.License;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Custom names and prefixes from the Vibe server, shown in chat, tab, scoreboard, menus and above heads.
 * Each player sets their own in this module's settings; a prefix takes the place of the Hypixel rank.
 */
public final class CustomNames extends Feature {
   public static final CustomNames INSTANCE = new CustomNames();
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final long REFRESH_MS = 120000L;
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;
   private volatile String lastBody;
   private volatile boolean fetching;
   private long nextFetch;
   private volatile boolean uploadPending = true;
   private volatile boolean uploading;
   public volatile String syncStatus = "";

   /** A player's custom look. Either part may be null (keep their own name / rank). */
   public record Entry(List<NameFormat.Glyph> name, List<NameFormat.Glyph> rank) {
   }

   private CustomNames() {
      super("customnames", "Custom Names", "Custom names and a prefix that replaces your Hypixel rank, shown to every Vibe Addons user.", Category.VISUAL, true);
   }

   @Override
   public void init() {
      try {
         Path f = cacheFile();
         if (Files.exists(f)) {
            this.apply(Files.readString(f));
         }
      } catch (Exception e) {
         LOG.warn("Custom Names: cache unreadable", e);
      }
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         // Name, prefix and name key are kept per account: follow whichever account is logged in.
         CustomNamesConfig c = CustomNamesConfig.get();
         if (c.useAccount(account(client))) {
            this.syncStatus = "";
            this.adoptOwn(this.lastBody);
            c.save();
         }
         if (!this.isEnabled()) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now >= this.nextFetch) {
            this.nextFetch = now + REFRESH_MS;
            this.fetch();
         }
         if (this.uploadPending && client.player != null) {
            this.uploadPending = false;
            this.upload(false);
         }
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new CustomNamesScreen(parent);
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reapply();
      if (enabled) {
         this.nextFetch = 0L;
         this.uploadPending = true;
      }
   }

   /** Call after your own name/prefix settings change. */
   public void share() {
      this.uploadPending = true;
   }

   /** Re-reads display settings without fetching. */
   public void reapply() {
      NameReplacer.setNames(this.lastBody == null ? Map.of() : parse(this.lastBody));
   }

   /** Fetches now (also used by the refresh key path). */
   public void fetch() {
      if (this.fetching) {
         return;
      }
      this.fetching = true;
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/names")).timeout(Duration.ofSeconds(10)).GET().build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         this.fetching = false;
         if (err != null || res.statusCode() != 200) {
            LOG.warn("Custom Names: fetch failed ({})", err != null ? err.toString() : res.statusCode());
            return;
         }
         String body = res.body();
         if (body.equals(this.lastBody)) {
            return;
         }
         if (this.apply(body)) {
            try {
               Files.createDirectories(FeatureConfig.dir());
               Files.writeString(cacheFile(), body);
            } catch (Exception e) {
               LOG.warn("Custom Names: cache not saved", e);
            }
         }
      });
   }

   /** The logged-in account's UUID ("" if unknown). */
   private static String account(Minecraft mc) {
      if (mc.player != null) {
         return mc.player.getUUID().toString();
      }
      return mc.getUser() != null && mc.getUser().getProfileId() != null ? mc.getUser().getProfileId().toString() : "";
   }

   /** Sends your name and prefix to the server. force = send even if unchanged. */
   public void upload(boolean force) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || this.uploading) {
         return;
      }
      CustomNamesConfig c = CustomNamesConfig.get();
      String uuid = mc.player.getUUID().toString();
      if (!uuid.equals(c.account)) {
         return; // settings still belong to the previous account
      }
      String name = c.nameCodes();
      String rank = c.rankCodes();
      String sig = c.sig();
      if (!force && sig.equals(c.synced)) {
         return;
      }
      boolean clear = name.isEmpty() && rank.isEmpty();
      if (clear && !CustomNamesConfig.hasDesign(c.synced)) {
         // Nothing of yours on the server to remove (a name made on the website stays as it is).
         c.synced = sig;
         c.save();
         return;
      }
      if (!License.canSync()) {
         this.syncStatus = "Needs a license key first";
         return;
      }
      JsonObject body = new JsonObject();
      body.addProperty("key", License.key());
      body.addProperty("nameKey", c.nameKey.trim().toUpperCase());
      body.addProperty("uuid", uuid);
      body.addProperty("name", name);
      body.addProperty("rank", rank);
      body.addProperty("clear", clear);
      this.uploading = true;
      this.syncStatus = "Saving...";
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/name")).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         this.uploading = false;
         if (err != null) {
            this.syncStatus = "Couldn't reach the server";
            return;
         }
         String error = "";
         try {
            JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
            if (o.has("error")) {
               error = o.get("error").getAsString();
            }
         } catch (Exception e) {
            error = "HTTP " + res.statusCode();
         }
         if (res.statusCode() == 200 && error.isEmpty()) {
            if (sig.equals(c.sig())) {
               c.synced = sig;
               c.save();
            }
            this.syncStatus = name.isEmpty() && rank.isEmpty() ? "Removed" : "Saved, everyone sees it within 2 minutes";
            this.nextFetch = 0L;
         } else {
            this.syncStatus = switch (error) {
               case "needs_name_key" -> "Needs a name key (/vibe namekey <key>)";
               case "invalid_name_key" -> "That name key doesn't exist";
               case "key_used_by_another_account" -> "That key belongs to another account";
               case "key_expired" -> "That key has expired";
               case "no_license_key", "invalid_key" -> "Needs a valid license key";
               default -> "Not saved: " + error.replace('_', ' ');
            };
         }
      });
   }

   private boolean apply(String body) {
      try {
         Map<String, Entry> map = parse(body);
         this.lastBody = body;
         NameReplacer.setNames(map);
         Minecraft mc = Minecraft.getInstance();
         if (mc != null) {
            mc.execute(() -> this.adoptOwn(body));
         }
         return true;
      } catch (Exception e) {
         LOG.warn("Custom Names: bad response", e);
         return false;
      }
   }

   /** Picks up the name and prefix the server lists for your account (for example ones made on the website). */
   private void adoptOwn(String body) {
      CustomNamesConfig c = CustomNamesConfig.get();
      if (body == null || c.account.isEmpty()) {
         return;
      }
      try {
         JsonObject players = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("players");
         JsonElement e = players == null ? null : players.get(c.account);
         JsonObject p = e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
         if (c.adopt(p == null ? "" : str(p, "name"), p == null ? "" : str(p, "rank"))) {
            c.save();
         }
      } catch (Exception ex) {
         LOG.warn("Custom Names: couldn't read your own entry", ex);
      }
   }

   private static Map<String, Entry> parse(String body) {
      CustomNamesConfig c = CustomNamesConfig.get();
      Map<String, Entry> map = new HashMap<>();
      JsonObject players = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("players");
      if (players == null) {
         return map;
      }
      Minecraft mc = Minecraft.getInstance();
      String own = mc.player != null ? mc.player.getGameProfile().name().toLowerCase() : "";
      for (Map.Entry<String, JsonElement> e : players.entrySet()) {
         JsonObject p = e.getValue().getAsJsonObject();
         String user = str(p, "username");
         if (user.isEmpty()) {
            continue;
         }
         if (!c.showOwn && user.equalsIgnoreCase(own)) {
            continue;
         }
         String name = str(p, "name");
         // Old-style entries had prefix/suffix glued onto the name.
         String prefix = str(p, "prefix");
         String suffix = str(p, "suffix");
         if (!name.isEmpty() && (!prefix.isEmpty() || !suffix.isEmpty())) {
            name = (prefix.isEmpty() ? "" : prefix + "&r") + name + (suffix.isEmpty() ? "" : "&r" + suffix);
         }
         String rank = str(p, "rank");
         List<NameFormat.Glyph> n = c.showNames && !name.isEmpty() ? List.copyOf(NameFormat.parse(name)) : null;
         List<NameFormat.Glyph> r = c.showPrefixes && !rank.isEmpty() ? List.copyOf(NameFormat.parse(rank)) : null;
         if (n != null || r != null) {
            map.put(user.toLowerCase(), new Entry(n, r));
         }
      }
      return map;
   }

   private static String str(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e == null || e.isJsonNull() ? "" : e.getAsString();
   }

   private static Path cacheFile() {
      return FeatureConfig.dir().resolve("customnames-cache.json");
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFF77E9;
   }
}
