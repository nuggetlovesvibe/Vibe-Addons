package com.vibeaddons.features.dungeons.map;

import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Live model of the current dungeon for the Dungeon Map, Map Leap and Secret Waypoints: an 11x11 grid of rooms, doors and
 * connectors, built from the hotbar map (layout, room types, cleared state) and from the world (which room each one is,
 * from its blocks), plus where every teammate is. Approach from NoammAddons' dungeon map
 * (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class DungeonScan {
   public static final int START_X = -185;
   public static final int START_Z = -185;
   public static final int ROOM = 32;
   public static final int HALF = 15;
   private static final int[][] CLAY_CORNERS = {{-HALF, -HALF}, {HALF, -HALF}, {HALF, HALF}, {-HALF, HALF}};
   private static final Pattern TAB = Pattern.compile("^\\[\\d+] (?:\\[[^]]+] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");
   private static final Pattern ROOM_SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
   private static final Set<String> IGNORED_CORE = Set.of("minecraft:chest", "minecraft:trapped_chest", "minecraft:piston_head",
      "minecraft:moving_piston", "minecraft:water", "minecraft:lava", "minecraft:fire", "minecraft:soul_fire");

   /** In the order a room can move through. */
   public enum State {
      GREEN, CLEARED, DISCOVERED, FAILED, UNOPENED, UNDISCOVERED
   }

   public enum Door {
      BLOOD, WITHER, NORMAL, ENTRANCE;

      static Door fromMapColor(int c) {
         return switch (c) {
            case 18 -> BLOOD;
            case 30 -> ENTRANCE;
            case 119 -> WITHER;
            case 74, 82, 66, 62, 85, 63 -> NORMAL;
            default -> null;
         };
      }
   }

   /** One cell of the grid: a room part (room / separator) or a door. */
   public static final class Tile {
      public final int x;
      public final int z;
      public final boolean door;
      public Door doorType;
      public RoomDb.Room data;
      public State state = State.UNDISCOVERED;
      public boolean separator;
      public boolean opened;
      public Unique unique;

      Tile(int x, int z, boolean door) {
         this.x = x;
         this.z = z;
         this.door = door;
      }

      static Tile room(int x, int z, RoomDb.Room data) {
         Tile t = new Tile(x, z, false);
         t.data = data;
         return t;
      }

      static Tile door(int x, int z, Door type) {
         Tile t = new Tile(x, z, true);
         t.doorType = type;
         return t;
      }

      int row() {
         return (this.z - START_Z) / (ROOM >> 1);
      }

      int column() {
         return (this.x - START_X) / (ROOM >> 1);
      }

      /** Keep what was known about the tile this one replaces. */
      Tile inherit(Tile prev) {
         if (prev == null || prev.door != this.door) {
            return this;
         }
         if (!this.door && prev.data != null && this.data != null && !prev.data.name().equals(this.data.name())) {
            return this;
         }
         if (this.door) {
            this.opened = prev.opened;
         }
         this.state = prev.state;
         return this;
      }
   }

   /** A whole room (all its tiles), with its rotation once found. */
   public static final class Unique {
      public final String name;
      public final List<Tile> tiles = new ArrayList<>();
      public Tile main;
      public RoomDb.Room data;
      int topCol;
      int topRow;
      int centerCol;
      int centerRow;
      int highest;
      public Integer rotation;
      public BlockPos clay;
      /** False while the rotation is a guess made with some of the room's corners not loaded yet. */
      boolean rotationSure;
      /** Secret positions in the world, once the rotation is known. */
      public final Map<RoomDb.Secret, List<BlockPos>> secrets = new EnumMap<>(RoomDb.Secret.class);
      public int foundSecrets;

      Unique(Tile t, int col, int row) {
         this.name = t.data.name();
         this.data = t.data;
         this.main = t;
         this.tiles.add(t);
         this.topCol = this.centerCol = col;
         this.topRow = this.centerRow = row;
      }

      void add(Tile t, int col, int row) {
         this.tiles.removeIf(o -> o.x == t.x && o.z == t.z);
         this.tiles.add(t);
         if (col < this.topCol || col == this.topCol && row <= this.topRow) {
            this.topCol = col;
            this.topRow = row;
            this.main = t;
         }
         this.updateCenter();
      }

      private void updateCenter() {
         Map<Integer, Integer> cols = new HashMap<>();
         Map<Integer, Integer> rows = new HashMap<>();
         for (Tile t : this.tiles) {
            if (!t.separator) {
               cols.merge(t.column(), 1, Integer::sum);
               rows.merge(t.row(), 1, Integer::sum);
            }
         }
         if (cols.isEmpty()) {
            return;
         }
         List<Map.Entry<Integer, Integer>> cs = new ArrayList<>(cols.entrySet());
         List<Map.Entry<Integer, Integer>> rs = new ArrayList<>(rows.entrySet());
         cs.sort(Map.Entry.<Integer, Integer>comparingByValue().reversed());
         rs.sort(Map.Entry.<Integer, Integer>comparingByValue().reversed());
         if (rs.size() == 1 || !rs.get(0).getValue().equals(rs.get(1).getValue())) {
            this.centerCol = cs.stream().mapToInt(Map.Entry::getKey).sum() / cs.size();
            this.centerRow = rs.get(0).getKey();
         } else if (cs.size() == 1 || !cs.get(0).getValue().equals(cs.get(1).getValue())) {
            this.centerCol = cs.get(0).getKey();
            this.centerRow = rs.stream().mapToInt(Map.Entry::getKey).sum() / rs.size();
         } else {
            this.centerCol = (cs.get(0).getKey() + cs.get(1).getKey()) / 2;
            this.centerRow = (rs.get(0).getKey() + rs.get(1).getKey()) / 2;
         }
      }

      /** Grid position (column, row) of the room's label: its centre or its top-left tile. */
      public int[] labelCell(boolean centered) {
         return centered ? new int[]{this.centerCol, this.centerRow} : new int[]{this.topCol, this.topRow};
      }
   }

   /** A teammate on the map. Map coordinates are 0..128. */
   public static final class MapPlayer {
      public final String name;
      public String clazz = "";
      public boolean dead;
      public boolean self;
      public float mapX;
      public float mapZ;
      public float yaw;
      String icon = "";
      /** Smoothed position for drawing. */
      public float drawX = Float.NaN;
      public float drawZ;
      float drawYaw;

      MapPlayer(String name) {
         this.name = name;
      }
   }

   public static final Tile[] GRID = new Tile[121];
   public static final Map<String, Unique> UNIQUES = new LinkedHashMap<>();
   public static final List<MapPlayer> PLAYERS = new ArrayList<>();
   public static int mapRoomSize = 16;
   public static int cornerX = 5;
   public static int cornerZ = 5;
   public static double mult = 0.625;
   public static boolean calibrated;
   public static Unique currentRoom;
   /** Whether any feature needs the scan right now. */
   public static java.util.function.BooleanSupplier wanted = () -> true;

   private static final byte[] centerColors = new byte[121];
   private static final byte[] sideColors = new byte[121];
   private static final IdentityHashMap<Block, Integer> coreTokens = new IdentityHashMap<>();
   private static ClientLevel level;
   private static boolean worldScanned;
   /** Columns known to be empty (chunk loaded, nothing built there): never scanned again this run. */
   private static final boolean[] emptyColumn = new boolean[121];
   private static final int[] emptyTries = new int[121];
   /** Earliest time a column whose room didn't match may be scanned again. */
   private static final long[] retryAt = new long[121];
   private static int scanCursor;
   /** Heavy column scans per tick: spreads the work so it never spikes a frame. */
   private static final int SCAN_BUDGET = 6;
   private static int ticks;

   private DungeonScan() {
   }

   public static void init() {
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            tick(mc);
         } catch (Throwable ignored) {
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((msg, overlay) -> {
         if (!overlay || currentRoom == null) {
            return;
         }
         // The action bar shows "3/5 Secrets" for the room you're in.
         Matcher m = ROOM_SECRETS.matcher(Skyblock.strip(msg.getString()));
         if (m.find()) {
            currentRoom.foundSecrets = Integer.parseInt(m.group(1));
         }
      });
   }

   private static void reset() {
      java.util.Arrays.fill(GRID, null);
      UNIQUES.clear();
      PLAYERS.clear();
      calibrated = false;
      mapRoomSize = 16;
      cornerX = cornerZ = 5;
      mult = 0.625;
      worldScanned = false;
      java.util.Arrays.fill(emptyColumn, false);
      java.util.Arrays.fill(emptyTries, 0);
      java.util.Arrays.fill(retryAt, 0L);
      scanCursor = 0;
      currentRoom = null;
   }

   public static boolean active() {
      return Dungeon.inDungeon();
   }

   private static void tick(Minecraft mc) {
      if (mc.level != level) {
         level = mc.level;
         reset();
      }
      if (mc.level == null || mc.player == null || !wanted.getAsBoolean() || !active()) {
         return;
      }
      ticks++;
      RoomDb.ensureLoaded();
      updatePlayers(mc);
      if (Dungeon.inBoss()) {
         return;
      }
      if (ticks % 4 == 0) {
         scanMap(mc);
      }
      // You're standing in it, so it isn't an empty column, however late its blocks came.
      int here = cellAt(mc.player.getX(), mc.player.getZ());
      if (emptyColumn[here]) {
         emptyColumn[here] = false;
         emptyTries[here] = 0;
         worldScanned = false;
      }
      if (!worldScanned && RoomDb.loaded()) {
         scanWorld(mc.level);
      }
      if (ticks % 5 == 0) {
         for (Unique u : UNIQUES.values()) {
            findRotation(mc.level, u);
         }
      }
      currentRoom = roomAt(mc.player.getX(), mc.player.getZ());
   }

   // ---------------------------------------------------------------- grid helpers

   public static Unique roomAt(double x, double z) {
      Tile t = GRID[cellAt(x, z)];
      return t == null || t.door ? null : t.unique;
   }

   /** GRID index of the room cell at a world position. */
   public static int cellAt(double x, double z) {
      int gx = (int)Math.clamp(Math.round((x - START_X) / ROOM) * 2, 0, 10);
      int gz = (int)Math.clamp(Math.round((z - START_Z) / ROOM) * 2, 0, 10);
      return gz * 11 + gx;
   }

   private static void addToUnique(Tile t, int row, int col, String name) {
      Unique u = UNIQUES.get(name);
      if (u == null) {
         u = new Unique(t, col, row);
         UNIQUES.put(name, u);
      } else {
         u.add(t, col, row);
      }
      t.unique = u;
   }

   private static void removeFromUnique(Tile t) {
      Unique u = t.unique;
      if (u == null) {
         return;
      }
      u.tiles.remove(t);
      if (u.tiles.isEmpty()) {
         UNIQUES.remove(u.name, u);
      } else if (u.main == t) {
         u.main = u.tiles.get(0);
      }
   }

   // ---------------------------------------------------------------- world scan (room identities)

   private static void scanWorld(ClientLevel lvl) {
      boolean all = true;
      int budget = SCAN_BUDGET;
      long now = System.currentTimeMillis();
      // Row-major order (rooms before the separators/doors that depend on them), resuming where the last tick stopped.
      for (int n = 0; n < 121; n++) {
         int idx = (scanCursor + n) % 121;
         int x = idx % 11;
         int z = idx / 11;
         Tile in = GRID[idx];
         if (emptyColumn[idx] || in != null && !(in.data != null && in.data.isUnknown())) {
            continue;
         }
         all = false;
         int wx = START_X + x * (ROOM >> 1);
         int wz = START_Z + z * (ROOM >> 1);
         if (now < retryAt[idx] || !lvl.hasChunk(wx >> 4, wz >> 4)) {
            continue;
         }
         if (budget-- <= 0) {
            scanCursor = idx;
            return;
         }
         int roof = highestY(lvl, wx, wz);
         if (roof <= 0) {
            // The chunk can arrive before its blocks: retry for a while before calling the column empty.
            if (++emptyTries[idx] >= 15) {
               emptyColumn[idx] = true;
            } else {
               retryAt[idx] = now + 1000L;
            }
            continue;
         }
         Tile t = scanTile(lvl, wx, wz, z, x, roof, in);
         if (t != null) {
            if (in != null && !in.door && in.unique != null && in.unique != t.unique) {
               removeFromUnique(in);
            }
            GRID[idx] = t;
         } else {
            retryAt[idx] = now + 2000L;
         }
      }
      scanCursor = 0;
      if (all) {
         worldScanned = true;
      }
   }

   private static Tile scanTile(ClientLevel lvl, int x, int z, int row, int col, int roof, Tile prev) {
      boolean rowEven = (row & 1) == 0;
      boolean colEven = (col & 1) == 0;
      if (rowEven && colEven) {
         RoomDb.Room data = RoomDb.byCore(core(lvl, x, z));
         if (data == null) {
            return null;
         }
         Tile t = Tile.room(x, z, data).inherit(prev);
         addToUnique(t, row, col, data.name());
         t.unique.highest = roof;
         return t;
      }
      if (!rowEven && !colEven) {
         Tile tl = GRID[col - 1 + (row - 1) * 11];
         if (tl == null || tl.door || tl.data == null) {
            return null;
         }
         Tile t = Tile.room(x, z, tl.data).inherit(prev);
         t.separator = true;
         addToUnique(t, row, col, tl.data.name());
         return t;
      }
      if (roof == 73 || roof == 74 || roof == 81 || roof == 82) {
         Block b = lvl.getBlockState(new BlockPos(x, 69, z)).getBlock();
         Door type = b == Blocks.DYED_TERRACOTTA.red() ? Door.BLOOD : b == Blocks.COAL_BLOCK ? Door.WITHER
            : b == Blocks.INFESTED_CHISELED_STONE_BRICKS ? Door.ENTRANCE : Door.NORMAL;
         return Tile.door(x, z, type).inherit(prev);
      }
      Tile n = GRID[rowEven ? row * 11 + col - 1 : (row - 1) * 11 + col];
      if (n == null || n.door || n.data == null) {
         return null;
      }
      if (n.data.type() == RoomDb.Type.ENTRANCE) {
         return Tile.door(x, z, Door.ENTRANCE).inherit(prev);
      }
      Tile t = Tile.room(x, z, n.data).inherit(prev);
      t.separator = true;
      addToUnique(t, row, col, n.data.name());
      return t;
   }

   /** Hash of the block column at x/z: identifies the room. */
   static int core(ClientLevel lvl, int x, int z) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
      int hash = 1;
      for (int y = 140; y >= 12; y--) {
         Block b = lvl.getBlockState(pos.setY(y)).getBlock();
         Integer token = coreTokens.get(b);
         if (token == null) {
            String name = BuiltInRegistries.BLOCK.getKey(b).toString();
            token = (IGNORED_CORE.contains(name) || name.endsWith("_planks") ? "minecraft:air" : name).hashCode();
            coreTokens.put(b, token);
         }
         hash = hash * 31 + token;
      }
      return hash;
   }

   static int highestY(ClientLevel lvl, int x, int z) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
      // Dungeon roofs sit well below 160.
      for (int y = 160; y >= 0; y--) {
         BlockState s = lvl.getBlockState(pos.setY(y));
         if (!s.isAir() && !s.is(Blocks.GOLD_BLOCK)) {
            return y;
         }
      }
      return 0;
   }

   // ---------------------------------------------------------------- rotation & secrets

   /**
    * The blue terracotta marking a room's corner, looked for in one of three passes: 0 = at the room's roof height
    * (NoammAddons' check), 1 = on top of the corner column itself (puzzle rooms often have a core column taller or
    * shorter than the corner), 2 = anywhere in the corner column. Every candidate corner gets the strict pass before any
    * gets a looser one: rooms like Withermancer have blue terracotta decor in other corner columns, and checking one
    * corner with every pass first picked that decor and rotated all the secret waypoints the wrong way.
    */
   private static BlockPos blueCorner(ClientLevel lvl, int x, int z, int roof, int pass) {
      Block blue = Blocks.DYED_TERRACOTTA.blue();
      if (pass == 0) {
         BlockPos at = new BlockPos(x, roof, z);
         return lvl.getBlockState(at).is(blue) ? at : null;
      }
      int top = highestY(lvl, x, z);
      if (pass == 1) {
         if (top <= 0 || top == roof) {
            return null;
         }
         BlockPos at = new BlockPos(x, top, z);
         return lvl.getBlockState(at).is(blue) ? at : null;
      }
      BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
      for (int y = Math.max(roof, top) + 2; y >= 60; y--) {
         if (lvl.getBlockState(m.set(x, y, z)).is(blue)) {
            return m.immutable();
         }
      }
      return null;
   }

   /** Rotation of the one-cell room centred at x/z, from its blue corner, or null while it can't be told. */
   public static Integer cellRotation(ClientLevel lvl, int x, int z) {
      for (int[] c : CLAY_CORNERS) {
         if (!lvl.hasChunk(x + c[0] >> 4, z + c[1] >> 4)) {
            return null;
         }
      }
      int roof = highestY(lvl, x, z);
      if (roof <= 0) {
         return null;
      }
      for (int pass = 0; pass < 3; pass++) {
         for (int i = 0; i < 4; i++) {
            if (blueCorner(lvl, x + CLAY_CORNERS[i][0], z + CLAY_CORNERS[i][1], roof, pass) != null) {
               return i * 90;
            }
         }
      }
      return null;
   }

   private static void findRotation(ClientLevel lvl, Unique u) {
      if (u.rotation != null && u.rotationSure || u.data == null || u.data.isUnknown()) {
         return;
      }
      if (u.data.type() == RoomDb.Type.FAIRY) {
         setRotation(u, 0, new BlockPos(u.main.x - HALF, 0, u.main.z - HALF));
         u.rotationSure = true;
         return;
      }
      List<Tile> rooms = new ArrayList<>();
      for (Tile t : u.tiles) {
         if (!t.separator) {
            rooms.add(t);
         }
      }
      if (rooms.size() < u.data.tileCount()) {
         return;
      }
      if (u.highest <= 0) {
         u.highest = highestY(lvl, u.main.x, u.main.z);
         if (u.highest <= 0) {
            return;
         }
      }
      // Candidate corners: the room's four outer corners, or for L rooms every corner of every tile.
      List<int[]> cand = new ArrayList<>();
      if (!"L".equals(u.data.shape())) {
         int minX = Integer.MAX_VALUE;
         int maxX = Integer.MIN_VALUE;
         int minZ = Integer.MAX_VALUE;
         int maxZ = Integer.MIN_VALUE;
         for (Tile t : rooms) {
            minX = Math.min(minX, t.x);
            maxX = Math.max(maxX, t.x);
            minZ = Math.min(minZ, t.z);
            maxZ = Math.max(maxZ, t.z);
         }
         int[] cx = {minX - HALF, maxX + HALF, maxX + HALF, minX - HALF};
         int[] cz = {minZ - HALF, minZ - HALF, maxZ + HALF, maxZ + HALF};
         for (int i = 0; i < 4; i++) {
            cand.add(new int[]{cx[i], cz[i], i});
         }
      } else {
         for (Tile t : rooms) {
            for (int i = 0; i < 4; i++) {
               int x = t.x + CLAY_CORNERS[i][0];
               int z = t.z + CLAY_CORNERS[i][1];
               // An L room's rotation needs all its corners loaded, or a wrong one could win.
               if (!lvl.hasChunk(x >> 4, z >> 4)) {
                  return;
               }
               cand.add(new int[]{x, z, i});
            }
         }
      }
      boolean missing = false;
      for (int pass = 0; pass < 3; pass++) {
         // In a one-cell room the missing corner could be the right one, and a looser pass would settle on decor in another.
         // Bigger rooms don't always load whole, so they go with what's there.
         if (pass > 0 && missing && u.data.tileCount() == 1) {
            return;
         }
         for (int[] c : cand) {
            if (!lvl.hasChunk(c[0] >> 4, c[1] >> 4)) {
               missing = true;
               continue;
            }
            BlockPos hit = blueCorner(lvl, c[0], c[1], u.highest, pass);
            if (hit != null) {
               // A looser pass with corners missing may have hit decor: use it for now, and look again as chunks load.
               boolean sure = pass == 0 || !missing;
               if (u.rotation == null || sure) {
                  setRotation(u, c[2], hit);
                  u.rotationSure = sure;
               }
               return;
            }
         }
      }
   }

   private static void setRotation(Unique u, int index, BlockPos corner) {
      u.clay = new BlockPos(corner.getX(), 0, corner.getZ());
      u.rotation = index * 90;
      u.secrets.clear();
      for (Map.Entry<RoomDb.Secret, List<BlockPos>> e : u.data.secretCoords().entrySet()) {
         List<BlockPos> out = new ArrayList<>();
         for (BlockPos rel : e.getValue()) {
            out.add(realCoord(rel, u.clay, 360 - u.rotation));
         }
         u.secrets.put(e.getKey(), out);
      }
   }

   public static BlockPos rotate(BlockPos p, int degree) {
      return switch ((degree % 360 + 360) % 360) {
         case 90 -> new BlockPos(p.getZ(), p.getY(), -p.getX());
         case 180 -> new BlockPos(-p.getX(), p.getY(), -p.getZ());
         case 270 -> new BlockPos(-p.getZ(), p.getY(), p.getX());
         default -> p;
      };
   }

   public static BlockPos realCoord(BlockPos rel, BlockPos corner, int rotation) {
      return rotate(rel, rotation).offset(corner.getX(), 0, corner.getZ());
   }

   // ---------------------------------------------------------------- hotbar map (layout & state)

   private static MapItemSavedData mapData(Minecraft mc) {
      ItemStack st = mc.player.getInventory().getItem(8);
      MapId id = st.get(DataComponents.MAP_ID);
      return id == null ? null : mc.level.getMapData(id);
   }

   private static void scanMap(Minecraft mc) {
      MapItemSavedData data = mapData(mc);
      if (data == null || data.colors == null) {
         return;
      }
      if (!calibrated && !calibrate(data)) {
         return;
      }
      readDecorations(data);
      int halfRoom = mapRoomSize / 2;
      int halfTile = halfRoom + 2;
      int sx = cornerX + halfRoom;
      int sy = cornerZ + halfRoom;
      for (int x = 0; x <= 10; x++) {
         for (int y = 0; y <= 10; y++) {
            int mx = sx + x * halfTile;
            int my = sy + y * halfTile;
            if (mx >= 128 || my >= 128) {
               continue;
            }
            centerColors[y * 11 + x] = data.colors[my * 128 + mx];
            int side;
            if (x % 2 == 0 && y % 2 == 0) {
               side = (my - halfRoom) * 128 + mx - halfRoom;
            } else {
               side = y % 2 == 1 ? my * 128 + mx - 4 : (my - 4) * 128 + mx;
            }
            sideColors[y * 11 + x] = side >= 0 && side < data.colors.length ? data.colors[side] : 0;
         }
      }
      Tile[] fromMap = new Tile[121];
      for (int x = 0; x <= 10; x++) {
         for (int z = 0; z <= 10; z++) {
            fromMap[z * 11 + x] = mapTile(x, z);
         }
      }
      for (int x = 0; x <= 10; x++) {
         for (int z = 0; z <= 10; z++) {
            int idx = z * 11 + x;
            Tile room = GRID[idx];
            Tile mt = fromMap[idx];
            if (mt == null) {
               continue;
            }
            if (room == null) {
               GRID[idx] = mt;
               if (!mt.door) {
                  for (Tile c : connected(fromMap, x, z)) {
                     Tile known = GRID[c.row() * 11 + c.column()];
                     if (known != null && known.data != null && !known.data.isUnknown()) {
                        mt.data = known.data;
                        addToUnique(mt, z, x, known.data.name());
                        break;
                     }
                  }
               }
               continue;
            }
            boolean puzzle = !mt.door && !room.door && mt.data != null && mt.data.type() == RoomDb.Type.PUZZLE;
            if (mt.state.ordinal() < room.state.ordinal() || puzzle) {
               room.state = mt.state;
            }
            if (mt.door && room.door && mt.doorType == Door.WITHER && room.doorType != Door.WITHER) {
               room.doorType = Door.WITHER;
            }
            if (room.door && room.doorType != Door.NORMAL && !room.opened) {
               if (mt.door && mt.doorType == Door.WITHER) {
                  continue;
               }
               if (level.hasChunk(room.x >> 4, room.z >> 4)) {
                  BlockState s = level.getBlockState(new BlockPos(room.x, 69, room.z));
                  room.opened = s.isAir() || s.is(Blocks.BARRIER);
               } else if (mt.door && mt.state == State.DISCOVERED) {
                  room.opened = true;
               }
            }
         }
      }
   }

   private static List<Tile> connected(Tile[] tiles, int x, int z) {
      List<Tile> out = new ArrayList<>();
      boolean[] seen = new boolean[121];
      ArrayDeque<int[]> q = new ArrayDeque<>();
      q.add(new int[]{x, z});
      seen[z * 11 + x] = true;
      while (!q.isEmpty()) {
         int[] c = q.poll();
         Tile t = tiles[c[1] * 11 + c[0]];
         if (t == null || t.door) {
            continue;
         }
         out.add(t);
         int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
         for (int[] d : dirs) {
            int nx = c[0] + d[0];
            int nz = c[1] + d[1];
            if (nx >= 0 && nx <= 10 && nz >= 0 && nz <= 10 && !seen[nz * 11 + nx]) {
               seen[nz * 11 + nx] = true;
               q.add(new int[]{nx, nz});
            }
         }
      }
      return out;
   }

   private static Tile mapTile(int ax, int ay) {
      int center = centerColors[ay * 11 + ax];
      int side = sideColors[ay * 11 + ax];
      int wx = START_X + ax * (ROOM >> 1);
      int wz = START_Z + ay * (ROOM >> 1);
      if (center == 0) {
         return null;
      }
      if (ax % 2 == 0 && ay % 2 == 0) {
         RoomDb.Type type = RoomDb.Type.fromMapColor(side);
         if (type == null) {
            return null;
         }
         Tile t = Tile.room(wx, wz, RoomDb.Room.unknown(type));
         t.state = switch (center) {
            case 18 -> type == RoomDb.Type.BLOOD ? State.DISCOVERED : type == RoomDb.Type.PUZZLE ? State.FAILED : State.UNDISCOVERED;
            case 30 -> type == RoomDb.Type.ENTRANCE ? State.DISCOVERED : State.GREEN;
            case 34 -> State.CLEARED;
            case 85, 119 -> State.UNOPENED;
            default -> State.DISCOVERED;
         };
         return t;
      }
      if (side == 0) {
         Door type = Door.fromMapColor(center);
         if (type == null) {
            return null;
         }
         Tile t = Tile.door(wx, wz, type);
         t.state = center == 85 ? State.UNOPENED : State.DISCOVERED;
         return t;
      }
      RoomDb.Type type = RoomDb.Type.fromMapColor(side);
      if (type == null) {
         return null;
      }
      Tile t = Tile.room(wx, wz, RoomDb.Room.unknown(type));
      t.state = State.DISCOVERED;
      t.separator = true;
      return t;
   }

   private static boolean calibrate(MapItemSavedData data) {
      int start = 0;
      int len = 0;
      int foundStart = -1;
      int foundLen = 0;
      for (int i = 0; i < data.colors.length; i++) {
         if (data.colors[i] == 30) {
            if (len == 0) {
               start = i;
            }
            len++;
         } else {
            if (len >= 16) {
               foundStart = start;
               foundLen = len;
               break;
            }
            len = 0;
         }
      }
      if (foundStart < 0 || foundLen != 16 && foundLen != 18) {
         return false;
      }
      mapRoomSize = foundLen;
      switch (Dungeon.floor()) {
         case 0 -> {
            cornerX = 22;
            cornerZ = 22;
         }
         case 1 -> {
            cornerX = 22;
            cornerZ = 11;
         }
         case 2, 3 -> {
            cornerX = 11;
            cornerZ = 11;
         }
         default -> {
            cornerX = (foundStart & 127) % (mapRoomSize + 4);
            cornerZ = (foundStart >> 7) % (mapRoomSize + 4);
         }
      }
      mult = (mapRoomSize + 4.0) / ROOM;
      calibrated = true;
      return true;
   }

   /** Map x/z (0..128) of a world position. */
   public static float[] toMap(double x, double z) {
      float sx = cornerX == 5 ? 6 : cornerX;
      float sz = cornerZ == 5 ? 6 : cornerZ;
      return new float[]{(float)((x - START_X + 15) * mult + sx), (float)((z - START_Z + 15) * mult + sz)};
   }

   // ---------------------------------------------------------------- players

   /** Teammates in tab-list order (Hypixel numbers the map icons in this order). */
   private static List<String[]> tabTeam(Minecraft mc) {
      List<String[]> out = new ArrayList<>();
      if (mc.getConnection() == null) {
         return out;
      }
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getOnlinePlayers());
      infos.sort(Comparator.comparing(p -> p.getProfile().name()));
      for (PlayerInfo p : infos) {
         Component dn = p.getTabListDisplayName();
         if (dn == null) {
            continue;
         }
         Matcher m = TAB.matcher(Skyblock.strip(dn.getString()).trim());
         if (m.find()) {
            out.add(new String[]{m.group(1), m.group(2)});
         }
      }
      return out;
   }

   private static void updatePlayers(Minecraft mc) {
      if (ticks % 10 == 0 || PLAYERS.isEmpty()) {
         List<String[]> team = tabTeam(mc);
         String me = mc.player.getName().getString();
         Map<String, MapPlayer> old = new HashMap<>();
         for (MapPlayer p : PLAYERS) {
            old.put(p.name, p);
         }
         List<MapPlayer> next = new ArrayList<>();
         for (String[] t : team) {
            MapPlayer p = old.getOrDefault(t[0], new MapPlayer(t[0]));
            p.dead = t[1].equalsIgnoreCase("DEAD");
            if (!p.dead) {
               p.clazz = t[1];
            }
            p.self = t[0].equals(me);
            next.add(p);
         }
         if (!next.equals(PLAYERS)) {
            PLAYERS.clear();
            PLAYERS.addAll(next);
         }
      }
      if (!calibrated) {
         return;
      }
      // Loaded players: their real position is exact.
      for (MapPlayer p : PLAYERS) {
         Player e = p.self ? mc.player : findPlayer(mc, p.name);
         if (e != null && e.isAlive()) {
            float[] m = toMap(e.getX(), e.getZ());
            p.mapX = m[0];
            p.mapZ = m[1];
            p.yaw = e.getYRot();
            p.drawX = Float.NaN;
         }
      }
   }

   private static Player findPlayer(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (p.getName().getString().equals(name)) {
            return p;
         }
      }
      return null;
   }

   @SuppressWarnings("unchecked")
   private static void readDecorations(MapItemSavedData data) {
      Map<String, MapDecoration> decos = data.decorations;
      if (decos == null || decos.isEmpty()) {
         return;
      }
      List<MapPlayer> living = new ArrayList<>();
      MapPlayer self = null;
      for (MapPlayer p : PLAYERS) {
         if (p.self) {
            self = p;
         } else if (!p.dead) {
            living.add(p);
         }
      }
      for (Map.Entry<String, MapDecoration> e : decos.entrySet()) {
         String key = e.getKey();
         if (e.getValue().type().value() == MapDecorationTypes.FRAME.value()) {
            if (self != null) {
               self.icon = key;
            }
         } else if (!key.isEmpty() && Character.isDigit(key.charAt(key.length() - 1))) {
            int i = key.charAt(key.length() - 1) - '0';
            if (i < living.size()) {
               living.get(i).icon = key;
            }
         }
      }
      Minecraft mc = Minecraft.getInstance();
      for (MapPlayer p : PLAYERS) {
         MapDecoration d = p.dead ? null : decos.get(p.icon);
         if (d == null || (p.self ? mc.player != null : findPlayer(mc, p.name) != null)) {
            continue; // loaded players use their real position
         }
         p.mapX = (d.x() + 128) >> 1;
         p.mapZ = (d.y() + 128) >> 1;
         p.yaw = d.rot() * 22.5F;
      }
   }

   /** Smoothed map position of a player for drawing: x, z, yaw. */
   public static float[] drawPos(MapPlayer p) {
      if (Float.isNaN(p.drawX)) {
         p.drawX = p.mapX;
         p.drawZ = p.mapZ;
         p.drawYaw = p.yaw;
      } else {
         p.drawX += (p.mapX - p.drawX) * 0.25F;
         p.drawZ += (p.mapZ - p.drawZ) * 0.25F;
         float dy = ((p.yaw - p.drawYaw) % 360.0F + 540.0F) % 360.0F - 180.0F;
         p.drawYaw += dy * 0.25F;
      }
      return new float[]{p.drawX, p.drawZ, p.drawYaw};
   }

   public static MapPlayer player(String name) {
      for (MapPlayer p : PLAYERS) {
         if (p.name.equalsIgnoreCase(name)) {
            return p;
         }
      }
      return null;
   }

   public static Collection<Unique> uniques() {
      return UNIQUES.values();
   }
}
