package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.BloodRoute;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.RoomDb;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Door ESP: unopened Wither (coal) and Blood (red terracotta) doors, coloured by whether you have the key, plus a
 * box and tracer to Wither / Blood keys lying in the world.
 * Door grid and key messages from NoammAddons' DoorESP / DoorKeys (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class DoorEsp extends Feature {
   public static final DoorEsp INSTANCE = new DoorEsp();
   static final String[] STYLES = {"Outline", "Filled", "Filled + Outline"};

   private record Door(AABB box, boolean blood, boolean fairy) {
   }

   private final List<Door> doors = new ArrayList<>();
   /** Way from the entrance to blood, as points at door height. */
   private final List<Vec3> route = new ArrayList<>();
   private Entity key;
   private boolean keyIsBlood;
   private boolean hasWitherKey;
   private boolean hasBloodKey;
   private int tick;

   private DoorEsp() {
      super("dooresp", "Door & Key ESP", "Highlights Wither and Blood doors and the keys that open them", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "▮";
   }

   @Override
   public int iconColor() {
      return 0xFFFF6B6B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay) {
            this.onChat(Skyblock.strip(message.getString()).trim());
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   private void onChat(String s) {
      if (s.endsWith("has obtained Wither Key!") || s.equals("A Wither Key was picked up!")
         || s.contains("This key can only be used to open") && s.contains("WITHER")) {
         this.hasWitherKey = true;
      } else if (s.endsWith("has obtained Blood Key!") || s.equals("A Blood Key was picked up!")
         || s.contains("This key can only be used to open") && s.contains("BLOOD")) {
         this.hasBloodKey = true;
      } else if (s.endsWith("opened a WITHER door!")) {
         this.hasWitherKey = false;
      } else if (s.startsWith("The BLOOD DOOR has been opened")) {
         this.hasBloodKey = false;
      }
   }

   private void reset() {
      this.doors.clear();
      this.route.clear();
      this.key = null;
      this.hasWitherKey = false;
      this.hasBloodKey = false;
   }

   private void onTick(Minecraft mc) {
      if (mc.level == null || mc.player == null || !this.isEnabled() || !Dungeon.inClear()) {
         this.reset();
         return;
      }
      if (++this.tick % 10 != 0) {
         return;
      }
      Config c = c();
      // Rooms sit on a 32-block grid from (-185, -185); doors are the half-steps between two rooms.
      this.doors.clear();
      if (c.doors) {
         for (int gx = 0; gx <= 10; gx++) {
            for (int gz = 0; gz <= 10; gz++) {
               if ((gx + gz) % 2 == 0) {
                  continue;
               }
               int x = -185 + gx * 16;
               int z = -185 + gz * 16;
               Block b = mc.level.getBlockState(new BlockPos(x, 69, z)).getBlock();
               boolean wither = b == Blocks.COAL_BLOCK;
               boolean blood = !wither && "red_terracotta".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath());
               if (wither || blood) {
                  this.doors.add(new Door(new AABB(x - 1, 69, z - 1, x + 2, 73, z + 2), blood, c.fairyDoor && fairyDoor(gx, gz)));
               }
            }
         }
      }
      this.route.clear();
      if (c.route) {
         for (int i : BloodRoute.current()) {
            this.route.add(new Vec3(-185 + i % 11 * 16 + 0.5, 70.5, -185 + i / 11 * 16 + 0.5));
         }
      }
      this.key = null;
      if (c.witherKey || c.bloodKey) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ArmorStand s && s.hasCustomName()) {
               String n = Skyblock.strip(s.getCustomName().getString());
               if (c.witherKey && n.equals("Wither Key") || c.bloodKey && n.equals("Blood Key")) {
                  this.key = e;
                  this.keyIsBlood = n.startsWith("Blood");
                  break;
               }
            }
         }
      }
   }

   /** Whether the door at this grid cell leads into the fairy room. */
   private static boolean fairyDoor(int gx, int gz) {
      int cell = gz * 11 + gx;
      int step = gx % 2 == 1 ? 1 : 11;
      for (int n : new int[]{cell - step, cell + step}) {
         DungeonScan.Tile t = DungeonScan.GRID[n];
         if (t != null && !t.door && t.data != null && t.data.type() == RoomDb.Type.FAIRY) {
            return true;
         }
      }
      return false;
   }

   private void box(LevelRenderContext ctx, AABB box, int color, Config c) {
      int rgb = Palette.rgb(color);
      if (c.style != 0) {
         WorldBoxes.filled(ctx, box, Math.round(c.fillOpacity * 2.55F) << 24 | rgb, c.throughWalls);
      }
      if (c.style != 1) {
         WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
      }
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || mc.level == null || mc.player == null) {
         return;
      }
      Config c = c();
      for (Door d : this.doors) {
         boolean has = d.blood() ? this.hasBloodKey : this.hasWitherKey;
         this.box(ctx, d.box(), has ? c.hasKeyColor : d.fairy() ? c.fairyColor : c.noKeyColor, c);
      }
      for (int i = 0; i + 1 < this.route.size(); i++) {
         WorldBoxes.line(ctx, this.route.get(i), this.route.get(i + 1), 0xFF000000 | Palette.rgb(c.routeColor), c.lineWidth, c.throughWalls);
      }
      Entity k = this.key;
      if (k != null && k.isAlive()) {
         float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 p = k.getPosition(pt);
         int col = this.keyIsBlood ? c.bloodKeyColor : c.witherKeyColor;
         this.box(ctx, new AABB(p.x - 0.4, p.y + 1.2, p.z - 0.4, p.x + 0.4, p.y + 2.0, p.z + 0.4), col, c);
         if (c.tracer) {
            Vec3 cam = ctx.levelState().cameraRenderState.pos;
            Vec3 from = cam.add(mc.player.getViewVector(pt));
            WorldBoxes.line(ctx, from, new Vec3(p.x, p.y + 1.6, p.z), 0xFF000000 | Palette.rgb(col), c.lineWidth, true);
         }
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.reset();
   }

   public static final class Config {
      private static Config instance;
      public boolean doors = true;
      public int noKeyColor = 12;
      public int hasKeyColor = 10;
      public boolean fairyDoor = true;
      public int fairyColor = 13;
      public boolean route = false;
      public int routeColor = 11;
      public boolean witherKey = true;
      public int witherKeyColor = 8;
      public boolean bloodKey = true;
      public int bloodKeyColor = 4;
      public boolean tracer = true;
      public int style = 2;
      public boolean throughWalls = true;
      public float lineWidth = 2.5F;
      public int fillOpacity = 20;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dooresp", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dooresp", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Door & Key ESP", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Doors"));
         this.rows.add(new Toggle("Wither & Blood doors", () -> c.doors, v -> c.doors = v));
         this.rows.add(new ColorPicker("No key color", () -> c.noKeyColor, v -> c.noKeyColor = v));
         this.rows.add(new ColorPicker("Has key color", () -> c.hasKeyColor, v -> c.hasKeyColor = v));
         this.rows.add(new Toggle("Mark the fairy room door", () -> c.fairyDoor, v -> c.fairyDoor = v));
         this.rows.add(new ColorPicker("Fairy door color", () -> c.fairyColor, v -> c.fairyColor = v));
         this.rows.add(new Toggle("Line from entrance to blood", () -> c.route, v -> c.route = v));
         this.rows.add(new ColorPicker("Line color", () -> c.routeColor, v -> c.routeColor = v));
         this.rows.add(new Header("Keys"));
         this.rows.add(new Toggle("Wither Key", () -> c.witherKey, v -> c.witherKey = v));
         this.rows.add(new ColorPicker("Wither Key color", () -> c.witherKeyColor, v -> c.witherKeyColor = v));
         this.rows.add(new Toggle("Blood Key", () -> c.bloodKey, v -> c.bloodKey = v));
         this.rows.add(new ColorPicker("Blood Key color", () -> c.bloodKeyColor, v -> c.bloodKeyColor = v));
         this.rows.add(new Toggle("Tracer to key", () -> c.tracer, v -> c.tracer = v));
         this.rows.add(new Header("Style"));
         this.rows.add(new Dropdown("Box style", STYLES, () -> c.style, v -> c.style = v));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format(java.util.Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider("Fill opacity", 5.0, 100.0, 5.0, () -> c.fillOpacity, v -> c.fillOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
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
