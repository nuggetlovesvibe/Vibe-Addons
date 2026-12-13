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
import java.util.Locale;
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
            if (t == null || t.state == State.UNDISCOVERED || t.door && doorHidden(t)) {
               continue;
            }
            int color = color(t);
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
            if (!t.door && (t.data == null || t.data.isUnknown()) && xe && ye) {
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
      Config c = c();
      if (t.state == State.UNOPENED) {
         return 0xFF000000 | c.unopened;
      }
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
         if (type == RoomDb.Type.ENTRANCE || type == RoomDb.Type.FAIRY || u.main.state == State.UNDISCOVERED) {
            continue;
         }
         int[] cellPos = u.labelCell(c.centerLabels);
         float cx = cellPos[0] / 2.0F * cell + half;
         float cy = cellPos[1] / 2.0F * cell + half;
         State st = u.main.state;
         if (st == State.UNOPENED) {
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
