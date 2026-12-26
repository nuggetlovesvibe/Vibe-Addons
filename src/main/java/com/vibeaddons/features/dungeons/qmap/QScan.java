package com.vibeaddons.features.dungeons.qmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * The dungeon scanner behind the Dungeon Map, ported from quoi! (jcnlk, GPL-3.0, see LICENSE-GPL-3.0.txt), which is
 * itself a modified Odin (odtheking, BSD 3-Clause, see LICENSE-Odin-BSD-3.txt) with parts of NoammAddons (CC0).
 * Rooms come from the world (identified by a hash of their centre column against quoi!'s room table) and from the
 * hotbar map (room states, doors, rooms not loaded yet). Work is spread out: a chunk is scanned when it arrives, and
 * the catch-up pass skips columns already known to be empty.
 */
public final class QScan {
   public static final int START = -185;

   public enum Type { BLOOD, CHAMPION, ENTRANCE, FAIRY, NORMAL, PUZZLE, RARE, TRAP, UNKNOWN }

   public enum State { GREEN, CLEARED, FAILED, DISCOVERED, UNOPENED, UNDISCOVERED }

   public enum DoorType { BLOOD, NORMAL, WITHER, ENTRANCE, FAIRY }

   public record Data(String name, Type type, int[] cores, int crypts, int secrets, int trappedChests, String shape) {
      boolean identified() {
         return this.cores.length > 0;
      }

      Data withType(Type t) {
         return new Data(this.name, t, this.cores, this.crypts, this.secrets, this.trappedChests, this.shape);
      }
   }

   /** One 32x32 room cell, by its world corner. */
   public record Tile(int x, int z, int core) {
      /** Top-left of the cell on the map, in map units (a cell is 16 wide, 20 apart). */
      public int px() {
         return ((this.x + 185) >> 5) * 20;
      }

      public int pz() {
         return ((this.z + 185) >> 5) * 20;
      }
   }

   public static final class Room {
      public Data data;
      public State state = State.UNDISCOVERED;
      public final List<Tile> tiles = new ArrayList<>();
      Integer secretsFound;

      Room(Data data) {
         this.data = data;
      }

      public boolean identified() {
         return this.data.identified();
      }

      public String name() {
         return this.data.name();
      }

      public int secretsFound() {
         if (this.state == State.GREEN || this.identified() && this.data.secrets() == 0) {
            return this.data.secrets();
         }
         return this.secretsFound == null ? 0 : this.secretsFound;
      }

      boolean hasTile(int x, int z) {
         for (Tile t : this.tiles) {
            if (t.x() == x && t.z() == z) {
               return true;
            }
         }
         return false;
      }

      void updateState(int col, int roomCol) {
         if (col == 0 || this.state == State.GREEN && "Golden Oasis".equals(this.data.name())) {
            return;
         }
         Type type = this.data.type();
         State next = switch (col) {
            case 34 -> State.CLEARED;
            case 18 -> type == Type.BLOOD ? State.DISCOVERED : type == Type.PUZZLE ? State.FAILED : this.state;
            case 30 -> roomCol == 30 || type == Type.ENTRANCE ? State.DISCOVERED : State.GREEN;
            case 85, 119 -> State.UNOPENED;
            default -> this.state == State.GREEN || this.state == State.CLEARED || this.state == State.FAILED ? this.state : State.DISCOVERED;
         };
         if (next.ordinal() > this.state.ordinal() && type != Type.PUZZLE) {
            return;
         }
         this.state = next;
      }

      /** Where the room's text goes (top-left of a cell, in map units). */
      public int[] textPlacement() {
         if (this.tiles.isEmpty()) {
            return new int[]{0, 0};
         }
         if (this.tiles.size() == 3) {
            // L rooms: centre of the two cells side by side.
            for (Tile a : this.tiles) {
               for (Tile b : this.tiles) {
                  if (a != b && a.pz() == b.pz()) {
                     return new int[]{(a.px() + b.px()) / 2, a.pz()};
                  }
               }
            }
         }
         int minX = Integer.MAX_VALUE;
         int maxX = Integer.MIN_VALUE;
         int minZ = Integer.MAX_VALUE;
         int maxZ = Integer.MIN_VALUE;
         for (Tile t : this.tiles) {
            minX = Math.min(minX, t.px());
            maxX = Math.max(maxX, t.px());
            minZ = Math.min(minZ, t.pz());
            maxZ = Math.max(maxZ, t.pz());
         }
         return new int[]{(minX + maxX) / 2, (minZ + maxZ) / 2};
      }
   }

   public static final class Door {
      public final int x;
      public final int z;
      public DoorType type;
      public State state = State.UNDISCOVERED;
      public boolean mapLocked;

      Door(int x, int z, DoorType type) {
         this.x = x;
         this.z = z;
         this.type = type;
         this.mapLocked = type == DoorType.WITHER || type == DoorType.BLOOD;
      }

      /** Top-left on the map, in map units; doors are 4 x 4. */
      public int px() {
         int gx = (this.x + 185) >> 4;
         int even = gx % 2;
         return (gx >> 1) * 20 + even * 16 + (even ^ 1) * 6;
      }

      public int pz() {
         int gz = (this.z + 185) >> 4;
         int even = gz % 2;
         return (gz >> 1) * 20 + even * 16 + (even ^ 1) * 6;
      }

      void updateState(int col) {
         if (col == 0) {
            return;
         }
         this.state = col == 85 || col == 119 ? State.UNOPENED : State.DISCOVERED;
         this.mapLocked = this.type == DoorType.BLOOD || this.type == DoorType.WITHER && this.state == State.UNOPENED;
      }
   }

   /** A teammate on the map, in map units. */
   public static final class Mate {
      public final String name;
      public String clazz = "";
      public boolean dead;
      public boolean self;
      public float x = Float.NaN;
      public float z;
      public float yaw;
      public float drawX = Float.NaN;
      public float drawZ;
      public float drawYaw;
      private long drawnAt;
      /** How far the head is moved so it doesn't cover another one. */
      public float offX;
      public float offZ;
      int marker = -1;
      /** Their entity is loaded, so x and z are exact. */
      boolean loaded;
      /** When a position last came in (ms). */
      long seenAt;

      Mate(String name) {
         this.name = name;
      }
   }

   // ---------------------------------------------------------------- state

   private static final Map<Integer, Data> BY_CORE = new HashMap<>();
   public static final Object[] GRID = new Object[121];
   public static final Set<Room> ROOMS = new LinkedHashSet<>();
   public static final Set<Door> DOORS = new LinkedHashSet<>();
   private static final Map<String, Room> UNIQUE = new HashMap<>();
   public static final List<Mate> MATES = new ArrayList<>();
   /** Teammates (yourself included) in the order Hypixel sends their map markers. */
   private static final List<String> ORDER = new ArrayList<>();
   private static List<String> tabOrder = List.of();
   private static int wrongOrderTicks;
   private static int markersSeen;
   private static int reorders;
   /** No position for this long (ms): off the map rather than somewhere they no longer are. */
   private static final long STALE = 1500L;
   public static Room currentRoom;
   public static Room mimicRoom;
   public static final List<BlockPos> MIMIC_CHESTS = new ArrayList<>();
   public static boolean mimicKilled;
   /** Columns whose loaded chunk has nothing built there: not scanned again until the chunk reloads. */
   private static final boolean[] EMPTY = new boolean[121];
   /** Columns with a room the table doesn't know yet: wait before hashing it again. */
   private static final long[] RETRY = new long[121];
   private static final int[] EMPTY_TRIES = new int[121];
   private static final int SCAN_BUDGET = 8;
   private static int cursor;

   // Map layout (hotbar map pixels).
   public static int startX = -1;
   public static int startZ = -1;
   public static int roomSize = 16;
   public static int mapW = 6;
   public static int mapH = 6;
   private static boolean layoutDetected;

   private static ClientLevel level;
   private static int ticks;
   public static BooleanSupplier wanted = () -> false;
   private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
   private static final Pattern ROOM_SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
   private static final String[] MIMIC_DEAD = {"mimic dead", "mimic killed", "$skytils-dungeon-score-mimic$", "child destroyed!",
      "mimic obliterated!", "you charmed a mimic"};

   private QScan() {
   }

   public static boolean ready() {
      return startX >= 0 || !ROOMS.isEmpty();
   }

   private static boolean active() {
      return wanted.getAsBoolean() && Dungeon.inDungeon() && !Dungeon.inBoss();
   }

   public static void init() {
      loadRooms();
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            tick(mc);
         } catch (Throwable ignored) {
         }
      });
      ClientChunkEvents.CHUNK_LOAD.register((lvl, chunk) -> {
         try {
            if (lvl != level || !active()) {
               return;
            }
            int x = chunk.getPos().x() + 12;
            int z = chunk.getPos().z() + 12;
            if (x >= 0 && x <= 10 && z >= 0 && z <= 10) {
               EMPTY[z * 11 + x] = false;
               EMPTY_TRIES[z * 11 + x] = 0;
               RETRY[z * 11 + x] = 0L;
               scanGridTile(x, z, chunk);
            }
         } catch (Throwable ignored) {
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((msg, overlay) -> {
         String s = Skyblock.strip(msg.getString());
         if (overlay) {
            Room r = currentRoom;
            if (r != null && r.identified()) {
               Matcher m = ROOM_SECRETS.matcher(s);
               if (m.find()) {
                  r.secretsFound = Integer.parseInt(m.group(1));
               }
            }
            return;
         }
         if (!mimicKilled) {
            String low = s.toLowerCase(Locale.ROOT);
            for (String k : MIMIC_DEAD) {
               if (low.contains(k)) {
                  mimicKilled = true;
                  return;
               }
            }
         }
      });
   }

   private static void loadRooms() {
      try (InputStream in = QScan.class.getResourceAsStream("/assets/vibeaddons/quoi_rooms.json")) {
         JsonArray arr = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
         for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            JsonArray cs = o.has("cores") ? o.getAsJsonArray("cores") : new JsonArray();
            int[] cores = new int[cs.size()];
            for (int i = 0; i < cores.length; i++) {
               cores[i] = cs.get(i).getAsInt();
            }
            Type type;
            try {
               type = Type.valueOf(o.get("type").getAsString());
            } catch (Throwable t) {
               type = Type.NORMAL;
            }
            Data d = new Data(o.get("name").getAsString(), type, cores, intOr(o, "crypts"),
               o.has("maxSecrets") ? intOr(o, "maxSecrets") : intOr(o, "secrets"), intOr(o, "trappedChests"),
               o.has("shape") ? o.get("shape").getAsString() : "1x1");
            for (int c : cores) {
               BY_CORE.put(c, d);
            }
         }
      } catch (Throwable t) {
         org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("[Vibe Addons] Dungeon Map room table failed to load", t);
      }
   }

   private static int intOr(JsonObject o, String k) {
      return o.has(k) ? o.get(k).getAsInt() : 0;
   }

   public static void reset() {
      Arrays.fill(GRID, null);
      ROOMS.clear();
      DOORS.clear();
      UNIQUE.clear();
      MATES.clear();
      ORDER.clear();
      tabOrder = List.of();
      wrongOrderTicks = 0;
      reorders = 0;
      Arrays.fill(EMPTY, false);
      Arrays.fill(EMPTY_TRIES, 0);
      Arrays.fill(RETRY, 0L);
      cursor = 0;
      currentRoom = null;
      mimicRoom = null;
      MIMIC_CHESTS.clear();
      mimicKilled = false;
      startX = -1;
      startZ = -1;
      roomSize = 16;
      mapW = 6;
      mapH = 6;
      layoutDetected = false;
   }

   private static void tick(Minecraft mc) {
      if (mc.level != level) {
         level = mc.level;
         reset();
      }
      if (mc.level == null || mc.player == null || !active()) {
         return;
      }
      ticks++;
      initFloor(Dungeon.floor());
      if (ticks % 5 == 0 || MATES.isEmpty()) {
         updateMates(mc);
      }
      MapItemSavedData map = hotbarMap(mc);
      if (map != null && ticks % 4 == 0) {
         updateColours(map.colors, Dungeon.floor());
      }
      placeMates(mc, map);
      scanDungeon(mc.level);
      if (ticks % 20 == 0 && mimicRoom == null && !mimicKilled && Dungeon.floor() > 5) {
         scanMimic(mc.level);
      }
      Room r = roomAt(mc.player.getX(), mc.player.getZ());
      currentRoom = r != null && r.identified() ? r : null;
   }

   // ---------------------------------------------------------------- world scan

   private static void scanDungeon(ClientLevel lvl) {
      int budget = SCAN_BUDGET;
      long now = System.currentTimeMillis();
      for (int n = 0; n < 121; n++) {
         int idx = (cursor + n) % 121;
         if (EMPTY[idx] || now < RETRY[idx] || known(idx)) {
            continue;
         }
         int x = idx % 11;
         int z = idx / 11;
         LevelChunk chunk = lvl.getChunkSource().getChunk(START + x * 16 >> 4, START + z * 16 >> 4, false);
         if (chunk == null) {
            continue;
         }
         if (budget-- <= 0) {
            cursor = idx;
            return;
         }
         scanGridTile(x, z, chunk);
      }
      cursor = 0;
   }

   /** Already fully scanned: a door or connector, or a room cell with its core hashed. */
   private static boolean known(int idx) {
      Object o = GRID[idx];
      if (o == null) {
         return false;
      }
      int x = idx % 11;
      int z = idx / 11;
      if (x % 2 != 0 || z % 2 != 0 || !(o instanceof Room r)) {
         return true;
      }
      int wx = START + x * 16;
      int wz = START + z * 16;
      for (Tile t : r.tiles) {
         if (t.x() == wx && t.z() == wz && t.core() != 0) {
            return true;
         }
      }
      return false;
   }

   private static void scanGridTile(int x, int z, LevelChunk chunk) {
      int idx = z * 11 + x;
      if (known(idx)) {
         return;
      }
      int wx = START + x * 16;
      int wz = START + z * 16;
      int height = topOfRoom(wx, wz, chunk);
      if (height <= 0) {
         // A chunk can arrive before its blocks: retry a while before giving up on the column.
         if (++EMPTY_TRIES[idx] >= 15) {
            EMPTY[idx] = true;
         } else {
            RETRY[idx] = System.currentTimeMillis() + 1000L;
         }
         return;
      }
      Object t = scanTile(wx, wz, x, z, height, chunk);
      if (t != null) {
         GRID[idx] = t;
      } else if (x % 2 == 0 && z % 2 == 0) {
         RETRY[idx] = System.currentTimeMillis() + 1000L;
      }
   }

   private static Object scanTile(int x, int z, int col, int row, int height, LevelChunk chunk) {
      boolean rowEven = row % 2 == 0;
      boolean colEven = col % 2 == 0;
      if (rowEven && colEven) {
         int legacy = core(x, z, chunk, height);
         int c = BY_CORE.containsKey(legacy) ? legacy : core(x, z, chunk, -1);
         Data d = BY_CORE.get(c);
         return d == null ? null : addWorldRoom(x, z, d, c);
      }
      if (!rowEven && !colEven) {
         Object o = GRID[(row - 1) * 11 + col - 1];
         return o instanceof Room r && "2x2".equals(r.data.shape()) ? r : null;
      }
      if (height == 73 || height == 74 || height == 81 || height == 82) {
         Block b = chunk.getBlockState(POS.set(x, 69, z)).getBlock();
         DoorType type = b == Blocks.COAL_BLOCK ? DoorType.WITHER
            : b == Blocks.DYED_TERRACOTTA.red() ? DoorType.BLOOD
            : b == Blocks.INFESTED_CHISELED_STONE_BRICKS ? DoorType.ENTRANCE : DoorType.NORMAL;
         Door door = new Door(x, z, type);
         DOORS.add(door);
         return door;
      }
      // Connection between cells of one big room (or the entrance's doorway).
      int i = rowEven ? row * 11 + (col - 1) : (row - 1) * 11 + col;
      if (i >= 0 && i <= 120 && GRID[i] instanceof Room r) {
         if (r.data.type() == Type.ENTRANCE) {
            Door door = new Door(x, z, DoorType.NORMAL);
            DOORS.add(door);
            return door;
         }
         return r;
      }
      return null;
   }

   /** The bundled list's name for the room whose centre is at x/z, straight from its blocks, or null. Works with the map off. */
   public static String nameAt(ClientLevel lvl, int x, int z) {
      LevelChunk chunk = lvl.getChunkSource().getChunk(x >> 4, z >> 4, false);
      if (chunk == null) {
         return null;
      }
      int height = topOfRoom(x, z, chunk);
      if (height <= 0) {
         return null;
      }
      Data d = BY_CORE.get(core(x, z, chunk, height));
      if (d == null) {
         d = BY_CORE.get(core(x, z, chunk, -1));
      }
      return d == null ? null : d.name();
   }

   private static Room addWorldRoom(int x, int z, Data data, int core) {
      int index = (z - START) / 16 * 11 + (x - START) / 16;
      Room existing = GRID[index] instanceof Room r ? r : null;
      Room room = UNIQUE.get(data.name());
      if (room == null) {
         if (existing != null && !existing.identified()) {
            room = existing;
         } else {
            room = new Room(data);
            ROOMS.add(room);
         }
         UNIQUE.put(data.name(), room);
      }
      if (existing != null && existing != room) {
         merge(room, existing);
      }
      if (!room.identified()) {
         room.data = data;
      }
      room.tiles.removeIf(t -> t.x() == x && t.z() == z);
      room.tiles.add(new Tile(x, z, core));
      GRID[index] = room;
      return room;
   }

   private static void merge(Room room, Room other) {
      for (Tile t : other.tiles) {
         Tile have = null;
         for (Tile r : room.tiles) {
            if (r.x() == t.x() && r.z() == t.z()) {
               have = r;
            }
         }
         if (have == null || have.core() == 0 && t.core() != 0) {
            room.tiles.remove(have);
            room.tiles.add(t);
         }
      }
      if (other.state.ordinal() < room.state.ordinal()) {
         room.state = other.state;
      }
      if (other.secretsFound != null && (room.secretsFound == null || other.secretsFound > room.secretsFound)) {
         room.secretsFound = other.secretsFound;
      }
      for (int i = 0; i < GRID.length; i++) {
         if (GRID[i] == other) {
            GRID[i] = room;
         }
      }
      UNIQUE.replaceAll((k, v) -> v == other ? room : v);
      ROOMS.remove(other);
      if (mimicRoom == other) {
         mimicRoom = room;
      }
      if (currentRoom == other) {
         currentRoom = room;
      }
   }

   private static int topOfRoom(int x, int z, LevelChunk chunk) {
      for (int y = 160; y >= 12; y--) {
         BlockState s = chunk.getBlockState(POS.set(x, y, z));
         if (!s.isAir()) {
            return s.is(Blocks.GOLD_BLOCK) ? y - 1 : y;
         }
      }
      return 0;
   }

   /** Hash of the room's centre column, top to bottom (the room table's key). height < 0: find the top here. */
   private static int core(int x, int z, LevelChunk chunk, int height) {
      StringBuilder sb = new StringBuilder(1024);
      int top = height >= 0 ? Math.clamp(height, 11, 140) : 140;
      for (int i = 0; i < 140 - top; i++) {
         sb.append('0');
      }
      boolean found = height >= 0;
      int bedrock = 0;
      for (int y = top; y >= 12; y--) {
         BlockState s = chunk.getBlockState(POS.set(x, y, z));
         Block b = s.getBlock();
         if (!found) {
            if (!s.isAir() && b != Blocks.GOLD_BLOCK) {
               found = true;
            } else {
               sb.append('0');
               continue;
            }
         }
         if (b == Blocks.AIR && bedrock >= 2 && y < 69) {
            for (int i = 0; i < y - 11; i++) {
               sb.append('0');
            }
            break;
         }
         if (b == Blocks.BEDROCK) {
            bedrock++;
         } else {
            bedrock = 0;
            if (b == Blocks.OAK_PLANKS || b == Blocks.TRAPPED_CHEST || b == Blocks.CHEST) {
               continue;
            }
         }
         sb.append(b);
      }
      return sb.toString().hashCode();
   }

   public static Room roomAt(double x, double z) {
      int gx = (int)Math.floor((x + 201) / 32);
      int gz = (int)Math.floor((z + 201) / 32);
      if (gx < 0 || gx > 5 || gz < 0 || gz > 5) {
         return null;
      }
      return GRID[gz * 22 + gx * 2] instanceof Room r ? r : null;
   }

   /** An extra trapped chest beyond what the room normally has is the Mimic. */
   private static void scanMimic(ClientLevel lvl) {
      Map<Room, List<BlockPos>> byRoom = new HashMap<>();
      for (int cx = -13; cx <= 0; cx++) {
         for (int cz = -13; cz <= 0; cz++) {
            LevelChunk chunk = lvl.getChunkSource().getChunk(cx, cz, false);
            if (chunk == null) {
               continue;
            }
            for (BlockEntity be : chunk.getBlockEntities().values()) {
               if (!be.getBlockState().is(Blocks.TRAPPED_CHEST)) {
                  continue;
               }
               BlockPos p = be.getBlockPos();
               Room r = roomAt(p.getX(), p.getZ());
               if (r == null || !r.identified() || r.data.type() == Type.TRAP) {
                  continue;
               }
               List<BlockPos> list = byRoom.computeIfAbsent(r, k -> new ArrayList<>());
               list.add(p.immutable());
               if (list.size() > r.data.trappedChests()) {
                  mimicRoom = r;
                  MIMIC_CHESTS.clear();
                  MIMIC_CHESTS.addAll(list);
                  return;
               }
            }
         }
      }
   }

   // ---------------------------------------------------------------- hotbar map

   private static void initFloor(int floor) {
      if (startX >= 0 || floor < 0) {
         return;
      }
      roomSize = floor <= 3 ? 18 : 16;
      startX = switch (floor) {
         case 0, 1 -> 22;
         case 2, 3 -> 11;
         default -> 5;
      };
      startZ = switch (floor) {
         case 0 -> 22;
         case 1, 2, 3 -> 11;
         case 4 -> 16;
         default -> 5;
      };
      int[] size = switch (floor) {
         case 0 -> new int[]{4, 4};
         case 1 -> new int[]{4, 5};
         case 2, 3 -> new int[]{5, 5};
         case 4 -> new int[]{6, 5};
         default -> new int[]{6, 6};
      };
      mapW = size[0];
      mapH = size[1];
   }

   private static MapItemSavedData hotbarMap(Minecraft mc) {
      ItemStack st = mc.player.getInventory().getItem(8);
      MapId id = st.get(DataComponents.MAP_ID);
      MapItemSavedData data = id == null ? null : mc.level.getMapData(id);
      return data == null || data.colors == null ? null : data;
   }

   private static int gap() {
      return roomSize + 4;
   }

   private static void updateColours(byte[] colours, int floor) {
      if (colours.length != 128 * 128 || colours[0] != 0) {
         return;
      }
      if (!layoutDetected && !initLayout(colours, floor) && startX < 0) {
         return;
      }
      int gap = gap();
      int half = roomSize / 2;
      Type[] types = new Type[36];
      int[] roomCols = new int[36];
      int[] centreCols = new int[36];
      for (int z = 0; z < mapH; z++) {
         for (int x = 0; x < mapW; x++) {
            int index = z * 6 + x;
            int px = startX + x * gap;
            int pz = startZ + z * gap;
            roomCols[index] = pixel(colours, px, pz);
            types[index] = typeFromMap(roomCols[index]);
            centreCols[index] = pixel(colours, px + half, pz + half);
            if (x + 1 < mapW) {
               int door = pixel(colours, px + roomSize + 2, pz + half);
               if (door != 0 && pixel(colours, px + roomSize + 2, pz + half - 4) == 0) {
                  addMapDoor(z * 22 + x * 2 + 1, door);
               }
            }
            if (z + 1 < mapH) {
               int door = pixel(colours, px + half, pz + roomSize + 2);
               if (door != 0 && pixel(colours, px + half - 4, pz + roomSize + 2) == 0) {
                  addMapDoor(z * 22 + x * 2 + 11, door);
               }
            }
         }
      }
      boolean[] visited = new boolean[36];
      int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
      for (int index = 0; index < 36; index++) {
         Type type = types[index];
         if (type == null || visited[index]) {
            continue;
         }
         // Cells of one room are joined on the map by a bridge of colour.
         List<Integer> segments = new ArrayList<>();
         java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
         queue.add(index);
         visited[index] = true;
         while (!queue.isEmpty()) {
            int cur = queue.removeFirst();
            segments.add(cur);
            int x = cur % 6;
            int z = cur / 6;
            for (int[] d : dirs) {
               int nx = x + d[0];
               int nz = z + d[1];
               if (nx < 0 || nx >= mapW || nz < 0 || nz >= mapH) {
                  continue;
               }
               int next = nz * 6 + nx;
               if (visited[next] || types[next] != type) {
                  continue;
               }
               int bx = startX + Math.min(x, nx) * gap + (d[0] == 0 ? 0 : roomSize + 2);
               int bz = startZ + Math.min(z, nz) * gap + (d[1] == 0 ? 0 : roomSize + 2);
               if (pixel(colours, bx, bz) == 0) {
                  continue;
               }
               visited[next] = true;
               queue.add(next);
            }
         }
         List<Integer> cells = new ArrayList<>();
         for (int s : segments) {
            cells.add(s / 6 * 22 + s % 6 * 2);
         }
         Room room = addMapRoom(cells, type);
         int marked = segments.getFirst();
         int best = Integer.MAX_VALUE;
         for (int s : segments) {
            int c = centreCols[s];
            int rank = c == 30 && type != Type.ENTRANCE ? 0 : c == 18 && type == Type.PUZZLE ? 1 : c == 34 ? 2 : 3;
            if (rank < best) {
               best = rank;
               marked = s;
            }
         }
         room.updateState(centreCols[marked], roomCols[marked]);
      }
      for (int z = 0; z <= 10; z++) {
         for (int x = 0; x <= 10; x++) {
            if (x % 2 == z % 2) {
               continue;
            }
            int a = z * 11 + x - (x % 2 != 0 ? 1 : 11);
            int b = z * 11 + x + (x % 2 != 0 ? 1 : 11);
            if (a < 0 || b > 120) {
               continue;
            }
            if (GRID[a] instanceof Room l && GRID[b] == l) {
               GRID[z * 11 + x] = l;
            }
         }
      }
      for (int z = 1; z <= 9; z += 2) {
         for (int x = 1; x <= 9; x += 2) {
            if (GRID[(z - 1) * 11 + x - 1] instanceof Room r && GRID[(z - 1) * 11 + x + 1] == r
               && GRID[(z + 1) * 11 + x - 1] == r && GRID[(z + 1) * 11 + x + 1] == r) {
               GRID[z * 11 + x] = r;
            }
         }
      }
   }

   private static int pixel(byte[] c, int x, int z) {
      return x >= 0 && x <= 127 && z >= 0 && z <= 127 ? c[z * 128 + x] & 255 : 0;
   }

   private static Type typeFromMap(int c) {
      return switch (c) {
         case 18 -> Type.BLOOD;
         case 30 -> Type.ENTRANCE;
         case 62 -> Type.TRAP;
         case 63 -> Type.NORMAL;
         case 66 -> Type.PUZZLE;
         case 74 -> Type.CHAMPION;
         case 82 -> Type.FAIRY;
         case 85, 119 -> Type.UNKNOWN;
         default -> null;
      };
   }

   /** Finds the entrance room on the map to learn where the grid starts and how big rooms are. */
   private static boolean initLayout(byte[] colours, int floor) {
      for (int z = 0; z < 128; z++) {
         int x = 0;
         while (x < 128) {
            if (colours[z * 128 + x] != 30) {
               x++;
               continue;
            }
            int start = x;
            while (x < 128 && colours[z * 128 + x] == 30) {
               x++;
            }
            int len = x - start;
            if (len != 16 && len != 18) {
               continue;
            }
            roomSize = len;
            int gap = gap();
            int sx = start % gap == 0 ? 22 : start % gap;
            int sz = z % gap == 0 ? 22 : z % gap;
            startX = sx;
            startZ = sz;
            layoutDetected = true;
            switch (floor) {
               case 0 -> {
                  mapW = 4;
                  mapH = 4;
               }
               case 1 -> {
                  mapW = 4;
                  mapH = 5;
               }
               case 2, 3 -> {
                  mapW = 5;
                  mapH = 5;
               }
               default -> {
                  mapW = sx == 5 ? 6 : 5;
                  mapH = sz == 5 ? 6 : 5;
               }
            }
            return true;
         }
      }
      return false;
   }

   private static Room addMapRoom(List<Integer> indices, Type type) {
      List<Room> existing = new ArrayList<>();
      for (int i : indices) {
         if (GRID[i] instanceof Room r && !existing.contains(r)) {
            existing.add(r);
         }
      }
      Room room = null;
      for (Room r : existing) {
         if (r.identified()) {
            room = r;
            break;
         }
      }
      if (room == null && !existing.isEmpty()) {
         room = existing.getFirst();
      }
      if (room == null) {
         room = new Room(new Data("Unknown", type, new int[0], 0, 0, 0, "1x1"));
         ROOMS.add(room);
      }
      for (Room r : existing) {
         if (r != room) {
            merge(room, r);
         }
      }
      if (!room.identified() && room.data.type() != type) {
         room.data = room.data.withType(type);
      }
      for (int i : indices) {
         int x = START + i % 11 * 16;
         int z = START + i / 11 * 16;
         if (!room.hasTile(x, z)) {
            room.tiles.add(new Tile(x, z, 0));
         }
         GRID[i] = room;
      }
      return room;
   }

   private static void addMapDoor(int index, int colour) {
      DoorType type = switch (colour) {
         case 119 -> DoorType.WITHER;
         case 18 -> DoorType.BLOOD;
         case 30 -> DoorType.ENTRANCE;
         case 82 -> DoorType.FAIRY;
         default -> DoorType.NORMAL;
      };
      Door door;
      if (GRID[index] instanceof Door d) {
         door = d;
      } else {
         door = new Door(START + index % 11 * 16, START + index / 11 * 16, type);
         GRID[index] = door;
         DOORS.add(door);
      }
      door.type = type;
      door.updateState(colour);
   }

   // ---------------------------------------------------------------- players

   /** World position → map units. */
   public static float worldX(double x) {
      return (float)((x - START) * 20 / 32 + 8);
   }

   public static float worldZ(double z) {
      return (float)((z - START) * 20 / 32 + 8);
   }

   private static AbstractClientPlayer find(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (p.getName().getString().equals(name)) {
            return p;
         }
      }
      return null;
   }

   private static void updateMates(Minecraft mc) {
      Map<String, Dungeon.Teammate> team = new HashMap<>();
      List<String> names = new ArrayList<>();
      boolean anyDead = false;
      for (Dungeon.Teammate t : Dungeon.teammates()) {
         names.add(t.name());
         team.put(t.name(), t);
         anyDead |= t.dead();
      }
      // The order is settled while everyone is alive, so a death can't shuffle it.
      if (!anyDead && !names.equals(tabOrder)) {
         tabOrder = names;
         ORDER.clear();
      }
      ORDER.retainAll(names);
      for (String n : names) {
         if (!ORDER.contains(n)) {
            ORDER.add(n);
         }
      }
      String me = mc.player.getName().getString();
      Map<String, Mate> old = new HashMap<>();
      for (Mate m : MATES) {
         old.put(m.name, m);
      }
      MATES.clear();
      for (String n : ORDER) {
         Dungeon.Teammate t = team.get(n);
         Mate m = old.containsKey(n) ? old.get(n) : new Mate(n);
         m.dead = t.dead();
         if (!t.clazz().isEmpty()) {
            m.clazz = t.clazz();
         }
         m.self = n.equals(me);
         MATES.add(m);
      }
   }

   /** Puts everyone on the map: loaded players at their real position, the rest at their map marker. */
   private static void placeMates(Minecraft mc, MapItemSavedData data) {
      long now = System.currentTimeMillis();
      for (Mate m : MATES) {
         AbstractClientPlayer e = m.dead ? null : m.self ? mc.player : find(mc, m.name);
         m.loaded = e != null && e.isAlive();
         if (m.loaded) {
            m.x = worldX(e.getX());
            m.z = worldZ(e.getZ());
            m.yaw = e.getYRot();
            m.seenAt = now;
         }
      }
      if (data != null) {
         readDecorations(data, now);
      }
      for (Mate m : MATES) {
         if (m.dead || now - m.seenAt > STALE) {
            m.x = Float.NaN;
            m.drawX = Float.NaN;
         }
      }
   }

   private static void readDecorations(MapItemSavedData data, long now) {
      Map<String, MapDecoration> decos = data.decorations;
      if (decos == null || startX < 0) {
         return;
      }
      List<Mate> living = new ArrayList<>();
      float[] self = null;
      for (Mate m : MATES) {
         if (m.self) {
            self = m.loaded ? new float[]{m.x, m.z} : null;
         } else if (!m.dead) {
            living.add(m);
         }
      }
      int gap = gap();
      List<MapDecoration> found = new ArrayList<>();
      for (MapDecoration d : decos.values()) {
         if (d.type().value() != MapDecorationTypes.FRAME.value()) { // the frame is you
            found.add(d);
         }
      }
      float[][] markers = new float[found.size()][];
      for (int i = 0; i < markers.length; i++) {
         float x = (found.get(i).x() + 128) / 2.0F - startX - roomSize / 2.0F;
         float z = (found.get(i).y() + 128) / 2.0F - startZ - roomSize / 2.0F;
         markers[i] = new float[]{x * 20 / gap + 8, z * 20 / gap + 8};
      }
      float[][] refs = new float[living.size()][];
      float[][] loaded = new float[living.size()][];
      for (int i = 0; i < refs.length; i++) {
         Mate m = living.get(i);
         refs[i] = Float.isNaN(m.x) ? null : new float[]{m.x, m.z};
         loaded[i] = m.loaded ? refs[i] : null;
      }
      int[] match = MarkerMatch.corrected(markers, loaded, self);
      if (match == null) {
         wrongOrderTicks = 0;
         match = MarkerMatch.inOrder(markers, refs);
      } else if (++wrongOrderTicks < 20) {
         match = MarkerMatch.inOrder(markers, refs);
      } else {
         wrongOrderTicks = 0;
         reorder(living, match);
         reorders++;
      }
      markersSeen = markers.length;
      for (int i = 0; i < match.length; i++) {
         Mate m = living.get(i);
         m.marker = match[i];
         if (match[i] < 0 || m.loaded) {
            continue;
         }
         m.x = markers[match[i]][0];
         m.z = markers[match[i]][1];
         m.yaw = found.get(match[i]).rot() * 22.5F;
         m.seenAt = now;
      }
   }

   /** Keeps a corrected order: living teammate i owns marker match[i]. */
   private static void reorder(List<Mate> living, int[] match) {
      int[] places = new int[match.length];
      for (int i = 0; i < places.length; i++) {
         places[i] = ORDER.indexOf(living.get(i).name);
      }
      for (int i = 0; i < places.length; i++) {
         ORDER.set(places[match[i]], living.get(i).name);
      }
      MATES.sort(java.util.Comparator.comparingInt(m -> ORDER.indexOf(m.name)));
   }

   /** Smoothed map position for drawing: x, z, yaw; null if not placed yet. */
   public static float[] drawPos(Mate m) {
      if (Float.isNaN(m.x)) {
         return null;
      }
      long now = System.nanoTime();
      float t = 1.0F - (float)Math.exp((m.drawnAt - now) / 60_000_000.0);
      m.drawnAt = now;
      // First time, or a leap (further than anyone runs between updates): go straight there.
      if (Float.isNaN(m.drawX) || Math.hypot(m.x - m.drawX, m.z - m.drawZ) > 16.0) {
         m.drawX = m.x;
         m.drawZ = m.z;
         m.drawYaw = m.yaw;
      } else {
         m.drawX += (m.x - m.drawX) * t;
         m.drawZ += (m.z - m.drawZ) * t;
         float dy = ((m.yaw - m.drawYaw) % 360.0F + 540.0F) % 360.0F - 180.0F;
         m.drawYaw += dy * t;
      }
      return new float[]{m.drawX, m.drawZ, m.drawYaw};
   }

   /** Eases every teammate's head towards a spot where it covers nobody else's. Call once their drawPos is current. */
   public static void spread(List<Mate> mates, float min, float ease) {
      List<float[]> points = new ArrayList<>();
      for (Mate m : mates) {
         points.add(new float[]{m.drawX, m.drawZ});
      }
      HeadLayout.spread(points, min);
      for (int i = 0; i < points.size(); i++) {
         Mate m = mates.get(i);
         m.offX += (points.get(i)[0] - m.drawX - m.offX) * ease;
         m.offZ += (points.get(i)[1] - m.drawZ - m.offZ) * ease;
      }
   }

   /** For /vibe dungeondebug: who has which map marker. */
   public static String describeMates() {
      StringBuilder sb = new StringBuilder("tab order " + tabOrder + ", markers " + markersSeen + ", order fixes " + reorders);
      for (Mate m : MATES) {
         sb.append(" | ").append(m.name).append(m.self ? " (you)" : " #" + m.marker).append(m.dead ? " dead" : "")
            .append(m.loaded ? " loaded " : " marker ").append(Math.round(m.x)).append(',').append(Math.round(m.z));
      }
      return sb.toString();
   }

   public static Mate mate(String name) {
      for (Mate m : MATES) {
         if (m.name.equalsIgnoreCase(name)) {
            return m;
         }
      }
      return null;
   }
}
