package com.vibeaddons.features.dungeons.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.vibeaddons.core.FeatureConfig;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.minecraft.core.BlockPos;

/**
 * The dungeon room database: every room's name, type, shape, secret / crypt counts, the "core" hashes that identify it
 * from its blocks, and its secret positions relative to the room's corner. It is NoammAddons' public room data
 * (https://github.com/Noamm9/NoammAddons, CC0), downloaded once and cached; only rooms-modern.json is read from it.
 */
public final class RoomDb {
   private static final String VERSION_URL = "https://api.noamm.org/na/data/version";
   private static final String DOWNLOAD_URL = "https://api.noamm.org/na/data/download";
   private static final String FILE = "rooms-modern.json";
   private static final String USELESS = "uselessMessages.json";
   /** The files kept from the data download (everything else in it is ignored). */
   private static final java.util.Set<String> KEEP = java.util.Set.of(FILE, USELESS, "creeperBeamSolutions.json",
      "boulderSolutions.json", "quizSolutions.json", "waterSolutions.json");
   private static final long MAX_BYTES = 32L * 1024 * 1024;

   public enum Type {
      BLOOD, FAIRY, RARE, CHAMPION, PUZZLE, TRAP, NORMAL, ENTRANCE;

      static Type parse(String s) {
         try {
            return valueOf(s.toUpperCase(java.util.Locale.ROOT));
         } catch (Exception e) {
            return NORMAL;
         }
      }

      /** Room type from the hotbar map's room colour. */
      static Type fromMapColor(int c) {
         return switch (c) {
            case 18 -> BLOOD;
            case 82 -> FAIRY;
            case 34 -> RARE;
            case 74 -> CHAMPION;
            case 66 -> PUZZLE;
            case 62 -> TRAP;
            case 63, 85 -> NORMAL;
            case 30 -> ENTRANCE;
            default -> null;
         };
      }
   }

   public enum Secret {
      CHEST("chest"), ITEM("item"), BAT("bat"), WITHER("wither"), REDSTONE_KEY("redstoneKey"), LEVER("lever");

      final String key;

      Secret(String key) {
         this.key = key;
      }
   }

   /** One room. shape: "1x1", "1x2", "1x3", "1x4", "2x2", "L". Secret positions are relative to the room corner. */
   public record Room(String name, Type type, String shape, int secrets, int crypts, int trappedChests, Map<Secret, List<BlockPos>> secretCoords) {
      static Room unknown(Type type) {
         return new Room("Unknown", type, "Unknown", 0, 0, 0, Map.of());
      }

      public boolean isUnknown() {
         return "Unknown".equals(this.name);
      }

      int tileCount() {
         return switch (this.shape) {
            case "1x1" -> 1;
            case "1x2" -> 2;
            case "1x3", "L" -> 3;
            case "1x4", "2x2" -> 4;
            default -> 0;
         };
      }
   }

   private static volatile Map<Integer, Room> byCore = Map.of();
   private static volatile Map<String, Room> byName = Map.of();
   private static volatile boolean loading;
   private static volatile String status = "not loaded";

   private RoomDb() {
   }

   public static Room byCore(int core) {
      return byCore.get(core);
   }

   public static Room byName(String name) {
      return byName.get(name);
   }

   /** The room's name as this data spells it, for a name from elsewhere ("Red Blue" / "red-blue"), or the name itself. */
   public static String nameLike(String name) {
      if (byName.containsKey(name)) {
         return name;
      }
      String key = letters(name);
      for (String n : byName.keySet()) {
         if (letters(n).equals(key)) {
            return n;
         }
      }
      return name;
   }

   private static String letters(String s) {
      return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
   }

   public static boolean loaded() {
      return !byCore.isEmpty();
   }

   public static String status() {
      return status;
   }

   private static Path dir() {
      return FeatureConfig.dir().resolve("dungeon-data");
   }

   /** Loads the cached copy, and downloads a fresh one in the background when the data has changed. */
   private static volatile long nextTry;

   public static void ensureLoaded() {
      if (loading || loaded() || System.currentTimeMillis() < nextTry) {
         return;
      }
      // A failed load waits a minute before trying again, instead of retrying every tick.
      nextTry = System.currentTimeMillis() + 60_000L;
      loading = true;
      Thread t = new Thread(() -> {
         try {
            Path file = dir().resolve(FILE);
            if (Files.exists(file)) {
               parse(Files.readString(file, StandardCharsets.UTF_8));
            }
            refresh(file);
         } catch (Throwable e) {
            status = "failed: " + e.getMessage();
            org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("[Vibe Addons] Dungeon room data failed to load", e);
         } finally {
            loading = false;
         }
      }, "VibeAddons-RoomDb");
      t.setDaemon(true);
      t.start();
   }

   private static void refresh(Path file) throws Exception {
      HttpClient http = com.vibeaddons.core.util.Http.CLIENT;
      Path versionFile = dir().resolve("version.txt");
      String remote = http.send(request(VERSION_URL), HttpResponse.BodyHandlers.ofString()).body().trim();
      String local = Files.exists(versionFile) ? Files.readString(versionFile).trim() : "";
      if (remote.equals(local) && Files.exists(file) && Files.exists(dir().resolve("waterSolutions.json")) && loaded()) {
         status = "loaded (" + byName.size() + " rooms)";
         return;
      }
      HttpResponse<InputStream> res = http.send(request(DOWNLOAD_URL), HttpResponse.BodyHandlers.ofInputStream());
      Map<String, String> files = new HashMap<>();
      try (ZipInputStream zip = new ZipInputStream(res.body())) {
         ZipEntry e;
         while ((e = zip.getNextEntry()) != null) {
            String name = e.getName().substring(e.getName().lastIndexOf('/') + 1);
            if (!e.isDirectory() && KEEP.contains(name)) {
               files.put(name, readCapped(zip));
            }
         }
      }
      String json = files.get(FILE);
      if (json == null) {
         throw new IllegalStateException(FILE + " not in the data download");
      }
      parse(json);
      Files.createDirectories(dir());
      for (Map.Entry<String, String> f : files.entrySet()) {
         Files.writeString(dir().resolve(f.getKey()), f.getValue(), StandardCharsets.UTF_8);
      }
      uselessCache = null;
      Files.writeString(versionFile, remote, StandardCharsets.UTF_8);
   }

   private static HttpRequest request(String url) {
      return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "VibeAddons").GET().build();
   }

   private static String readCapped(InputStream in) throws Exception {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buf = new byte[8192];
      int n;
      while ((n = in.read(buf)) > 0) {
         out.write(buf, 0, n);
         if (out.size() > MAX_BYTES) {
            throw new IllegalStateException("room data too large");
         }
      }
      return out.toString(StandardCharsets.UTF_8);
   }

   private static void parse(String json) {
      JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
      Map<Integer, Room> cores = new HashMap<>();
      Map<String, Room> names = new HashMap<>();
      for (JsonElement el : arr) {
         JsonObject o = el.getAsJsonObject();
         Map<Secret, List<BlockPos>> coords = new EnumMap<>(Secret.class);
         JsonElement sc = o.get("secretCoords");
         if (sc != null && sc.isJsonObject()) {
            for (Secret s : Secret.values()) {
               JsonElement list = sc.getAsJsonObject().get(s.key);
               if (list == null || !list.isJsonArray()) {
                  continue;
               }
               List<BlockPos> ps = new ArrayList<>();
               for (JsonElement p : list.getAsJsonArray()) {
                  JsonObject po = p.getAsJsonObject();
                  ps.add(new BlockPos(po.get("x").getAsInt(), po.get("y").getAsInt(), po.get("z").getAsInt()));
               }
               coords.put(s, List.copyOf(ps));
            }
         }
         Room r = new Room(o.get("name").getAsString(), Type.parse(o.get("type").getAsString()), o.get("shape").getAsString(),
            num(o, "secrets"), num(o, "crypts"), num(o, "trappedChests"), coords);
         names.put(r.name(), r);
         JsonElement cs = o.get("cores");
         if (cs != null && cs.isJsonArray()) {
            for (JsonElement c : cs.getAsJsonArray()) {
               cores.put(c.getAsInt(), r);
            }
         }
      }
      byCore = cores;
      byName = names;
      status = "loaded (" + names.size() + " rooms)";
   }

   /** A cached data file (e.g. "quizSolutions.json") as text, or null until downloaded. */
   public static String dataFile(String name) {
      if (!KEEP.contains(name)) {
         return null;
      }
      try {
         Path f = dir().resolve(name);
         if (Files.exists(f)) {
            return Files.readString(f, StandardCharsets.UTF_8);
         }
      } catch (Exception ignored) {
      }
      ensureLoaded();
      return null;
   }

   private static volatile List<java.util.regex.Pattern> uselessCache;

   /** NoammAddons' list of useless chat messages (regexes), from the same data download. Empty until downloaded. */
   public static List<java.util.regex.Pattern> uselessMessages() {
      List<java.util.regex.Pattern> l = uselessCache;
      if (l != null) {
         return l;
      }
      List<java.util.regex.Pattern> out = new ArrayList<>();
      try {
         Path f = dir().resolve(USELESS);
         if (Files.exists(f)) {
            for (JsonElement e : JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonArray()) {
               try {
                  out.add(java.util.regex.Pattern.compile(e.getAsString()));
               } catch (Exception ignored) {
               }
            }
         } else {
            ensureLoaded();
            return List.of();
         }
      } catch (Exception ignored) {
      }
      uselessCache = List.copyOf(out);
      return uselessCache;
   }

   private static int num(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e == null || e.isJsonNull() ? 0 : e.getAsInt();
   }
}
