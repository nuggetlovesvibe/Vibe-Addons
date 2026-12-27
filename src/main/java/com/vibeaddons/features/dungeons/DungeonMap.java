package com.vibeaddons.features.dungeons;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.qmap.HeadLayout;
import com.vibeaddons.features.dungeons.qmap.QScan;
import com.vibeaddons.features.dungeons.qmap.QScan.Door;
import com.vibeaddons.features.dungeons.qmap.QScan.DoorType;
import com.vibeaddons.features.dungeons.qmap.QScan.Mate;
import com.vibeaddons.features.dungeons.qmap.QScan.Room;
import com.vibeaddons.features.dungeons.qmap.QScan.State;
import com.vibeaddons.features.dungeons.qmap.QScan.Tile;
import com.vibeaddons.features.dungeons.qmap.QScan.Type;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Dungeon Map: quoi!'s dungeon map (jcnlk, GPL-3.0; scanner and layout from Odin by odtheking, BSD 3-Clause; see
 * qmap/). Every room it can read from the world shows up right away, darkened until you find it; rooms joined into
 * their real shapes, doors, names or secrets, checkmarks, the Mimic room, teammates' heads, and a secrets / crypts /
 * deaths line. Also drawn by the Leap Menu's map layout.
 */
public final class DungeonMap extends Feature {
   public static final DungeonMap INSTANCE = new DungeonMap();
   static final String[] LABELS = {"Checkmarks", "Secrets", "Room name", "Room name + secrets", "Secrets + puzzle name"};
   static final String[] NAMES = {"Off", "Holding leap", "Always"};
   private static final Set<Type> UNLABELLED = Set.of(Type.ENTRANCE, Type.FAIRY, Type.BLOOD);
   private static final Pattern TAB_SECRETS = Pattern.compile("Secrets Found: ([\\d.]+%)");
   private static final Pattern TAB_CRYPTS = Pattern.compile("Crypts: (\\d+)");
   private static final Pattern TAB_DEATHS = Pattern.compile("Deaths: \\(?(\\d+)\\)?");
   private static String infoLine = "";

   private DungeonMap() {
      super("dungeonmap", "Dungeon Map", "quoi!'s live dungeon map: every room, doors, names, secrets and your teammates' heads", Category.DUNGEONS, false);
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

   /** The map's height in its own units: 128, plus the info line. */
   private static int height() {
      return 128 + (c().info ? 10 : 0);
   }

   @Override
   public void init() {
      Config.get();
      // NoammAddons' scanner still runs for the features built on its room data.
      DungeonScan.init();
      DungeonScan.wanted = () -> SecretWaypoints.INSTANCE.isEnabled() || PuzzleSolvers.INSTANCE.isEnabled()
         || RoomNotifications.INSTANCE.isEnabled() || DungeonWaypoints.INSTANCE.isEnabled()
         || DungeonRecap.INSTANCE.isEnabled() || BloodCampHelper.INSTANCE.isEnabled() || DoorEsp.INSTANCE.isEnabled();
      QScan.init();
      QScan.wanted = () -> this.isEnabled() || LeapMenu.INSTANCE.isEnabled() && LeapMenu.c().layout == 2;
      HudPos def = new HudPos(0.005F, 0.01F);
      HudLayout.register(new PosElement("Dungeon Map", () -> c().pos, def, () -> 128, DungeonMap::height,
         g -> draw(g, true, false), () -> c().save(), this::isEnabled));
      SafeEvents.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("dungeon_map"), (g, delta) -> {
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
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tickFarChunks(mc);
            if (mc.player != null && mc.player.tickCount % 20 == 0 && this.isEnabled() && c().info && Dungeon.inDungeon()) {
               infoLine = readInfo(mc);
            }
         } catch (Throwable ignored) {
         }
      });
      SafeEvents.COLLECT_SUBMITS.register(ctx -> {
         Config c = c();
         if (!this.isEnabled() || !c.mimicEsp || QScan.mimicKilled || QScan.mimicRoom == null || Dungeon.inBoss()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            return;
         }
         for (BlockPos p : QScan.MIMIC_CHESTS) {
            if (mc.level.getBlockState(p).is(Blocks.TRAPPED_CHEST)) {
               AABB box = new AABB(p);
               com.vibeaddons.core.render.WorldBoxes.filled(ctx, box, 0x50000000 | c.mimicColor, true);
               com.vibeaddons.core.render.WorldBoxes.outline(ctx, box, 0xFF000000 | c.mimicColor, 2.0F, true);
            }
         }
      });
   }

   // ---------------------------------------------------------------- whole dungeon up front

   private static boolean farSent;

   /**
    * The server only sends chunks within the view distance you report, so rooms past it don't exist on your side
    * until you walk closer. In dungeons this asks for a 16-chunk radius (see PlayerInformationMixin). Your own render
    * distance, and so your FPS, stays the same.
    */
   public static boolean wantFarChunks() {
      return INSTANCE.isEnabled() && c().showUndiscovered && c().loadWholeDungeon && Dungeon.inDungeon();
   }

   private void tickFarChunks(Minecraft mc) {
      if (mc.player == null || mc.getConnection() == null || mc.player.tickCount % 10 != 0) {
         return;
      }
      boolean want = wantFarChunks();
      if (want != farSent) {
         farSent = want;
         mc.options.broadcastOptions();
      }
   }

   /** Secrets / crypts / deaths from the tab list. */
   private static String readInfo(Minecraft mc) {
      if (mc.getConnection() == null) {
         return "";
      }
      String secrets = null;
      String crypts = null;
      String deaths = null;
      for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
         Component dn = p.getTabListDisplayName();
         if (dn == null) {
            continue;
         }
         String s = Skyblock.strip(dn.getString());
         Matcher m;
         if (secrets == null && (m = TAB_SECRETS.matcher(s)).find()) {
            secrets = m.group(1);
         } else if (crypts == null && (m = TAB_CRYPTS.matcher(s)).find()) {
            crypts = m.group(1);
         } else if (deaths == null && (m = TAB_DEATHS.matcher(s)).find()) {
            deaths = m.group(1);
         }
      }
      StringBuilder sb = new StringBuilder();
      if (secrets != null) {
         sb.append("§6Secrets: §b").append(secrets).append("   ");
      }
      if (crypts != null) {
         int n = Integer.parseInt(crypts);
         sb.append(n >= 5 ? "§a" : "§c").append("Crypts: ").append(n).append("   ");
      }
      if (deaths != null) {
         int n = Integer.parseInt(deaths);
         sb.append("§cDeaths: ").append(n == 0 ? "§a" : "§c").append(n);
      }
      return sb.toString().trim();
   }

   // ---------------------------------------------------------------- drawing

   /** Map units → 128-space: scale and offset so the dungeon fills the box, centred. */
   private static float[] fit() {
      float baseW = Math.max(1, QScan.mapW * 16 + (QScan.mapW - 1) * 4);
      float baseH = Math.max(1, QScan.mapH * 16 + (QScan.mapH - 1) * 4);
      float s = 116.0F / Math.max(baseW, baseH);
      return new float[]{s, (128 - baseW * s) / 2.0F, (128 - baseH * s) / 2.0F};
   }

   /** Draws the map at the current pose origin, 128 wide. forLeap: names always on, no background. */
   public static void draw(GuiGraphicsExtractor g, boolean preview, boolean forLeap) {
      Config c = c();
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int h = forLeap ? 128 : height();
      if (!forLeap && !com.vibeaddons.core.hud.HudStyle.clear(c.transparent)) {
         boolean menuLook = com.vibeaddons.core.hud.HudStyle.menuLook() && c.background >>> 24 != 0;
         if (menuLook) {
            com.vibeaddons.core.hud.HudStyle.menuBox(g, 128, h, 1.0F);
         } else {
            Draw.roundFill(g, 0, 0, 128, h, c.radius, c.background);
         }
         if (!menuLook && c.borderWidth > 0) {
            int t = c.borderWidth;
            g.fill(0, 0, 128, t, c.border);
            g.fill(0, h - t, 128, h, c.border);
            g.fill(0, 0, t, h, c.border);
            g.fill(128 - t, 0, 128, h, c.border);
         }
      }
      if (!QScan.ready()) {
         String s = preview ? "Dungeon Map" : "Waiting for the dungeon...";
         g.text(font, s, 64 - font.width(s) / 2, 60, preview ? 0xFFFFFFFF : 0xFFAAAAAA, true);
         return;
      }
      float[] f = fit();
      g.pose().pushMatrix();
      g.pose().translate(f[1], f[2]);
      g.pose().scale(f[0], f[0]);
      for (Door d : QScan.DOORS) {
         if (!c.showUndiscovered && d.state == State.UNDISCOVERED) {
            continue;
         }
         g.fill(d.px(), d.pz(), d.px() + 4, d.pz() + 4, doorColour(d));
      }
      for (Room r : QScan.ROOMS) {
         if (!c.showUndiscovered && r.state == State.UNDISCOVERED) {
            continue;
         }
         tiles(g, r, roomColour(r));
      }
      for (Room r : QScan.ROOMS) {
         if (!c.showUndiscovered && r.state == State.UNDISCOVERED) {
            continue;
         }
         if (c.labels == 0) {
            checkmark(g, font, r);
         }
         label(g, font, r, forLeap);
      }
      if (!Dungeon.inBoss()) {
         heads(g, font, forLeap);
      }
      g.pose().popMatrix();
      if (!forLeap && c.info && !infoLine.isEmpty()) {
         float w = font.width(infoLine);
         float sc = Math.min(0.7F, 124.0F / Math.max(1, w));
         g.pose().pushMatrix();
         g.pose().translate(64, 129);
         g.pose().scale(sc, sc);
         g.text(font, infoLine, -font.width(infoLine) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      }
   }

   private static int darken(int rgb, boolean dark) {
      if (!dark) {
         return 0xFF000000 | rgb;
      }
      float m = 1.0F - c().darken / 100.0F;
      int r = Math.round((rgb >> 16 & 255) * m);
      int gr = Math.round((rgb >> 8 & 255) * m);
      int b = Math.round((rgb & 255) * m);
      return 0xFF000000 | r << 16 | gr << 8 | b;
   }

   private static int mix(int argb, int rgb, float t) {
      int r = Math.round((argb >> 16 & 255) * (1 - t) + (rgb >> 16 & 255) * t);
      int gr = Math.round((argb >> 8 & 255) * (1 - t) + (rgb >> 8 & 255) * t);
      int b = Math.round((argb & 255) * (1 - t) + (rgb & 255) * t);
      return 0xFF000000 | r << 16 | gr << 8 | b;
   }

   private static int roomColour(Room r) {
      Config c = c();
      int base = switch (r.data.type()) {
         case ENTRANCE -> c.entrance;
         case BLOOD -> c.blood;
         case FAIRY -> c.fairy;
         case PUZZLE -> c.puzzle;
         case TRAP -> c.trap;
         case CHAMPION -> c.miniboss;
         case RARE -> c.rare;
         case UNKNOWN -> c.unknown;
         default -> c.normal;
      };
      int col = darken(base, r.state == State.UNDISCOVERED || r.state == State.UNOPENED);
      if (c.mimicRoom && !QScan.mimicKilled && r == QScan.mimicRoom) {
         col = mix(col, c.mimicColor, 0.5F);
      }
      return col;
   }

   private static int doorColour(Door d) {
      Config c = c();
      int base = d.type == DoorType.BLOOD ? c.bloodDoor
         : d.type == DoorType.WITHER && d.mapLocked ? c.witherDoor
         : d.type == DoorType.ENTRANCE ? c.entranceDoor : c.normalDoor;
      return darken(base, d.state == State.UNDISCOVERED);
   }

   /** A room's cells, joined into its real shape: neighbours share the 4-unit gap, L corners stay square. */
   private static void tiles(GuiGraphicsExtractor g, Room r, int col) {
      List<Tile> list = new ArrayList<>(r.tiles);
      if (list.isEmpty()) {
         return;
      }
      Set<Long> at = new HashSet<>();
      for (Tile t : list) {
         at.add(key(t.px(), t.pz()));
      }
      Set<Long> lCorners = new HashSet<>();
      for (Tile t : list) {
         int x = t.px();
         int z = t.pz();
         boolean n = at.contains(key(x, z - 20));
         boolean s = at.contains(key(x, z + 20));
         boolean w = at.contains(key(x - 20, z));
         boolean e = at.contains(key(x + 20, z));
         boolean line = n && s || w && e;
         boolean square = n && e && at.contains(key(x + 20, z - 20)) || n && w && at.contains(key(x - 20, z - 20))
            || s && e && at.contains(key(x + 20, z + 20)) || s && w && at.contains(key(x - 20, z + 20));
         int links = (n ? 1 : 0) + (s ? 1 : 0) + (w ? 1 : 0) + (e ? 1 : 0);
         if (links == 2 && !line && !square) {
            lCorners.add(key(x, z));
         }
      }
      int radius = c().roomRadius;
      for (Tile t : list) {
         int x = t.px();
         int z = t.pz();
         boolean isL = lCorners.contains(key(x, z));
         boolean n = at.contains(key(x, z - 20));
         boolean s = at.contains(key(x, z + 20));
         boolean w = at.contains(key(x - 20, z));
         boolean e = at.contains(key(x + 20, z));
         int ng = gap(n, isL, lCorners.contains(key(x, z - 20)));
         int sg = gap(s, isL, lCorners.contains(key(x, z + 20)));
         int wg = gap(w, isL, lCorners.contains(key(x - 20, z)));
         int eg = gap(e, isL, lCorners.contains(key(x + 20, z)));
         int x0 = x - wg;
         int z0 = z - ng;
         int width = 16 + wg + eg;
         int height = 16 + ng + sg;
         if (radius > 0 && !n && !s && !w && !e) {
            Draw.roundFill(g, x0, z0, width, height, radius, col);
         } else {
            g.fill(x0, z0, x0 + width, z0 + height, col);
         }
         // Bridges toward joined neighbours, reaching the diagonal one when it's part of the room too.
         if (n) {
            int a = at.contains(key(x - 20, z - 20)) ? -1 : wg;
            int b = at.contains(key(x + 20, z - 20)) ? width + 1 : width - eg;
            g.fill(x0 + a, z0 - 2, x0 + b, z0 + 2, col);
         }
         if (s) {
            int a = at.contains(key(x - 20, z + 20)) ? -1 : wg;
            int b = at.contains(key(x + 20, z + 20)) ? width + 1 : width - eg;
            g.fill(x0 + a, z0 + height - 2, x0 + b, z0 + height + 2, col);
         }
         if (w) {
            int a = at.contains(key(x - 20, z - 20)) ? -1 : ng;
            int b = at.contains(key(x - 20, z + 20)) ? height + 1 : height - sg;
            g.fill(x0 - 2, z0 + a, x0 + 2, z0 + b, col);
         }
         if (e) {
            int a = at.contains(key(x + 20, z - 20)) ? -1 : ng;
            int b = at.contains(key(x + 20, z + 20)) ? height + 1 : height - sg;
            g.fill(x0 + width - 2, z0 + a, x0 + width + 2, z0 + b, col);
         }
      }
   }

   private static int gap(boolean exists, boolean isL, boolean nextIsL) {
      return !exists || isL ? 0 : nextIsL ? 4 : 2;
   }

   private static long key(int x, int z) {
      return (long)x << 32 | z & 0xFFFFFFFFL;
   }

   private static int textColour(Room r) {
      return switch (r.state) {
         case CLEARED -> 0xFFFFFFFF;
         case GREEN -> 0xFF55FF55;
         case FAILED -> 0xFFFF5555;
         default -> 0xFFAAAAAA;
      };
   }

   private static void checkmark(GuiGraphicsExtractor g, Font font, Room r) {
      if (r.tiles.isEmpty() || r.data.type() == Type.ENTRANCE || r.data.type() == Type.FAIRY) {
         return;
      }
      String m;
      int col;
      switch (r.state) {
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
         default -> {
            return;
         }
      }
      int[] p = r.textPlacement();
      float sc = 1.1F * c().checkScale;
      g.pose().pushMatrix();
      g.pose().translate(p[0] + 8, p[1] + 8);
      g.pose().scale(sc, sc);
      g.text(font, m, -font.width(m) / 2, -4, col, true);
      g.pose().popMatrix();
   }

   private static void label(GuiGraphicsExtractor g, Font font, Room r, boolean forLeap) {
      Config c = c();
      if (r.tiles.isEmpty() || !r.identified() || UNLABELLED.contains(r.data.type()) || c.labels == 0) {
         return;
      }
      String secrets = r.data.secrets() == 0 ? "0" : r.secretsFound() + "/" + r.data.secrets();
      List<String> lines = new ArrayList<>();
      String[] words = r.name().split(" ");
      switch (c.labels) {
         case 1 -> lines.add(secrets);
         case 2 -> lines.addAll(List.of(words));
         case 3 -> {
            lines.addAll(List.of(words));
            if (r.data.secrets() > 0) {
               lines.add(secrets);
            }
         }
         default -> {
            if (r.data.type() == Type.PUZZLE || r.data.secrets() == 0) {
               lines.addAll(List.of(words));
            } else {
               lines.add(secrets);
            }
         }
      }
      // Fit to the room's footprint (L and 2x2 rooms use a safe box).
      int minX = Integer.MAX_VALUE;
      int maxX = Integer.MIN_VALUE;
      int minZ = Integer.MAX_VALUE;
      int maxZ = Integer.MIN_VALUE;
      for (Tile t : r.tiles) {
         minX = Math.min(minX, t.px());
         maxX = Math.max(maxX, t.px());
         minZ = Math.min(minZ, t.pz());
         maxZ = Math.max(maxZ, t.pz());
      }
      int bw = maxX - minX + 16;
      int bh = maxZ - minZ + 16;
      if (bw > 16 && bh > 16) {
         bw = 32;
         bh = r.tiles.size() == 3 ? 16 : 32;
      }
      // Text height in map units (one line of the Minecraft font is 9 tall).
      float size = Math.min(3.6F * c.textScale * 1.6F, (float)bh / lines.size());
      if (c.fitText) {
         float maxW = 0;
         for (String l : lines) {
            maxW = Math.max(maxW, font.width(l));
         }
         if (maxW > 0) {
            size = Math.min(size, bw / maxW * 9.0F);
         }
      }
      float sc = size / 9.0F;
      int[] p = r.textPlacement();
      float cx = p[0] + 8.0F;
      float top = p[1] + 8.0F - lines.size() * size / 2.0F;
      int col = textColour(r);
      for (int i = 0; i < lines.size(); i++) {
         String l = lines.get(i);
         g.pose().pushMatrix();
         g.pose().translate(cx, top + i * size);
         g.pose().scale(sc, sc);
         g.text(font, l, -font.width(l) / 2, 0, col, c.shadow);
         g.pose().popMatrix();
      }
   }

   private static long spreadAt;

   private static void heads(GuiGraphicsExtractor g, Font font, boolean forLeap) {
      Config c = c();
      boolean names = forLeap || c.names == 2 || c.names == 1 && holdingLeap();
      Mate self = null;
      List<Mate> others = new ArrayList<>();
      for (Mate m : QScan.MATES) {
         if (m.dead || QScan.drawPos(m) == null) {
            continue;
         }
         if (m.self) {
            self = m;
         } else {
            others.add(m);
         }
      }
      // With names up you're picking someone: move stacked heads apart. Otherwise they stay exactly where they are.
      if (names) {
         long now = System.nanoTime();
         QScan.spread(others, 10.5F * c.headScale, 1.0F - (float)Math.exp((spreadAt - now) / 80_000_000.0));
         spreadAt = now;
      }
      // You go on top, except when leaping: there you'd cover the teammate you want to click.
      boolean drawSelf = self != null && (c.ownHead || forLeap);
      if (drawSelf && names) {
         head(g, self, self.drawX, self.drawZ);
      }
      for (Mate m : others) {
         head(g, m, m.drawX + (names ? m.offX : 0), m.drawZ + (names ? m.offZ : 0));
      }
      if (drawSelf && !names) {
         head(g, self, self.drawX, self.drawZ);
      }
      if (!names) {
         return;
      }
      float half = 5.0F * c.headScale;
      List<float[]> taken = new ArrayList<>();
      for (Mate m : others) {
         float x = m.drawX + m.offX;
         float z = m.drawZ + m.offZ;
         taken.add(new float[]{x - half, z - half, x + half, z + half});
      }
      for (Mate m : others) {
         float x = m.drawX + m.offX;
         float w = (font.width(m.name) + 4) * c.nameScale;
         float h = 11 * c.nameScale;
         float top = HeadLayout.nameTop(taken, x, m.drawZ + m.offZ, half, w, h);
         taken.add(new float[]{x - w / 2, top, x + w / 2, top + h});
         int tw = font.width(m.name);
         g.pose().pushMatrix();
         g.pose().translate(x, top);
         g.pose().scale(c.nameScale, c.nameScale);
         // A dark plate, so names stay readable over room names.
         g.fill(-tw / 2 - 2, 0, tw - tw / 2 + 2, 11, 0xB0000000);
         g.text(font, m.name, -tw / 2, 1, c.classNames ? Dungeon.classColor(m.clazz) : 0xFFFFFFFF, true);
         g.pose().popMatrix();
      }
   }

   private static void head(GuiGraphicsExtractor g, Mate m, float x, float z) {
      Config c = c();
      g.pose().pushMatrix();
      g.pose().translate(x, z);
      g.pose().rotate((float)Math.toRadians(m.drawYaw + 180.0F));
      g.pose().scale(c.headScale, c.headScale);
      if (c.heads) {
         if (c.headBorder > 0) {
            float b = 4.0F + c.headBorder * 0.25F;
            int col = c.classBorder ? Dungeon.classColor(m.clazz) : 0xFF000000;
            g.pose().pushMatrix();
            g.pose().scale(b / 4.0F, b / 4.0F);
            g.fill(-4, -4, 4, 4, col);
            g.pose().popMatrix();
         }
         PlayerFaceExtractor.extractRenderState(g, skin(m.name), -4, -4, 8);
      } else {
         // A plain arrow when heads are off.
         int col = c.classBorder ? Dungeon.classColor(m.clazz) : 0xFFFFFFFF;
         g.fill(-1, -4, 1, 3, col);
         g.fill(-2, -2, 2, -1, col);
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

   /** Whether the map has anything to show yet (the Leap Menu's map layout waits for this). */
   public static boolean ready() {
      return QScan.ready();
   }

   /** 128-space position of a teammate's head, or null. */
   public static float[] headAt(String name) {
      Mate m = QScan.mate(name);
      if (m == null || m.dead || !QScan.ready() || Float.isNaN(m.x)) {
         return null;
      }
      float[] f = fit();
      float x = Float.isNaN(m.drawX) ? m.x : m.drawX;
      float z = Float.isNaN(m.drawX) ? m.z : m.drawZ;
      return new float[]{f[1] + (x + m.offX) * f[0], f[2] + (z + m.offZ) * f[0]};
   }

   /** Head radius in 128-space, for the Leap Menu's click targets. */
   public static float headRadius() {
      return 4.0F * c().headScale * fit()[0];
   }

   // ---------------------------------------------------------------- config & settings

   public static final class Config {
      private static Config instance;
      public HudPos pos = new HudPos(0.005F, 0.01F);
      public boolean hideInBoss = true;
      public boolean info = true;
      public int labels = 2;
      public boolean fitText = true;
      public float textScale = 1.0F;
      public float checkScale = 1.0F;
      public boolean shadow = true;
      public int roomRadius = 2;
      public int radius = 4;
      /** Rooms read from the world before you find them, darkened (quoi! always shows these). */
      public boolean showUndiscovered = true;
      public boolean loadWholeDungeon = true;
      public int darken = 40;
      public boolean mimicRoom = true;
      public boolean mimicEsp = false;
      public int mimicColor = 0xFF5555;
      public boolean heads = true;
      public boolean ownHead = true;
      public int names = 1;
      public float headScale = 1.0F;
      public float nameScale = 0.5F;
      public int headBorder = 2;
      public boolean classBorder = true;
      public boolean classNames = true;
      public int background = 0xCC000000;
      /** No background or border, just the rooms. */
      public boolean transparent = false;
      public int border = 0x40FFFFFF;
      public int borderWidth = 0;
      // Room colours (RGB), quoi!'s defaults.
      public int normal = 0x6B3A11;
      public int entrance = 0x51FF00;
      public int puzzle = 0x750085;
      public int trap = 0xD87F33;
      public int miniboss = 0xFEDF00;
      public int blood = 0xFF0000;
      public int fairy = 0xE000FF;
      public int rare = 0xFFFF55;
      public int unknown = 0xAAAAAA;
      // Door colours (RGB).
      public int normalDoor = 0xFF8400;
      public int witherDoor = 0x28EE01;
      public int bloodDoor = 0x00E7A9;
      public int entranceDoor = 0x51FF00;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dungeonmap-quoi", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dungeonmap-quoi", this);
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
         this.rows.add(new Toggle("Off in boss room (every floor)", () -> c.hideInBoss, v -> c.hideInBoss = v));
         this.rows.add(new Toggle("Secrets / crypts / deaths line", () -> c.info, v -> c.info = v));
         this.rows.add(new Header("Rooms"));
         this.rows.add(new Dropdown("Room text", LABELS, () -> c.labels, v -> c.labels = v));
         this.rows.add(new Toggle("Shrink text to fit the room", () -> c.fitText, v -> c.fitText = v));
         this.rows.add(new Slider("Text size", 0.5, 3.0, 0.05, () -> c.textScale, v -> c.textScale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Slider("Checkmark size", 0.3, 1.5, 0.1, () -> c.checkScale, v -> c.checkScale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Toggle("Text shadow", () -> c.shadow, v -> c.shadow = v));
         this.rows.add(new Slider("Room corner radius", 0, 6, 1, () -> c.roomRadius, v -> c.roomRadius = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Header("Undiscovered rooms"));
         this.rows.add(new Toggle("Show rooms you haven't found", () -> c.showUndiscovered, v -> c.showUndiscovered = v));
         this.rows.add(new Toggle("Load the whole dungeon at the start", () -> c.loadWholeDungeon, v -> c.loadWholeDungeon = v));
         this.rows.add(new Slider("Darken", 0, 100, 5, () -> c.darken, v -> c.darken = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Highlight Mimic room (F6/F7)", () -> c.mimicRoom, v -> c.mimicRoom = v));
         this.rows.add(new Toggle("Mimic chest ESP", () -> c.mimicEsp, v -> c.mimicEsp = v));
         this.rows.add(new Header("Players"));
         this.rows.add(new Toggle("Player heads", () -> c.heads, v -> c.heads = v));
         this.rows.add(new Toggle("Your own head", () -> c.ownHead, v -> c.ownHead = v));
         this.rows.add(new Dropdown("Player names", NAMES, () -> c.names, v -> c.names = v));
         this.rows.add(new Slider("Head size", 0.5, 3.0, 0.1, () -> c.headScale, v -> c.headScale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Slider("Name size", 0.2, 1.5, 0.05, () -> c.nameScale, v -> c.nameScale = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
         this.rows.add(new Slider("Head border", 0, 6, 1, () -> c.headBorder, v -> c.headBorder = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Toggle("Class coloured border", () -> c.classBorder, v -> c.classBorder = v));
         this.rows.add(new Toggle("Class coloured names", () -> c.classNames, v -> c.classNames = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Slider("Background opacity", 0, 100, 5, () -> (c.background >>> 24) * 100.0 / 255.0,
            v -> c.background = Math.round((float)(v * 2.55)) << 24, v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Corner radius", 0, 10, 1, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> Math.round(v) + "px"));
         this.rows.add(new Slider("Border", 0, 4, 1, () -> c.borderWidth, v -> c.borderWidth = (int)Math.round(v), v -> Math.round(v) + "px"));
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
