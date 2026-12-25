package com.vibeaddons.features.partyfinder;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.FeatureConfig;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Http;
import com.vibeaddons.core.util.SafeFiles;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/**
 * Looks up players' dungeon stats, and whole profiles for the Profile Viewer, on Hypixel's API with the user's own API key
 * (developer.hypixel.net). Without a key nothing is requested. The key is kept in config/vibeaddons, not in the shareable settings folder.
 */
public final class HypixelStats {
   /** One lookup: loading while both are null. error is a short reason to show. */
   public record Result(PlayerStats stats, String error, long at) {
      boolean loading() {
         return this.stats == null && this.error == null;
      }
   }

   /** A player's uuid (no dashes) and their name as Mojang spells it. */
   private record Account(String uuid, String name) {
   }

   private static final long KEEP_MS = 10 * 60_000L;
   private static final long KEEP_ERROR_MS = 60_000L;
   private static final Map<String, Result> CACHE = new ConcurrentHashMap<>();
   private static final Map<String, Account> ACCOUNTS = new ConcurrentHashMap<>();
   private static final Map<String, CompletableFuture<Result>> RUNNING = new ConcurrentHashMap<>();
   private static final ExecutorService WORKERS = Executors.newFixedThreadPool(2, r -> {
      Thread t = new Thread(r, "Vibe Hypixel stats");
      t.setDaemon(true);
      return t;
   });
   private static String key;
   private static volatile boolean keyRejected;
   private static volatile long pausedUntil;

   private HypixelStats() {
   }

   private static Path file() {
      return FeatureConfig.dir().resolve("hypixel-key.txt");
   }

   private static synchronized String key() {
      if (key == null) {
         key = "";
         try {
            if (Files.exists(file())) {
               key = Files.readString(file()).trim();
            }
         } catch (Exception ignored) {
         }
      }
      return key;
   }

   public static boolean hasKey() {
      return !key().isEmpty();
   }

   /** For settings rows: never shows the key itself. */
   public static String keyState() {
      return !hasKey() ? "Not set" : keyRejected ? "Rejected" : "Set";
   }

   public static void keyHelp() {
      Chat.mod(Component.literal("§7Hypixel API key: §f" + keyState() + "§7. Get one at §bdeveloper.hypixel.net§7, then §f/vibe hypixelkey <key> §7(or §foff§7).")
         .withStyle(s -> s.withClickEvent(new ClickEvent.OpenUrl(URI.create("https://developer.hypixel.net")))));
   }

   public static void setKey(String raw) {
      String k = raw == null ? "" : raw.trim();
      boolean off = k.equalsIgnoreCase("off");
      if (!off && !k.matches("[0-9a-fA-F-]{32,36}")) {
         Chat.mod("§cThat doesn't look like a Hypixel API key.");
         return;
      }
      synchronized (HypixelStats.class) {
         key = off ? "" : k;
      }
      keyRejected = false;
      pausedUntil = 0L;
      CACHE.clear();
      try {
         Files.createDirectories(file().getParent());
         SafeFiles.writeString(file(), off ? "" : k);
      } catch (Exception e) {
         Chat.mod("§cCouldn't save the key: " + e.getMessage());
      }
      if (off) {
         Chat.mod("§7Hypixel API key removed.");
         return;
      }
      Chat.mod("§7Checking the key...");
      get(Minecraft.getInstance().getUser().getName(), r -> Chat.mod(r.stats() != null ? "§aHypixel API key works." : "§cKey saved, but the check failed: " + r.error()));
   }

   /** The cached result, starting a lookup if there is none. Null without a key. */
   public static Result peek(String name) {
      if (!hasKey()) {
         return null;
      }
      String n = name.toLowerCase(Locale.ROOT);
      Result r = CACHE.get(n);
      if (r != null && r.loading() || fresh(r)) {
         return r;
      }
      get(name, x -> {
      });
      return CACHE.get(n);
   }

   /** Looks a player up (or takes the cached answer) and calls back on the client thread. */
   public static void get(String name, Consumer<Result> done) {
      String n = name.toLowerCase(Locale.ROOT);
      Result r = CACHE.putIfAbsent(n, new Result(null, null, System.currentTimeMillis()));
      if (fresh(r)) {
         Minecraft.getInstance().execute(() -> done.accept(r));
         return;
      }
      // One request per player, however many modules ask at once.
      RUNNING.computeIfAbsent(n, k -> CompletableFuture.supplyAsync(() -> {
         Result loaded = load(k);
         CACHE.put(k, loaded);
         RUNNING.remove(k);
         return loaded;
      }, WORKERS)).thenAccept(x -> Minecraft.getInstance().execute(() -> done.accept(x)));
   }

   private static boolean fresh(Result r) {
      return r != null && !r.loading() && System.currentTimeMillis() - r.at() < (r.stats() != null ? KEEP_MS : KEEP_ERROR_MS);
   }

   private static Result load(String name) {
      try {
         return new Result(fetch(name), null, System.currentTimeMillis());
      } catch (LookupException e) {
         return new Result(null, e.getMessage(), System.currentTimeMillis());
      } catch (Exception e) {
         return new Result(null, "lookup failed", System.currentTimeMillis());
      }
   }

   /**
    * Loads every SkyBlock profile of a player for the Profile Viewer, always fresh. Calls back on a worker thread, so the
    * answer (often several MB) can be taken apart without a stutter.
    */
   public static void profiles(String name, ProfilesCallback done) {
      WORKERS.execute(() -> {
         Account who = null;
         try {
            who = account(name.toLowerCase(Locale.ROOT));
            JsonObject root = request("profiles?uuid=" + who.uuid());
            done.accept(root, who.name(), who.uuid(), null);
         } catch (Exception e) {
            done.accept(null, who == null ? name : who.name(), "", e instanceof LookupException ? e.getMessage() : "lookup failed");
         }
      });
   }

   /** root is null exactly when error isn't. */
   public interface ProfilesCallback {
      void accept(JsonObject root, String name, String uuid, String error);
   }

   /** Any other skyblock/ endpoint, such as "garden?profile=...". Calls back on a worker thread, with null if it failed. */
   public static void data(String query, Consumer<JsonObject> done) {
      WORKERS.execute(() -> {
         JsonObject root = null;
         try {
            root = request(query);
         } catch (Exception ignored) {
         }
         done.accept(root);
      });
   }

   private static PlayerStats fetch(String name) throws Exception {
      Account who = account(name);
      PlayerStats s = PlayerStats.parse(request("profiles?uuid=" + who.uuid()), who.uuid());
      if (s == null) {
         throw new LookupException("no SkyBlock profile");
      }
      return s;
   }

   private static void checkReady() throws LookupException {
      if (!hasKey()) {
         throw new LookupException("no API key");
      }
      if (keyRejected) {
         throw new LookupException("API key rejected");
      }
      if (System.currentTimeMillis() < pausedUntil) {
         throw new LookupException("API limit reached");
      }
   }

   /** Hypixel's answer to a skyblock/ request such as "profiles?uuid=...". */
   private static JsonObject request(String query) throws Exception {
      checkReady();
      String k = key();
      HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create("https://api.hypixel.net/v2/skyblock/" + query)).header("API-Key", k));
      int code = res.statusCode();
      if (code == 403) {
         keyRejected = true;
         throw new LookupException("API key rejected");
      }
      if (code == 429) {
         long wait = res.headers().firstValueAsLong("RateLimit-Reset").orElse(60L);
         pausedUntil = System.currentTimeMillis() + Math.max(5L, Math.min(300L, wait)) * 1000L;
         throw new LookupException("API limit reached");
      }
      if (code != 200) {
         throw new LookupException("Hypixel error " + code);
      }
      return JsonParser.parseString(res.body()).getAsJsonObject();
   }

   private static Account account(String name) throws Exception {
      checkReady();
      Account known = ACCOUNTS.get(name);
      if (known != null) {
         return known;
      }
      HttpResponse<String> res = send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + name)));
      if (res.statusCode() == 404) {
         throw new LookupException("unknown player");
      }
      if (res.statusCode() != 200) {
         throw new LookupException("Mojang error " + res.statusCode());
      }
      JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
      Account a = new Account(o.get("id").getAsString().replace("-", ""), o.get("name").getAsString());
      ACCOUNTS.put(name, a);
      return a;
   }

   private static HttpResponse<String> send(HttpRequest.Builder b) throws Exception {
      return Http.CLIENT.send(b.timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
   }

   private static final class LookupException extends Exception {
      LookupException(String reason) {
         super(reason);
      }
   }
}
