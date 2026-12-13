package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.RoomDb;
import com.vibeaddons.features.dungeons.map.RoomDb.Secret;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Secret Waypoints: boxes on every secret of the room you're in (chests, items, bats, wither essence, redstone keys and
 * levers), each type in its own colour. A secret disappears once you get it, and the whole room once it's cleared green.
 * Needs the room data and the room's rotation, from the Dungeon Map scanner. Ported from NoammAddons' secret waypoints
 * (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class SecretWaypoints extends Feature {
   public static final SecretWaypoints INSTANCE = new SecretWaypoints();
   static final String[] MODES = {"Fill", "Outline", "Filled outline"};

   private final Set<BlockPos> done = new HashSet<>();
   private Object level;

   private SecretWaypoints() {
      super("secretwaypoints", "Secret Waypoints", "Shows every secret in the room you're in until you get it", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✦";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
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
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (world.isClientSide() && this.isEnabled() && Dungeon.inClear()) {
            BlockPos pos = hit.getBlockPos();
            Block b = world.getBlockState(pos).getBlock();
            Secret type = b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST ? Secret.CHEST : b == Blocks.LEVER ? Secret.LEVER
               : b == Blocks.PLAYER_HEAD || b == Blocks.PLAYER_WALL_HEAD ? Secret.WITHER : null;
            if (type == Secret.WITHER) {
               this.found(Secret.WITHER, pos, 0);
               this.found(Secret.REDSTONE_KEY, pos, 0);
            } else if (type != null) {
               this.found(type, pos, 0);
            }
         }
         return InteractionResult.PASS;
      });
      PacketHooks.register(packet -> {
         if (!this.isEnabled() || !Dungeon.inClear()) {
            return false;
         }
         Minecraft mc = Minecraft.getInstance();
         if (packet instanceof ClientboundSoundPacket s && s.getSound().value() == SoundEvents.BAT_DEATH) {
            this.found(Secret.BAT, BlockPos.containing(s.getX(), s.getY(), s.getZ()), 144);
         } else if (packet instanceof ClientboundTakeItemEntityPacket t && mc.player != null && t.getPlayerId() == mc.player.getId()
            && mc.level != null) {
            Entity item = mc.level.getEntity(t.getItemId());
            if (item != null) {
               this.found(Secret.ITEM, item.blockPosition(), 25);
            }
         }
         return false;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /** Marks the secret of this type at pos (or the closest within maxDist², for bats and items) as done. */
   private void found(Secret type, BlockPos pos, int maxDist) {
      DungeonScan.Unique room = DungeonScan.currentRoom;
      if (room == null) {
         return;
      }
      List<BlockPos> list = room.secrets.get(type);
      if (list == null) {
         return;
      }
      BlockPos best = null;
      double bestD = Double.MAX_VALUE;
      for (BlockPos p : list) {
         double d = p.distSqr(pos);
         if (d < bestD) {
            bestD = d;
            best = p;
         }
      }
      if (best != null && bestD <= maxDist) {
         this.done.add(best);
      }
   }

   private void render(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != this.level) {
         this.level = mc.level;
         this.done.clear();
      }
      if (!this.isEnabled() || mc.level == null || !Dungeon.inClear()) {
         return;
      }
      DungeonScan.Unique room = DungeonScan.currentRoom;
      if (room == null || room.rotation == null || room.main == null || room.main.state == DungeonScan.State.GREEN) {
         return;
      }
      Config c = c();
      boolean fill = c.mode == 0 || c.mode == 2;
      boolean outline = c.mode == 1 || c.mode == 2;
      int alpha = Math.round(c.opacity * 2.55F) << 24;
      for (Map.Entry<Secret, List<BlockPos>> e : room.secrets.entrySet()) {
         Secret type = e.getKey();
         if (!c.shows(type)) {
            continue;
         }
         int rgb = Palette.rgb(c.color(type), 0) & 0xFFFFFF;
         for (BlockPos p : e.getValue()) {
            if (this.done.contains(p)) {
               continue;
            }
            Block b = mc.level.getBlockState(p).getBlock();
            // Keys / essence are skulls: gone once someone takes them.
            if ((type == Secret.REDSTONE_KEY || type == Secret.WITHER) && b != Blocks.PLAYER_HEAD && b != Blocks.PLAYER_WALL_HEAD) {
               continue;
            }
            AABB box = new AABB(p);
            if (fill) {
               WorldBoxes.filled(ctx, box, alpha | rgb, c.throughWalls);
            }
            if (outline) {
               WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
            }
         }
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         RoomDb.ensureLoaded();
      }
   }

   public static final class Config {
      private static Config instance;
      public int mode = 2;
      public boolean throughWalls = true;
      public int opacity = 35;
      public float lineWidth = 2.0F;
      public boolean chests = true;
      public boolean items = true;
      public boolean bats = true;
      public boolean essence = true;
      public boolean keys = true;
      public boolean levers = true;
      // Palette indices.
      public int chestColor = 13;
      public int itemColor = 11;
      public int batColor = 10;
      public int essenceColor = 7;
      public int keyColor = 12;
      public int leverColor = 14;

      boolean shows(Secret s) {
         return switch (s) {
            case CHEST -> this.chests;
            case ITEM -> this.items;
            case BAT -> this.bats;
            case WITHER -> this.essence;
            case REDSTONE_KEY -> this.keys;
            case LEVER -> this.levers;
         };
      }

      int color(Secret s) {
         return switch (s) {
            case CHEST -> this.chestColor;
            case ITEM -> this.itemColor;
            case BAT -> this.batColor;
            case WITHER -> this.essenceColor;
            case REDSTONE_KEY -> this.keyColor;
            case LEVER -> this.leverColor;
         };
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("secretwaypoints", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("secretwaypoints", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Secret Waypoints", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Look"));
         this.rows.add(new Dropdown("Mode", MODES, () -> c.mode, v -> c.mode = v));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Slider("Fill opacity", 0, 100, 5, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format(java.util.Locale.ROOT, "%.1f", v)));
         this.rows.add(new Header("Secrets"));
         this.rows.add(new Toggle("Chests", () -> c.chests, v -> c.chests = v));
         this.rows.add(new ColorPicker("Chest colour", () -> c.chestColor, v -> c.chestColor = v));
         this.rows.add(new Toggle("Items", () -> c.items, v -> c.items = v));
         this.rows.add(new ColorPicker("Item colour", () -> c.itemColor, v -> c.itemColor = v));
         this.rows.add(new Toggle("Bats", () -> c.bats, v -> c.bats = v));
         this.rows.add(new ColorPicker("Bat colour", () -> c.batColor, v -> c.batColor = v));
         this.rows.add(new Toggle("Wither essence", () -> c.essence, v -> c.essence = v));
         this.rows.add(new ColorPicker("Essence colour", () -> c.essenceColor, v -> c.essenceColor = v));
         this.rows.add(new Toggle("Redstone keys", () -> c.keys, v -> c.keys = v));
         this.rows.add(new ColorPicker("Key colour", () -> c.keyColor, v -> c.keyColor = v));
         this.rows.add(new Toggle("Levers", () -> c.levers, v -> c.levers = v));
         this.rows.add(new ColorPicker("Lever colour", () -> c.leverColor, v -> c.leverColor = v));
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
