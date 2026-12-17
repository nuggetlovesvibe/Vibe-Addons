package com.vibeaddons.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

/**
 * License key gate for the whole mod. Keys are made on the Vibe dashboard and locked to the first account that uses them,
 * so the key is remembered per Minecraft account: swapping accounts switches to that account's saved key.
 */
public final class License {
   public enum State { NO_KEY, CHECKING, VALID, INVALID, OFFLINE }

   private static final URI CHECK = URI.create("https://api.vibeaddons.workers.dev/v1/license/check");
   private static final long RECHECK_MS = 30L * 60000L;
   private static final long GRACE_S = 72L * 3600L;
   private static final HttpClient HTTP = com.vibeaddons.core.util.Http.CLIENT;

   private static volatile State state = State.NO_KEY;
   private static volatile String reason = "";
   private static String key = "";
   private static long lastValid;
   /** Saved keys by account UUID: {key, lastValid}. */
   private static final JsonObject accounts = new JsonObject();
   /** Key from before per-account storage (or typed before joining); bound to the first account it validates for. */
   private static String pending = "";
   private static String lastUuid = "";
   private static boolean tryingPending;
   private static UUID checkedFor;
   private static long nextCheck;
   private static boolean told;

   private License() {
   }

   private static Path file() {
      return FeatureConfig.dir().resolve("license.json");
   }

   public static boolean allowed() {
      State s = state;
      if (s == State.VALID) {
         return true;
      }
      // Keep working through short API outages if the key was valid recently.
      return (s == State.OFFLINE || s == State.CHECKING) && !key.isEmpty() && System.currentTimeMillis() / 1000L - lastValid < GRACE_S;
   }

   /** The saved key ("" if none). Used by modules that prove account ownership to the Vibe API. */
   public static String key() {
      return key;
   }

   /** Whether this client may upload its cosmetics and name (it has a key). */
   public static boolean canSync() {
      return !key.isEmpty();
   }

   /** The Vibe server always needs a key. */
   public static boolean keysOff() {
      return false;
   }

   /** Whether the server wants a name key for custom names. */
   public static boolean nameKeysRequired() {
      return true;
   }

   public static State state() {
      return state;
   }

   public static String reason() {
      return reason;
   }

   public static void register() {
      try {
         if (Files.exists(file())) {
            JsonObject o = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
            if (o.has("accounts") && o.get("accounts").isJsonObject()) {
               o.getAsJsonObject("accounts").entrySet().forEach(e -> accounts.add(e.getKey(), e.getValue()));
               pending = o.has("pending") ? o.get("pending").getAsString() : "";
               lastUuid = o.has("last") ? o.get("last").getAsString() : "";
            } else {
               // Old single-key file: bind the key to whichever account it turns out to belong to.
               pending = o.has("key") ? o.get("key").getAsString() : "";
               lastValid = o.has("lastValid") ? o.get("lastValid").getAsLong() : 0L;
               key = pending;
            }
            if (!lastUuid.isEmpty()) {
               load(lastUuid);
            }
         }
      } catch (Exception ignored) {
      }
      state = key.isEmpty() ? State.NO_KEY : State.CHECKING;
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.player == null) {
            return;
         }
         UUID id = mc.player.getUUID();
         long now = System.currentTimeMillis();
         if (!id.equals(checkedFor)) {
            switchTo(id);
         }
         if (!key.isEmpty() && (!id.equals(checkedFor) || now >= nextCheck)) {
            checkedFor = id;
            nextCheck = now + RECHECK_MS;
            check(id, false);
         }
         if (key.isEmpty()) {
            checkedFor = id;
         }
         if (!told && state == State.NO_KEY) {
            told = true;
            say("§dVibe Addons §7needs a license key. Type §f/vibe key <your key>");
         }
      });
   }

   /** Loads the saved key for an account, or "" if it has none. */
   private static void load(String uuid) {
      JsonObject a = accounts.has(uuid) && accounts.get(uuid).isJsonObject() ? accounts.getAsJsonObject(uuid) : null;
      key = a != null && a.has("key") ? a.get("key").getAsString() : "";
      lastValid = a != null && a.has("lastValid") ? a.get("lastValid").getAsLong() : 0L;
      tryingPending = false;
      if (key.isEmpty() && !pending.isEmpty()) {
         key = pending;
         lastValid = 0L;
         tryingPending = true;
      }
   }

   /** Account changed: use that account's saved key so a swap never asks for the key again. */
   private static void switchTo(UUID id) {
      lastUuid = id.toString();
      load(lastUuid);
      told = false;
      reason = "";
      state = key.isEmpty() ? State.NO_KEY : State.CHECKING;
      save();
   }

   /** Saves a new key and checks it now. */
   public static void setKey(String newKey) {
      key = newKey.trim().toUpperCase();
      lastValid = 0L;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         pending = key;
         tryingPending = true;
         save();
         state = State.CHECKING;
         return;
      }
      tryingPending = false;
      lastUuid = mc.player.getUUID().toString();
      store();
      save();
      checkedFor = mc.player.getUUID();
      nextCheck = System.currentTimeMillis() + RECHECK_MS;
      check(checkedFor, true);
   }

   private static void check(UUID id, boolean report) {
      state = State.CHECKING;
      String body = "{\"key\":\"" + key.replaceAll("[^A-Z0-9-]", "") + "\",\"uuid\":\"" + id + "\"}";
      HttpRequest req = HttpRequest.newBuilder(CHECK).timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
      HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         if (!id.equals(checkedFor)) {
            return; // account was swapped while this check was in flight
         }
         if (err != null || res.statusCode() != 200) {
            state = State.OFFLINE;
            reason = "can't reach the license server";
            LoggerFactory.getLogger("vibeaddons").warn("License check failed: {}", err != null ? err.toString() : res.statusCode());
            if (report) {
               say("§cCouldn't reach the license server. Try again in a minute.");
            }
            return;
         }
         try {
            JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
            if (o.has("valid") && o.get("valid").getAsBoolean()) {
               state = State.VALID;
               reason = "";
               lastValid = System.currentTimeMillis() / 1000L;
               lastUuid = id.toString();
               if (tryingPending) {
                  pending = "";
                  tryingPending = false;
               }
               store();
               save();
               if (report) {
                  say("§aLicense key accepted. Vibe Addons is unlocked.");
               }
            } else if (tryingPending) {
               // An old/unbound key that belongs to another account: don't drop it, just ask this account for its own key.
               key = "";
               tryingPending = false;
               state = State.NO_KEY;
               told = false;
            } else {
               state = State.INVALID;
               reason = o.has("reason") ? o.get("reason").getAsString().replace('_', ' ') : "invalid key";
               lastValid = 0L;
               store();
               save();
               say("§cLicense key rejected: " + reason + ". §7Type §f/vibe key <your key>");
            }
         } catch (Exception e) {
            state = State.OFFLINE;
         }
      });
   }

   /** Records the current key for the current account. */
   private static void store() {
      if (lastUuid.isEmpty()) {
         return;
      }
      JsonObject a = new JsonObject();
      a.addProperty("key", key);
      a.addProperty("lastValid", lastValid);
      accounts.add(lastUuid, a);
   }

   private static void save() {
      try {
         Files.createDirectories(FeatureConfig.dir());
         JsonObject o = new JsonObject();
         o.add("accounts", accounts);
         o.addProperty("pending", pending);
         o.addProperty("last", lastUuid);
         com.vibeaddons.core.util.SafeFiles.writeString(file(), o.toString());
      } catch (Exception ignored) {
      }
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
