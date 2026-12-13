package com.vibeaddons.features.dungeons;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.DungeonScan.MapPlayer;
import com.vibeaddons.features.dungeons.map.DungeonScan.State;
import com.vibeaddons.features.dungeons.map.DungeonScan.Tile;
import com.vibeaddons.features.dungeons.map.DungeonScan.Unique;
import com.vibeaddons.features.dungeons.map.RoomDb;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Dungeon Map: a live map of the dungeon in the corner of your screen. Rooms in their colours (as on the hotbar map),
 * doors, cleared / failed checkmarks, room names and secrets, and every teammate's head where they are. Also drawn by
 * the Leap Menu's map mode. Ported from NoammAddons' Dungeon Map (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class DungeonMap extends Feature {
   public static final DungeonMap INSTANCE = new DungeonMap();
   static final String[] LABELS = {"Checkmarks", "Secrets", "Room name", "Room name + secrets"};
   static final String[] NAMES = {"Off", "Holding leap", "Always"};

   private DungeonMap() {
      super("dungeonmap", "Dungeon Map", "A live dungeon map with rooms, checkmarks, secrets and your teammates' heads", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▦";
   }

   @Override
   public int iconColor() {
      return 0xFF8CE99A;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   public static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      DungeonScan.init();
      DungeonScan.wanted = () -> this.isEnabled() || SecretWaypoints.INSTANCE.isEnabled() || PuzzleSolvers.INSTANCE.isEnabled()
         || LeapMenu.INSTANCE.isEnabled() && LeapMenu.c().layout == 2;
      HudPos def = new HudPos(0.005F, 0.01F);
      HudLayout.register(new PosElement("Dungeon Map", () -> c().pos, def, () -> 128, () -> 128,
         g -> draw(g, true, false), () -> c().save(), this::isEnabled));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("dungeon_map"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen
            || !Dungeon.inDungeon() || c().hideInBoss && Dungeon.inBoss()) {
            return;
         }
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c().pos.x(w), c().pos.y(h));
         g.pose().scale(c().pos.scale, c().pos.scale);
         draw(g, false, false);
         g.pose().popMatrix();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tickMimic(mc);
         } catch (Throwable ignored) {
         }
      });
      ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
         if (overlay || mimicKilled) {
            return;
         }
         String m = com.vibeaddons.core.util.Skyblock.strip(msg.getString()).toLowerCase(Locale.ROOT);
         for (String k : MIMIC_DEAD) {
            if (m.contains(k)) {
               mimicKilled = true;
               return;
            }
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         Config c = c();
         if (!this.isEnabled() || !c.cheater || !c.mimicEsp || mimicKilled || mimicRoom == null || Dungeon.inBoss()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            return;
         }
         List<BlockPos> secretChests = mimicRoom.secrets.get(RoomDb.Secret.CHEST);
         for (BlockPos p : mimicChests) {
            if (!mc.level.getBlockState(p).is(Blocks.TRAPPED_CHEST)) {
               continue;
            }
            if (secretChests != null && !secretChests.isEmpty() && !secretChests.contains(p)) {
               continue;
            }
            AABB box = new AABB(p);
            com.vibeaddons.core.render.WorldBoxes.filled(ctx, box, 0x50000000 | c.mimicColor, true);
            com.vibeaddons.core.render.WorldBoxes.outline(ctx, box, 0xFF000000 | c.mimicColor, 2.0F, true);
         }
      });
   }

   // ---------------------------------------------------------------- Mimic finder (cheater map)

   private static final String[] MIMIC_DEAD = {"mimic dead", "mimic killed", "$skytils-dungeon-score-mimic$", "child destroyed!", "mimic obliterated!",
      "you charmed a mimic"};
   private static Unique mimicRoom;
   private static final List<BlockPos> mimicChests = new ArrayList<>();
   private static boolean mimicKilled;
   private static Object mimicLevel;

   private void tickMimic(Minecraft mc) {
      if (mc.level != mimicLevel) {
         mimicLevel = mc.level;
         mimicRoom = null;
         mimicChests.clear();
         mimicKilled = false;
      }
      Config c = c();
      if (!this.isEnabled() || !c.cheater || mc.level == null || mc.player == null || mimicRoom != null || mimicKilled
         || !Dungeon.inDungeon() || Dungeon.inBoss() || Dungeon.floor() < 6 || mc.player.tickCount % 20 != 0) {
         return;
      }
      // An extra trapped chest beyond what the room normally has is the Mimic.
      Map<Unique, List<BlockPos>> byRoom = new HashMap<>();
      for (int cx = -13; cx <= 0; cx++) {
         for (int cz = -13; cz <= 0; cz++) {
            if (!mc.level.hasChunk(cx, cz)) {
               continue;
            }
            LevelChunk chunk = mc.level.getChunk(cx, cz);
            for (BlockEntity be : chunk.getBlockEntities().values()) {
               BlockPos p = be.getBlockPos();
               if (!be.getBlockState().is(Blocks.TRAPPED_CHEST)) {
                  continue;
               }
               Unique u = DungeonScan.roomAt(p.getX() + 0.5, p.getZ() + 0.5);
               if (u == null || u.data == null || u.data.isUnknown()) {
                  continue;
               }
               List<BlockPos> list = byRoom.computeIfAbsent(u, k -> new ArrayList<>());
               list.add(p.immutable());
               if (list.size() > u.data.trappedChests()) {
                  mimicRoom = u;
                  mimicChests.clear();
                  mimicChests.addAll(list);
               }
            }
         }
      }
   }

   /** Mixes a room colour toward the undiscovered tint (cheater map). */
   private static int tint(int argb) {
      Config c = c();
      float t = c.cheaterTint / 100.0F;
      int r = Math.round(((argb >> 16) & 255) * (1 - t) + ((c.cheaterColor >> 16) & 255) * t);
      int gr = Math.round(((argb >> 8) & 255) * (1 - t) + ((c.cheaterColor >> 8) & 255) * t);
      int b = Math.round((argb & 255) * (1 - t) + (c.cheaterColor & 255) * t);
      return 0xFF000000 | r << 16 | gr << 8 | b;
   }

   private static int mix(int argb, int rgb, float t) {
      int r = Math.round(((argb >> 16) & 255) * (1 - t) + ((rgb >> 16) & 255) * t);
      int gr = Math.round(((argb >> 8) & 255) * (1 - t) + ((rgb >> 8) & 255) * t);
      int b = Math.round((argb & 255) * (1 - t) + (rgb & 255) * t);
      return 0xFF000000 | r << 16 | gr << 8 | b;
   }

   private static boolean cheater() {
      return c().cheater;
   }

   /** Not yet seen on the hotbar map (only drawn in cheater mode). */
   private static boolean hidden(State s) {
      return s == State.UNDISCOVERED || s == State.UNOPENED;
   }

   // ---------------------------------------------------------------- drawing (128 x 128 map space)

   /** Draws the map at the current pose origin, 128 x 128. forLeap: always show names, no background. */
   public static void draw(GuiGraphicsExtractor g, boolean preview, boolean forLeap) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      if (!forLeap) {
         g.fill(0, 0, 128, 128, c.background);
         int b = c.border;
         if (c.borderWidth > 0) {
            int t = c.borderWidth;
            g.fill(0, 0, 128, t, b);
            g.fill(0, 128 - t, 128, 128, b);
            g.fill(0, 0, t, 128, b);
            g.fill(128 - t, 0, 128, 128, b);
         }
      }
      if (preview && !DungeonScan.calibrated) {
         String s = "Dungeon Map";
         g.text(font, s, 64 - font.width(s) / 2, 60, 0xFFFFFFFF, true);
         return;
      }
      if (!DungeonScan.calibrated) {
         String s = RoomDb.loaded() ? "Waiting for map..." : "Loading rooms...";
         g.text(font, s, 64 - font.width(s) / 2, 60, 0xFFAAAAAA, true);
         return;
      }
      float sx = DungeonScan.cornerX == 5 ? 6 : DungeonScan.cornerX;
      float sz = DungeonScan.cornerZ == 5 ? 6 : DungeonScan.cornerZ;
      int size = DungeonScan.mapRoomSize;
      int conn = Math.max(1, (size / 2) / 2);
      g.pose().pushMatrix();
      g.pose().translate(sx, sz);
      for (int y = 0; y <= 10; y++) {
         for (int x = 0; x <= 10; x++) {
            Tile t = DungeonScan.GRID[y * 11 + x];
            boolean cheat = cheater();
            if (t == null || !cheat && (t.state == State.UNDISCOVERED || t.door && doorHidden(t))) {
               continue;
            }
            int color;
            if (cheat && hidden(t.state)) {
               color = tint(realColor(t));
            } else {
               color = color(t);
            }
            if (cheat && c.mimicRoom && !mimicKilled && mimicRoom != null && t.unique == mimicRoom) {
               color = mix(color, c.mimicColor, 0.35F);
            }
            int xo = (x >> 1) * (size + conn);
            int yo = (y >> 1) * (size + conn);
            boolean xe = (x & 1) == 0;
            boolean ye = (y & 1) == 0;
            if (xe && ye) {
               g.fill(xo, yo, xo + size, yo + size, color);
            } else if (!xe && !ye) {
               g.fill(xo, yo, xo + size + conn, yo + size + conn, color);
            } else {
               connector(g, xo, yo, size, conn, t.door, !xe, color);
            }
            if (!t.door && (t.data == null || t.data.isUnknown()) && xe && ye && !(cheat && t.state == State.UNDISCOVERED)) {
               mark(g, font, t.state, xo + size / 2, yo + size / 2);
            }
         }
      }
      labels(g, font, size, conn);
      g.pose().popMatrix();
      if (!Dungeon.inBoss()) {
         MapPlayer self = null;
         for (MapPlayer p : DungeonScan.PLAYERS) {
            if (p.self) {
               self = p;
            } else if (!p.dead) {
               head(g, font, p, forLeap);
            }
         }
         if (self != null) {
            head(g, font, self, forLeap);
         }
      }
   }

   /** A door is shown once a room on either side of it is known. */
   private static boolean doorHidden(Tile d) {
      int row = d.z - DungeonScan.START_Z >> 4;
      int col = d.x - DungeonScan.START_X >> 4;
      int a;
      int b;
      if ((row & 1) == 0) {
         a = col - 1 >= 0 ? row * 11 + col - 1 : -1;
         b = col + 1 <= 10 ? row * 11 + col + 1 : -1;
      } else {
         a = row - 1 >= 0 ? (row - 1) * 11 + col : -1;
         b = row + 1 <= 10 ? (row + 1) * 11 + col : -1;
      }
      for (int i : new int[]{a, b}) {
         if (i < 0 || DungeonScan.GRID[i] == null || DungeonScan.GRID[i].state == State.UNDISCOVERED) {
            return true;
         }
      }
      return false;
   }

   private static int color(Tile t) {
      if (t.state == State.UNOPENED) {
         return 0xFF000000 | c().unopened;
      }
      return realColor(t);
   }

   /** The room or door's own colour, whatever its state. */
   private static int realColor(Tile t) {
      Config c = c();
      if (t.door) {
         return switch (t.doorType) {
            case BLOOD -> 0xFF000000 | c.blood;
            case ENTRANCE -> 0xFF000000 | c.entrance;
            case WITHER -> t.opened ? 0xFF000000 | c.normal : 0xFF101010;
            default -> 0xFF000000 | c.normal;
         };
      }
      RoomDb.Type type = t.data == null ? RoomDb.Type.NORMAL : t.data.type();
      return 0xFF000000 | switch (type) {
         case BLOOD -> c.blood;
         case FAIRY -> c.fairy;
         case RARE -> 0xB2B2B2;
         case CHAMPION -> c.miniboss;
         case PUZZLE -> c.puzzle;
         case TRAP -> c.trap;
         case ENTRANCE -> c.entrance;
         default -> c.normal;
      };
   }

   private static void connector(GuiGraphicsExtractor g, int x, int y, int size, int conn, boolean door, boolean vertical, int color) {
      int dh = c().doorWidth;
      int off = (size - dh) / 2;
      int len = door ? dh : size;
      int x1 = vertical ? x + size : x;
      int y1 = vertical ? y : y + size;
      if (door) {
         if (vertical) {
            y1 += off;
         } else {
            x1 += off;
         }
      }
      int w = vertical ? conn : len;
      int h = vertical ? len : conn;
      g.fill(x1, y1, x1 + w, y1 + h, color);
   }

   private static void mark(GuiGraphicsExtractor g, Font font, State s, int cx, int cy) {
      String m;
      int col;
      switch (s) {
         case GREEN -> {
            m = "✔";
            col = 0xFF55FF55;
         }
         case CLEARED -> {
            m = "✔";
            col = 0xFFFFFFFF;
         }
         case FAILED -> {
            m = "✖";
            col = 0xFFFF5555;
         }
         case UNOPENED -> {
            m = "?";
            col = 0xFFAAAAAA;
         }
         default -> {
            return;
         }
      }
      float sc = c().checkScale;
      g.pose().pushMatrix();
      g.pose().translate(cx, cy);
      g.pose().scale(sc, sc);
      g.text(font, m, -font.width(m) / 2, -4, col, true);
      g.pose().popMatrix();
   }

   private static void labels(GuiGraphicsExtractor g, Font font, int size, int conn) {
      Config c = c();
      float cell = size + conn;
      float half = size / 2.0F;
      for (Unique u : DungeonScan.uniques()) {
         if (u.data == null || u.data.isUnknown() || u.main == null) {
            continue;
         }
         RoomDb.Type type = u.data.type();
         boolean cheat = c.cheater && hidden(u.main.state);
         if (type == RoomDb.Type.ENTRANCE || type == RoomDb.Type.FAIRY || u.main.state == State.UNDISCOVERED && !cheat) {
            continue;
         }
         int[] cellPos = u.labelCell(c.centerLabels);
         float cx = cellPos[0] / 2.0F * cell + half;
         float cy = cellPos[1] / 2.0F * cell + half;
         State st = u.main.state;
         if (st == State.UNOPENED && !cheat) {
            mark(g, font, st, Math.round(cx), Math.round(cy));
            continue;
         }
         int col = switch (st) {
            case GREEN -> 0xFF55FF55;
            case FAILED -> 0xFFFF5555;
            case CLEARED -> 0xFFFFFFFF;
            default -> 0xFFAAAAAA;
         };
         int style = c.labels;
         if (style == 0) {
            mark(g, font, st, Math.round(cx), Math.round(cy));
            continue;
         }
         String secrets = u.data.secrets() == 0 ? "" : u.foundSecrets + "/" + u.data.secrets();
         if (style == 1) {
            String s = secrets.isEmpty() ? "0" : secrets;
            text(g, font, s, cx, cy - 4 * c.textScale, col, c.textScale);
            continue;
         }
         String[] lines = u.name.split(" ");
         boolean withSecrets = style == 3 && !secrets.isEmpty();
         int n = lines.length + (withSecrets ? 1 : 0);
         // Shrink long names to fit the room's width.
         float maxW = 0;
         for (String l : lines) {
            maxW = Math.max(maxW, font.width(l));
         }
         int tilesWide = 1;
         if (u.data.shape().startsWith("1x") || "2x2".equals(u.data.shape()) || "L".equals(u.data.shape())) {
            int minX = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            for (Tile t : u.tiles) {
               minX = Math.min(minX, t.x);
               maxX = Math.max(maxX, t.x);
            }
            tilesWide = (maxX - minX) / DungeonScan.ROOM + 1;
         }
         float roomW = tilesWide * size + (tilesWide - 1) * conn;
         float scale = Math.max(0.39F, Math.min(c.textScale, maxW <= 0 ? c.textScale : roomW / maxW));
         float lineH = 9 * scale;
         float y = cy - n * lineH / 2.0F;
         for (String l : lines) {
            text(g, font, l, cx, y, col, scale);
            y += lineH;
         }
         if (withSecrets) {
            text(g, font, secrets, cx, y, col, scale);
         }
      }
   }

   private static void text(GuiGraphicsExtractor g, Font font, String s, float cx, float y, int col, float scale) {
      g.pose().pushMatrix();
      g.pose().translate(cx, y);
      g.pose().scale(scale, scale);
      g.text(font, s, -font.width(s) / 2, 0, col, true);
      g.pose().popMatrix();
   }

   private static void head(GuiGraphicsExtractor g, Font font, MapPlayer p, boolean forLeap) {
      Config c = c();
      float[] pos = DungeonScan.drawPos(p);
      g.pose().pushMatrix();
      g.pose().translate(pos[0], pos[1]);
      float rad = (float)Math.toRadians(pos[2] + 180.0F);
      g.pose().rotate(rad);
      g.pose().scale(c.headScale, c.headScale);
      int border = c.classBorder ? Dungeon.classColor(p.clazz) : 0xFF000000;
      g.fill(-7, -7, 7, 7, border);
      PlayerFaceExtractor.extractRenderState(g, skin(p.name), -6, -6, 12);
      boolean names = forLeap || c.names == 2 || c.names == 1 && holdingLeap();
      if (names) {
         g.pose().rotate(-rad);
         g.pose().translate(0, 8);
         g.pose().scale(c.nameScale, c.nameScale);
         int col = c.classNames ? Dungeon.classColor(p.clazz) : 0xFFFFFFFF;
         g.text(font, p.name, -font.width(p.name) / 2, 0, col, true);
      }
      g.pose().popMatrix();
   }

   private static boolean holdingLeap() {
      Minecraft mc = Minecraft.getInstance();
      String id = mc.player == null ? "" : ItemData.id(mc.player.getMainHandItem());
      return id.equals("SPIRIT_LEAP") || id.equals("INFINITE_SPIRIT_LEAP") || id.equals("HAUNT_ABILITY");
   }

   static PlayerSkin skin(String name) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         for (AbstractClientPlayer pl : mc.level.players()) {
            if (pl.getName().getString().equals(name)) {
               return pl.getSkin();
            }
         }
      }
      if (mc.getConnection() != null) {
         PlayerInfo info = mc.getConnection().getPlayerInfo(name);
         if (info != null) {
            return info.getSkin();
         }
      }
      return DefaultPlayerSkin.getDefaultSkin();
   }

   /** Map-space (0..128) position of a teammate's head, or null. */
   public static float[] headAt(String name) {
      MapPlayer p = DungeonScan.player(name);
      if (p == null || p.dead || !DungeonScan.calibrated) {
         return null;
      }
      return new float[]{p.drawX == p.drawX ? p.drawX : p.mapX, p.drawX == p.drawX ? p.drawZ : p.mapZ};
   }

   // ---------------------------------------------------------------- config & settings

   public static final class Config {
      private static Config instance;
      public HudPos pos = new HudPos(0.005F, 0.01F);
      public boolean hideInBoss = true;
      public int labels = 3;
      public boolean centerLabels = true;
      public float textScale = 0.75F;
      public float checkScale = 1.0F;
      public int doorWidth = 6;
      public int names = 1;
      public float headScale = 1.0F;
      public float nameScale = 0.5F;
      public boolean classBorder = true;
      public boolean classNames = true;
      public int background = 0x80000000;
      public int border = 0x40FFFFFF;
      public int borderWidth = 1;
      /** Cheater map: shows every room, unopened or not, with its name. */
      public boolean cheater = false;
      public int cheaterTint = 50;
      public int cheaterColor = 0x000000;
      public boolean mimicRoom = true;
      public boolean mimicEsp = false;
      public int mimicColor = 0xFF0000;
      // Room colours (RGB).
      public int unopened = 0x414141;
      public int blood = 0xFF0000;
      public int fairy = 0xF27FA5;
      public int miniboss = 0xE5E533;
      public int puzzle = 0xB24CD8;
      public int trap = 0xD87F33;
      public int normal = 0x72431B;
      public int entrance = 0x007C00;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonmap", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dungeonmap", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Dungeon Map", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Hide in boss", () -> c.hideInBoss, v -> c.hideInBoss = v));
         this.rows.add(new Header("Rooms"));
         this.rows.add(new Dropdown("Room labels", LABELS, () -> c.labels, v -> c.labels = v));
         this.rows.add(new Toggle("Centre labels in the room", () -> c.centerLabels, v -> c.centerLabels = v));
         this.rows.add(new Slider("Text size", 0.4, 1.5, 0.05, () -> c.textScale, v -> c.textScale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Slider("Checkmark size", 0.5, 2.0, 0.1, () -> c.checkScale, v -> c.checkScale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Slider("Door width", 4, 10, 1, () -> c.doorWidth, v -> c.doorWidth = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Header("Cheater map"));
         this.rows.add(new Toggle("Cheater map (show every room)", () -> c.cheater, v -> c.cheater = v));
         this.rows.add(new Slider("Undiscovered room tint", 0, 100, 5, () -> c.cheaterTint, v -> c.cheaterTint = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Highlight Mimic room (F6/F7)", () -> c.mimicRoom, v -> c.mimicRoom = v));
         this.rows.add(new Toggle("Mimic chest ESP", () -> c.mimicEsp, v -> c.mimicEsp = v));
         this.rows.add(new Header("Players"));
         this.rows.add(new Dropdown("Player names", NAMES, () -> c.names, v -> c.names = v));
         this.rows.add(new Slider("Head size", 0.5, 2.0, 0.1, () -> c.headScale, v -> c.headScale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Slider("Name size", 0.3, 1.5, 0.05, () -> c.nameScale, v -> c.nameScale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Toggle("Class coloured head border", () -> c.classBorder, v -> c.classBorder = v));
         this.rows.add(new Toggle("Class coloured names", () -> c.classNames, v -> c.classNames = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new Slider("Background opacity", 0, 100, 5, () -> (c.background >>> 24) * 100.0 / 255.0,
            v -> c.background = Math.round((float)(v * 2.55)) << 24, v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Border", 0, 4, 1, () -> c.borderWidth, v -> c.borderWidth = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Header("Room data"));
         this.rows.add(new Link("Room data", RoomDb::status, () -> null));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         JsonConfig.assign(Config.get(), new Config());
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
