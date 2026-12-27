package com.vibeaddons.features.dungeons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.features.dungeons.WaypointStore.Waypoint;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Share codes for Dungeon Waypoints. They use the layout of Odin's room waypoint packs (rooms by name, positions relative to
 * the room's corner, gzip + base64), plus a "vibe" value per waypoint for what that layout can't hold. Importing also reads
 * Odin's own packs and, where the Waypoints module exists (26.3), its dungeon codes and SecretRoutes files.
 */
final class WaypointShare {
   private static final int MAX_TEXT = 8 * 1024 * 1024;
   private static final int MAX_WAYPOINTS = 20_000;
   private static final int MAX_NAME = 32;
   /** "vibe" value of a waypoint that uses the module's colours. */
   private static final int MODULE_COLOR = -1;

   record Result(int added, int known, int rooms) {
   }

   private WaypointShare() {
   }

   static String encode(WaypointStore store, Collection<String> rooms, DungeonWaypoints.Config c) {
      JsonObject root = new JsonObject();
      for (String room : rooms) {
         JsonArray list = new JsonArray();
         for (Waypoint w : store.in(room)) {
            JsonObject o = new JsonObject();
            JsonObject pos = new JsonObject();
            pos.addProperty("x", w.x);
            pos.addProperty("y", w.y);
            pos.addProperty("z", w.z);
            o.add("blockPos", pos);
            o.addProperty("color", String.format(Locale.ROOT, "#%06XFF", Palette.rgb(w.ownColor ? w.color : c.outlineColor) & 0xFFFFFF));
            o.addProperty("filled", c.mode != 0);
            o.addProperty("depth", !c.throughWalls);
            JsonObject box = new JsonObject();
            for (String axis : List.of("X", "Y", "Z")) {
               box.addProperty("min" + axis, 0.0);
               box.addProperty("max" + axis, 1.0);
            }
            o.add("aabb", box);
            if (!w.name.isBlank()) {
               o.addProperty("title", w.name);
            }
            o.addProperty("vibe", w.ownColor ? w.color : MODULE_COLOR);
            if (!w.enabled) {
               o.addProperty("enabled", false);
            }
            if (!w.showNumber) {
               o.addProperty("showNumber", false);
            }
            if (!w.showName) {
               o.addProperty("showName", false);
            }
            list.add(o);
         }
         if (!list.isEmpty()) {
            root.add(room, list);
         }
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
         gz.write(root.toString().getBytes(StandardCharsets.UTF_8));
      } catch (IOException e) {
         throw new IllegalStateException(e);
      }
      return Base64.getEncoder().encodeToString(out.toByteArray());
   }

   /**
    * Adds a code's waypoints to the store. Blocks that already have a waypoint keep theirs. Nothing is added when the code
    * can't be read. @param roomName turns the code's room name into the one used here
    */
   static Result decode(WaypointStore store, String text, UnaryOperator<String> roomName) {
      if (text == null || text.isBlank() || text.length() > MAX_TEXT) {
         throw new IllegalArgumentException("no waypoint code");
      }
      String code = text.trim();
      JsonObject pack = pack(code);
      Map<String, List<Waypoint>> found = pack != null ? readPack(pack) : readOther(code);
      int total = found.values().stream().mapToInt(List::size).sum();
      if (total == 0 || total > MAX_WAYPOINTS) {
         throw new IllegalArgumentException(total == 0 ? "no waypoints in it" : "too many waypoints");
      }
      int added = 0;
      int rooms = 0;
      for (Map.Entry<String, List<Waypoint>> e : found.entrySet()) {
         int n = store.merge(roomName.apply(e.getKey()), e.getValue());
         added += n;
         rooms += n > 0 ? 1 : 0;
      }
      return new Result(added, total - added, rooms);
   }

   /** The code's content if it is a room pack (made here or by Odin), or null. */
   private static JsonObject pack(String code) {
      try {
         String json = code;
         if (!code.startsWith("{")) {
            try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(code.replaceAll("\\s", ""))))) {
               byte[] raw = in.readNBytes(MAX_TEXT + 1);
               if (raw.length > MAX_TEXT) {
                  return null;
               }
               json = new String(raw, StandardCharsets.UTF_8);
            }
         }
         JsonObject root = JsonParser.parseString(json).getAsJsonObject();
         for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            if (!e.getValue().isJsonArray()) {
               return null;
            }
            for (JsonElement w : e.getValue().getAsJsonArray()) {
               if (!w.isJsonObject() || !w.getAsJsonObject().has("blockPos") && !w.getAsJsonObject().has("x")) {
                  return null;
               }
               break;
            }
         }
         return root;
      } catch (IOException | RuntimeException ignored) {
         // Not a room pack.
      }
      return null;
   }

   private static Map<String, List<Waypoint>> readPack(JsonObject root) {
      Map<String, List<Waypoint>> out = new LinkedHashMap<>();
      try {
         for (Map.Entry<String, JsonElement> e : root.entrySet()) {
            List<Waypoint> list = new ArrayList<>();
            for (JsonElement el : e.getValue().getAsJsonArray()) {
               JsonObject o = el.getAsJsonObject();
               JsonObject pos = o.has("blockPos") ? o.getAsJsonObject("blockPos") : o;
               int color = o.has("vibe") ? o.get("vibe").getAsInt() : hexColor(o.get("color"));
               Waypoint w = waypoint(pos.get("x").getAsInt(), pos.get("y").getAsInt(), pos.get("z").getAsInt(),
                  o.has("title") ? o.get("title").getAsString() : "", !o.has("enabled") || o.get("enabled").getAsBoolean());
               w.showNumber = !o.has("showNumber") || o.get("showNumber").getAsBoolean();
               w.showName = !o.has("showName") || o.get("showName").getAsBoolean();
               if (color != MODULE_COLOR) {
                  w.ownColor = true;
                  w.color = Palette.clamp(color);
               }
               list.add(w);
            }
            out.put(e.getKey(), list);
         }
      } catch (RuntimeException e) {
         throw new IllegalArgumentException("the code is damaged", e);
      }
      return out;
   }

   /** Odin's "#RRGGBBAA" as a stored colour, or the module's colours for anything else. */
   private static int hexColor(JsonElement color) {
      String hex = color != null && color.isJsonPrimitive() ? color.getAsString() : "";
      return hex.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?") ? Palette.custom(Integer.parseInt(hex.substring(1, 7), 16)) : MODULE_COLOR;
   }

   private static Map<String, List<Waypoint>> readOther(String code) {
      Map<String, List<Waypoint>> out = new LinkedHashMap<>();
      //#if MC >= 26.3
      //$$ for (com.vibeaddons.features.waypointer.core.WaypointGroup group : com.vibeaddons.features.waypointer.codec.DungeonRouteImporter.parse(code).groups()) {
      //$$    var room = com.vibeaddons.features.waypointer.dungeon.data.DungeonRoomData.entry(group.zoneId());
      //$$    if (room == null) {
      //$$       continue;
      //$$    }
      //$$    List<Waypoint> list = out.computeIfAbsent(room.displayName(), k -> new ArrayList<>());
      //$$    for (com.vibeaddons.features.waypointer.core.Waypoint p : group.waypoints()) {
      //$$       Waypoint w = waypoint(p.x(), p.y(), p.z(), p.name(), !p.isDisabled());
      //$$       w.ownColor = true;
      //$$       w.color = Palette.custom(p.color());
      //$$       list.add(w);
      //$$    }
      //$$ }
      //#endif
      return out;
   }

   private static Waypoint waypoint(int x, int y, int z, String name, boolean enabled) {
      if (Math.abs(x) > 512 || Math.abs(z) > 512 || y < -64 || y > 320) {
         throw new IllegalArgumentException("a waypoint is outside its room");
      }
      Waypoint w = new Waypoint();
      w.x = x;
      w.y = y;
      w.z = z;
      String n = name == null ? "" : name.replaceAll("[&§][0-9a-fk-orA-FK-OR]", "").replaceAll("\\p{Cntrl}", "").trim();
      w.name = n.length() > MAX_NAME ? n.substring(0, MAX_NAME) : n;
      w.enabled = enabled;
      return w;
   }
}
