package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.F7;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Arrow Align solver for the Floor 7 device, ported from NoammAddons (https://github.com/Noamm9/NoammAddons, CC0):
 * matches the frames against the known layouts and shows how many clicks each arrow still needs.
 */
public final class ArrowAlign extends Feature {
   public static final ArrowAlign INSTANCE = new ArrowAlign();
   private static final BlockPos CORNER = new BlockPos(-2, 120, 75);
   private static final AABB GRID = new AABB(-2, 120, 75, -1, 125, 80).inflate(0.5);
   private static final int[][] SOLUTIONS = {
      {7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, -1, -1, -1, 7, 1},
      {-1, -1, 7, 7, 5, -1, 7, 1, -1, 5, -1, -1, -1, -1, -1, -1, 7, 5, -1, 1, -1, -1, 7, 7, 1},
      {7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, -1, 7, 5, -1, -1, -1, -1, 5, -1, -1, -1, 3, 3},
      {5, 3, 3, 3, -1, 5, -1, -1, -1, -1, 7, 7, -1, -1, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, -1},
      {5, 3, 3, 3, 3, 5, -1, -1, -1, 1, 7, 7, -1, -1, 1, -1, -1, -1, -1, 1, -1, 7, 7, 7, 1},
      {7, 7, 7, 7, -1, 1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, -1, 7, 7, 7, 1},
      {-1, -1, -1, -1, -1, 1, -1, 1, -1, 1, 1, -1, 1, -1, 1, 1, -1, 1, -1, 1, -1, -1, -1, -1, -1},
      {-1, -1, -1, -1, -1, 1, 3, 3, 3, 3, -1, -1, -1, -1, 1, 7, 7, 7, 7, 1, -1, -1, -1, -1, -1},
      {-1, -1, -1, -1, -1, -1, 1, -1, 1, -1, 7, 1, 7, 1, 3, 1, -1, 1, -1, 1, -1, -1, -1, -1, -1}
   };
   private final int[] rotations = new int[25];
   private final Map<Integer, Long> clickedAt = new HashMap<>();
   private final Map<Integer, Integer> remaining = new HashMap<>();
   private int[] solution;
   private final ItemFrame[] frames = new ItemFrame[25];

   private ArrowAlign() {
      super("arrowalign", "Arrow Align", "F7 Arrow Align solver: clicks left on each arrow and wrong click blocking", Category.DUNGEONS, false);
      Arrays.fill(this.rotations, -1);
   }

   /** Part of {@link F7Devices}: on when that module and this device's toggle are. */
   @Override
   public boolean isEnabled() {
      return F7Devices.on(1);
   }

   @Override
   public void setEnabled(boolean enabled) {
      F7Devices.set(1, enabled);
   }

   @Override
   public String icon() {
      return "➹";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private static int clicks(int cur, int target) {
      return target == -1 ? 0 : (8 - cur + target) % 8;
   }

   private static int index(BlockPos p) {
      return p.getY() - CORNER.getY() + (p.getZ() - CORNER.getZ()) * 5;
   }

   private void reset() {
      Arrays.fill(this.rotations, -1);
      Arrays.fill(this.frames, null);
      this.solution = null;
      this.remaining.clear();
      this.clickedAt.clear();
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null || F7.phase() != 3
            || mc.player.distanceToSqr(Vec3.atLowerCornerOf(CORNER)) > 200) {
            if (this.solution != null || !this.remaining.isEmpty()) {
               this.reset();
            }
            return;
         }
         long now = System.currentTimeMillis();
         for (ItemFrame f : mc.level.getEntitiesOfClass(ItemFrame.class, GRID, e -> e.getItem().is(Items.ARROW))) {
            int i = index(f.blockPosition());
            if (i >= 0 && i < 25) {
               this.frames[i] = f;
            }
            if (i >= 0 && i < 25 && now - this.clickedAt.getOrDefault(i, 0L) > 1000L) {
               this.rotations[i] = f.getRotation();
            }
         }
         this.solution = null;
         this.remaining.clear();
         outer:
         for (int[] s : SOLUTIONS) {
            for (int i = 0; i < 25; i++) {
               if ((s[i] == -1 || this.rotations[i] == -1) && s[i] != this.rotations[i]) {
                  continue outer;
               }
            }
            this.solution = s;
            for (int i = 0; i < 25; i++) {
               if (this.rotations[i] != -1) {
                  int n = clicks(this.rotations[i], s[i]);
                  if (n != 0) {
                     this.remaining.put(i, n);
                  }
               }
            }
            break;
         }
      });
      UseEntityCallback.EVENT.register((player, lvl, hand, entity, hit) -> {
         if (!this.isEnabled() || !lvl.isClientSide() || F7.phase() != 3 || !(entity instanceof ItemFrame f) || !f.getItem().is(Items.ARROW)) {
            return InteractionResult.PASS;
         }
         BlockPos p = f.blockPosition();
         int i = index(p);
         if (p.getX() != CORNER.getX() || i < 0 || i >= 25 || this.rotations[i] == -1) {
            return InteractionResult.PASS;
         }
         Config c = Config.get();
         boolean block = c.blockWrongClicks && !(c.sneakAllows && player.isShiftKeyDown());
         if (this.solution != null && !this.remaining.containsKey(i) && block) {
            return InteractionResult.FAIL;
         }
         this.clickedAt.put(i, System.currentTimeMillis());
         this.rotations[i] = (this.rotations[i] + 1) % 8;
         if (this.solution != null && clicks(this.rotations[i], this.solution[i]) == 0) {
            this.remaining.remove(i);
         } else if (this.solution != null) {
            this.remaining.put(i, clicks(this.rotations[i], this.solution[i]));
         }
         return InteractionResult.PASS;
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || this.remaining.isEmpty() || F7.phase() != 3) {
            return;
         }
         Config c = Config.get();
         for (Map.Entry<Integer, Integer> e : this.remaining.entrySet()) {
            int i = e.getKey();
            int n = e.getValue();
            ItemFrame f = this.frames[i];
            if (f == null || f.isRemoved()) {
               continue;
            }
            // Draw on the frame itself, nudged a hair off the wall towards the player.
            Vec3 normal = new Vec3(f.getDirection().getStepX(), f.getDirection().getStepY(), f.getDirection().getStepZ());
            Vec3 at = f.getBoundingBox().getCenter().add(normal.scale(0.08)).add(0, -0.12, 0);
            int rgb = c.gradient ? (n < 3 ? 0x51CF66 : n < 5 ? 0xFF922B : 0xFF6B6B) : Palette.rgb(c.color, 0.0F);
            String s = String.valueOf(n);
            WorldBoxes.text(ctx, at, s, rgb, c.scale, true);
            if (c.boxes) {
               AABB box = f.getBoundingBox().inflate(0.01);
               WorldBoxes.filled(ctx, box, 0x50000000 | rgb, true);
            }
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean blockWrongClicks = true;
      public boolean sneakAllows = true;
      public boolean gradient = true;
      public int color = 15;
      public float scale = 1.5F;
      public boolean boxes = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("arrowalign", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("arrowalign", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Arrow Align", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Block wrong clicks", () -> c.blockWrongClicks, v -> c.blockWrongClicks = v));
         this.rows.add(new Toggle("Crouching lets wrong clicks through", () -> c.sneakAllows, v -> c.sneakAllows = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new Toggle("Colour by clicks left", () -> c.gradient, v -> c.gradient = v));
         this.rows.add(new ColorPicker("Colour (when not by clicks)", () -> c.color, v -> c.color = v));
         this.rows.add(new Toggle("Highlight frames", () -> c.boxes, v -> c.boxes = v));
         this.rows.add(new Slider("Number size", 0.5, 3.0, 0.1, () -> c.scale, v -> c.scale = (float)v, v -> String.format("%.1fx", v)));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
