package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Highlights the inactive terminals of the Goldor section you're in, ported from NoammAddons' Terminal ESP
 * (https://github.com/Noamm9/NoammAddons, CC0), with a label and a flash when you click one.
 */
public final class TerminalWaypoints extends Feature {
   public static final TerminalWaypoints INSTANCE = new TerminalWaypoints();
   private static final Vec3[][] TERMINALS = {
      {v(110, 113, 73), v(110, 119, 79), v(90, 112, 92), v(90, 122, 101)},
      {v(68, 109, 122), v(59, 119, 123), v(47, 109, 122), v(39, 108, 142), v(40, 124, 123)},
      {v(-2, 109, 112), v(-2, 119, 93), v(18, 123, 93), v(-2, 109, 77)},
      {v(41, 109, 30), v(44, 121, 30), v(67, 109, 30), v(72, 114, 47)}
   };
   /** Inactive terminal stand id -> section 1-4. */
   private final Map<Integer, Integer> stands = new HashMap<>();
   private final Map<Integer, Long> hitAt = new HashMap<>();

   private TerminalWaypoints() {
      super("terminalwaypoints", "Terminal Waypoints", "Highlights the inactive terminals in your Goldor section", Category.DUNGEONS, false);
   }

   private static Vec3 v(double x, double y, double z) {
      return new Vec3(x, y, z);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFF845EF7;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private InteractionResult hit(Entity e) {
      if (this.isEnabled() && this.stands.containsKey(e.getId())) {
         this.hitAt.put(e.getId(), System.currentTimeMillis());
      }
      return InteractionResult.PASS;
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.stands.clear();
            if (!this.isEnabled() || mc.level == null || mc.player == null || F7.phase() != 3) {
               return;
            }
            for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(80.0), a -> a.hasCustomName())) {
               if (!Skyblock.strip(a.getCustomName().getString()).equals("Inactive Terminal")) {
                  continue;
               }
               for (int s = 0; s < TERMINALS.length; s++) {
                  for (Vec3 t : TERMINALS[s]) {
                     if (a.distanceToSqr(t) <= 2.25) {
                        this.stands.put(a.getId(), s + 1);
                     }
                  }
               }
            }
         } catch (Throwable ignored) {
            // A bug here skips this tick/frame instead of crashing the game.
         }
      });
      UseEntityCallback.EVENT.register((p, lvl, hand, e, hit) -> this.hit(e));
      AttackEntityCallback.EVENT.register((p, lvl, hand, e, hit) -> this.hit(e));
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (!this.isEnabled() || this.stands.isEmpty() || mc.level == null) {
               return;
            }
            Config c = Config.get();
            int section = F7.section();
            long now = System.currentTimeMillis();
            for (Map.Entry<Integer, Integer> en : this.stands.entrySet()) {
               if (c.onlySection && section != 0 && en.getValue() != section) {
                  continue;
               }
               Entity e = mc.level.getEntity(en.getKey());
               if (e == null) {
                  continue;
               }
               float flash = c.flash ? Math.max(0.0F, 1.0F - (now - this.hitAt.getOrDefault(e.getId(), 0L) - 250L) / 200.0F) : 0.0F;
               flash = Math.min(1.0F, flash);
               int rgb = lerp(Palette.rgb(c.color, 0.0F), Palette.rgb(c.flashColor, 0.0F), flash);
               AABB box = e.getBoundingBox();
               if (c.mode != 0) {
                  WorldBoxes.filled(ctx, box, Math.round(c.alpha * 2.55F) << 24 | rgb, c.throughWalls);
               }
               if (c.mode != 1) {
                  WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
               }
               if (c.label) {
                  WorldBoxes.text(ctx, new Vec3(e.getX(), box.maxY + 0.4, e.getZ()), "Terminal", rgb, 1.2F, c.throughWalls);
               }
            }
         } catch (Throwable ignored) {
            // A bug here skips this tick/frame instead of crashing the game.
         }
      });
   }

   private static int lerp(int a, int b, float t) {
      int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
      int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
      int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
      return r << 16 | g << 8 | bl;
   }

   public static final class Config {
      private static Config instance;
      public int mode = 2;
      public int color = 17;
      public int alpha = 35;
      public float lineWidth = 2.5F;
      public boolean throughWalls = false;
      public boolean label = true;
      public boolean onlySection = true;
      public boolean flash = true;
      public int flashColor = 12;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("terminalwaypoints", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("terminalwaypoints", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Terminal Waypoints", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Style", new String[]{"Outline", "Fill", "Fill + outline"}, () -> c.mode, v -> c.mode = v));
         this.rows.add(new ColorPicker("Colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Fill opacity", 0, 100, 1, () -> c.alpha, v -> c.alpha = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Slider("Line width", 1, 10, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format("%.1f", v)));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Toggle("\"Terminal\" label", () -> c.label, v -> c.label = v));
         this.rows.add(new Toggle("Only your section", () -> c.onlySection, v -> c.onlySection = v));
         this.rows.add(new Toggle("Flash on click", () -> c.flash, v -> c.flash = v));
         this.rows.add(new ColorPicker("Flash colour", () -> c.flashColor, v -> c.flashColor = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
