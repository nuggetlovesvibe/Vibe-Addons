package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;

/**
 * Waypoints made with the Dungeon Waypoints editor, by room name. Positions are relative to the room's marked corner with
 * its rotation undone, so they land on the same block wherever the room spawns and whichever way it faces.
 */
public final class WaypointStore {
   private static final String FILE = "dungeonwaypoints-rooms";
   private static WaypointStore instance;

   public Map<String, List<Waypoint>> rooms = new TreeMap<>();

   public static final class Waypoint {
      public int x;
      public int y;
      public int z;
      public String name = "";
      public boolean enabled = true;
      public boolean showNumber = true;
      public boolean showName = true;
      /** Uses {@link #color} instead of the module's colours. */
      public boolean ownColor;
      public int color = 13;

      BlockPos rel() {
         return new BlockPos(this.x, this.y, this.z);
      }
   }

   /** Where a room is in this run: its corner and rotation. Boss rooms never move, so theirs is the world's own origin. */
   record Place(String room, BlockPos corner, int rotation) {
      BlockPos toWorld(BlockPos rel) {
         return DungeonScan.realCoord(rel, this.corner, 360 - this.rotation);
      }

      BlockPos toRoom(BlockPos world) {
         return DungeonScan.rotate(world.offset(-this.corner.getX(), 0, -this.corner.getZ()), this.rotation);
      }
   }

   static WaypointStore get() {
      if (instance == null) {
         instance = JsonConfig.load(FILE, WaypointStore.class, WaypointStore::new);
         instance.clean();
      }
      return instance;
   }

   static void save() {
      JsonConfig.save(FILE, get());
   }

   /** Drops what a hand-edited file may have broken. */
   void clean() {
      Map<String, List<Waypoint>> ok = new TreeMap<>();
      if (this.rooms != null) {
         this.rooms.forEach((room, list) -> {
            if (list != null) {
               List<Waypoint> l = new ArrayList<>(list);
               l.removeIf(w -> w == null);
               l.forEach(w -> w.name = w.name == null ? "" : w.name);
               if (!l.isEmpty()) {
                  ok.put(room, l);
               }
            }
         });
      }
      this.rooms = ok;
   }

   List<Waypoint> in(String room) {
      return this.rooms.getOrDefault(room, List.of());
   }

   Waypoint at(Place place, BlockPos world) {
      BlockPos rel = place.toRoom(world);
      for (Waypoint w : this.in(place.room())) {
         if (w.rel().equals(rel)) {
            return w;
         }
      }
      return null;
   }

   /** Adds a waypoint on a block. Returns its number in the room. */
   int add(Place place, BlockPos world) {
      BlockPos rel = place.toRoom(world);
      Waypoint w = new Waypoint();
      w.x = rel.getX();
      w.y = rel.getY();
      w.z = rel.getZ();
      List<Waypoint> list = this.rooms.computeIfAbsent(place.room(), k -> new ArrayList<>());
      list.add(w);
      return list.size();
   }

   /** Adds waypoints to a room, except on blocks that already have one. Returns how many were added. */
   int merge(String room, List<Waypoint> more) {
      List<Waypoint> list = this.rooms.computeIfAbsent(room, k -> new ArrayList<>());
      java.util.Set<BlockPos> taken = new java.util.HashSet<>();
      list.forEach(w -> taken.add(w.rel()));
      int added = 0;
      for (Waypoint w : more) {
         if (taken.add(w.rel())) {
            list.add(w);
            added++;
         }
      }
      if (list.isEmpty()) {
         this.rooms.remove(room);
      }
      return added;
   }

   void remove(String room, Waypoint w) {
      List<Waypoint> list = this.rooms.get(room);
      if (list != null) {
         list.remove(w);
         if (list.isEmpty()) {
            this.rooms.remove(room);
         }
      }
   }

   /** A waypoint's number (from 1) is its place in the room's list. */
   int number(String room, Waypoint w) {
      return this.in(room).indexOf(w) + 1;
   }

   void renumber(String room, Waypoint w, int number) {
      List<Waypoint> list = this.rooms.get(room);
      if (list != null && list.remove(w)) {
         list.add(Math.clamp(number - 1, 0, list.size()), w);
      }
   }
}
