package com.vibeaddons.features.floor7;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.F7;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * I4 (4th device, the Goldor emerald target board) solver, ported from NoammAddons' I4 Helper
 * (https://github.com/Noamm9/NoammAddons, CC0): highlights the emerald to shoot, finished blocks and a predicted
 * next block, and shows a title when the device is done. Also tracks the board for {@link AutoI4}.
 */
public final class I4Solver extends Feature {
   public static final I4Solver INSTANCE = new I4Solver();
   static final Pattern DEVICE_DONE = Pattern.compile("^(\\w{3,16}) completed a device! \\(\\d/\\d\\)$");
   public static final List<BlockPos> DEV_BLOCKS = List.of(
      new BlockPos(68, 130, 50), new BlockPos(66, 130, 50), new BlockPos(64, 130, 50),
      new BlockPos(68, 128, 50), new BlockPos(66, 128, 50), new BlockPos(64, 128, 50),
      new BlockPos(68, 126, 50), new BlockPos(66, 126, 50), new BlockPos(64, 126, 50)
   );
   private static final AABB STAND_AREA = new AABB(60, 124, 32, 67, 131, 40);
   private static final int MAX_ATTEMPTS = 2;
   private static final int MAX_REROLLS = 3;
   static final String[] MODES = {"Outline", "Fill", "Filled Outline"};
   static final String[] POSITIONS = {"Blocks", "Panes"};

   final Set<BlockPos> done = new HashSet<>();
   private final Map<BlockPos, Integer> lastPredictions = new HashMap<>();
   BlockPos target;
   Vec3 targetAim;
   BlockPos prediction;
   Vec3 predictionAim;
   private boolean alerted;
   private ClientLevel level;

   private I4Solver() {
      super("i4solver", "I4 Solver", "F7 4th device solver: emerald to shoot, done blocks, next-block prediction and a done title", Category.DUNGEONS, false);
   }

   /** Part of {@link F7Devices}: on when that module and this device's toggle are. */
   @Override
   public boolean isEnabled() {
      return F7Devices.on(3);
   }

   @Override
   public void setEnabled(boolean enabled) {
      F7Devices.set(3, enabled);
   }

   @Override
   public String icon() {
      return "◎";
   }

   @Override
   public int iconColor() {
      return 0xFF51CF66;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   /** Tracking runs for the solver or Auto I4. */
   static boolean tracking() {
      return INSTANCE.isEnabled() || AutoI4.INSTANCE.isEnabled();
   }

   /** Standing on the I4 plate. */
   public static boolean onDev() {
      LocalPlayer p = Minecraft.getInstance().player;
      return p != null && Math.abs(p.getY() - 127.0) < 0.5 && p.getX() >= 62.0 && p.getX() <= 65.0 && p.getZ() >= 34.0 && p.getZ() <= 37.0;
   }

   @Override
   public void init() {
      Config.get();
      F7.BLOCKS.add(this::onBlock);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            if (mc.level != this.level) {
               this.level = mc.level;
               this.reset();
               this.alerted = false;
            }
            if (!tracking() || mc.level == null || F7.phase() != 3) {
               return;
            }
            if (!onDev()) {
               if (this.target != null || !this.done.isEmpty()) {
                  this.reset();
               }
               return;
            }
            // The device's stand turns "Active" when it's done.
            if (!this.alerted) {
               for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, STAND_AREA, ArmorStand::hasCustomName)) {
                  if ("Active".equals(F7Util.text(s.getCustomName()))) {
                     this.onComplete();
                     break;
                  }
               }
            }
         } catch (Throwable ignored) {
            // A bug here skips this tick/frame instead of crashing the game.
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !tracking() || F7.phase() != 3) {
            return;
         }
         String t = F7Util.text(msg);
         if (t.contains("completed a device!")) {
            Matcher m = DEVICE_DONE.matcher(t);
            if (m.find() && m.group(1).equals(F7Util.self()) && onDev()) {
               this.onComplete();
            }
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            if (!this.isEnabled() || F7.phase() != 3 || !onDev() || (this.target == null && this.done.isEmpty())) {
               return;
            }
            Config c = c();
            if (this.target != null) {
               this.highlight(ctx, this.renderPos(this.target, this.targetAim), F7Util.argb(c.targetColor, c.targetAlpha), c);
            }
            for (BlockPos p : this.done) {
               this.highlight(ctx, p, F7Util.argb(c.doneColor, c.doneAlpha), c);
            }
            if (c.prediction && this.prediction != null && !this.prediction.equals(this.target)) {
               this.highlight(ctx, this.renderPos(this.prediction, this.predictionAim), F7Util.argb(c.predictionColor, c.predictionAlpha), c);
            }
         } catch (Throwable ignored) {
            // A bug here skips this tick/frame instead of crashing the game.
         }
      });
   }

   private void highlight(LevelRenderContext ctx, BlockPos pos, int argb, Config c) {
      AABB box = new AABB(pos);
      if (c.mode == 1 || c.mode == 2) {
         WorldBoxes.filled(ctx, box, argb, c.throughWalls);
      }
      if (c.mode == 0 || c.mode == 2) {
         WorldBoxes.outline(ctx, box, argb | 0xFF000000, c.lineWidth, c.throughWalls);
      }
   }

   private BlockPos renderPos(BlockPos pos, Vec3 aim) {
      return c().position == 0 || aim == null ? pos : BlockPos.containing(aim).below();
   }

   private void onBlock(BlockPos pos, BlockState st) {
      if (!tracking() || F7.phase() != 3 || !DEV_BLOCKS.contains(pos)) {
         return;
      }
      ClientLevel lvl = Minecraft.getInstance().level;
      BlockState old = lvl == null ? null : lvl.getBlockState(pos);
      if (old != null && old.is(Blocks.EMERALD_BLOCK) && st.is(Blocks.DYED_TERRACOTTA.blue())) {
         this.done.add(pos);
         if (pos.equals(this.target)) {
            this.target = null;
            this.targetAim = null;
         }
      } else if (st.is(Blocks.EMERALD_BLOCK)) {
         this.target = pos;
         this.targetAim = aimFor(pos, this.done);
         this.prediction = null;
         this.predictionAim = null;
         if (c().prediction || AutoI4.INSTANCE.isEnabled()) {
            Set<BlockPos> excluded = new HashSet<>();
            this.prediction = this.predict(pos, excluded);
            this.predictionAim = this.prediction == null ? null : aimFor(this.prediction, this.done);
            int rerolls = 0;
            while (this.prediction != null && this.predictionAim.equals(this.targetAim) && rerolls++ < MAX_REROLLS) {
               excluded.add(this.prediction);
               this.prediction = this.predict(pos, excluded);
               this.predictionAim = this.prediction == null ? null : aimFor(this.prediction, this.done);
            }
         }
      } else {
         return;
      }
      AutoI4.INSTANCE.onBoard(pos, old, st);
   }

   void reset() {
      this.done.clear();
      this.target = null;
      this.targetAim = null;
      this.prediction = null;
      this.predictionAim = null;
      this.lastPredictions.clear();
   }

   private void onComplete() {
      if (this.alerted) {
         return;
      }
      this.alerted = true;
      AutoI4.INSTANCE.onComplete();
      if (!this.isEnabled() || !c().title) {
         return;
      }
      int left = DEV_BLOCKS.size() - this.done.size();
      Minecraft mc = Minecraft.getInstance();
      mc.gui.hud.setTitle(Component.literal("§aCompleted Device!"));
      mc.gui.hud.setSubtitle(Component.literal(left < 9 ? "§ePredicted: " + left + "/9" : ""));
   }

   /** Where to aim for a block: the pane next to it that the arrow can still pass through. */
   static Vec3 aimFor(BlockPos pos, Collection<BlockPos> done) {
      int i = Math.max(0, DEV_BLOCKS.indexOf(pos));
      int col = i % 3;
      int row = i / 3;
      boolean leftDone = col < 2 && done.contains(DEV_BLOCKS.get(i + 1));
      boolean rightDone = col > 0 && done.contains(DEV_BLOCKS.get(i - 1));
      double x = switch (col) {
         case 0 -> 67.5;
         case 2 -> 65.5;
         default -> rightDone && !leftDone ? 65.5 : leftDone && !rightDone ? 67.5 : ThreadLocalRandom.current().nextBoolean() ? 65.5 : 67.5;
      };
      return new Vec3(x, 131 - 2 * row, 50);
   }

   /** Guesses the next emerald: a random unfinished block, preferring ones with a neighbour (one shot can hit both). */
   BlockPos predict(BlockPos lastHit, Collection<BlockPos> exclude) {
      ClientLevel lvl = Minecraft.getInstance().level;
      if (lvl == null) {
         return null;
      }
      List<BlockPos> valid = new ArrayList<>();
      for (BlockPos b : DEV_BLOCKS) {
         if (!this.done.contains(b) && !b.equals(lastHit) && !exclude.contains(b) && lvl.getBlockState(b).is(Blocks.DYED_TERRACOTTA.blue())) {
            valid.add(b);
         }
      }
      if (valid.isEmpty()) {
         return null;
      }
      List<BlockPos> candidates = new ArrayList<>();
      for (BlockPos b : valid) {
         if (this.lastPredictions.getOrDefault(b, 0) < MAX_ATTEMPTS) {
            candidates.add(b);
         }
      }
      if (candidates.isEmpty()) {
         candidates = valid;
      }
      List<BlockPos[]> pairs = new ArrayList<>();
      for (BlockPos a : candidates) {
         for (BlockPos b : candidates) {
            if (a.getY() == b.getY() && b.getX() - a.getX() == 2) {
               pairs.add(new BlockPos[]{a, b});
            }
         }
      }
      ThreadLocalRandom r = ThreadLocalRandom.current();
      BlockPos chosen;
      if (!pairs.isEmpty()) {
         BlockPos[] pair = pairs.get(r.nextInt(pairs.size()));
         chosen = pair[r.nextInt(2)];
      } else {
         Collections.shuffle(candidates);
         chosen = candidates.getFirst();
      }
      this.lastPredictions.merge(chosen, 1, Integer::sum);
      return chosen;
   }

   public static final class Config {
      private static Config instance;
      public int mode = 2;
      public float lineWidth = 2.5F;
      public boolean throughWalls = false;
      public boolean prediction = true;
      public int position = 0;
      public boolean title = true;
      public int targetColor = 10;
      public int targetAlpha = 50;
      public int doneColor = 12;
      public int doneAlpha = 60;
      public int predictionColor = 14;
      public int predictionAlpha = 50;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("i4solver", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("i4solver", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("I4 Solver", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show prediction", () -> c.prediction, v -> c.prediction = v));
         this.rows.add(new Toggle("Completed title", () -> c.title, v -> c.title = v));
         this.rows.add(new Link("Auto I4 (may be bannable)", () -> AutoI4.INSTANCE.isEnabled() ? "On" : "Off", () -> AutoI4.INSTANCE.createSettingsScreen(this)));
         this.rows.add(new Header("Look"));
         this.rows.add(new Dropdown("Style", MODES, () -> c.mode, v -> c.mode = v));
         this.rows.add(new Dropdown("Highlight on", POSITIONS, () -> c.position, v -> c.position = v));
         this.rows.add(new Slider("Line width", 1.0, 10.0, 0.1, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format("%.1f", v)));
         this.rows.add(new Toggle("Through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new ColorPicker("Target colour", () -> c.targetColor, v -> c.targetColor = v));
         this.rows.add(new Slider("Target opacity", 0, 100, 1, () -> c.targetAlpha, v -> c.targetAlpha = (int)v, v -> (int)v + "%"));
         this.rows.add(new ColorPicker("Done colour", () -> c.doneColor, v -> c.doneColor = v));
         this.rows.add(new Slider("Done opacity", 0, 100, 1, () -> c.doneAlpha, v -> c.doneAlpha = (int)v, v -> (int)v + "%"));
         this.rows.add(new ColorPicker("Prediction colour", () -> c.predictionColor, v -> c.predictionColor = v));
         this.rows.add(new Slider("Prediction opacity", 0, 100, 1, () -> c.predictionAlpha, v -> c.predictionAlpha = (int)v, v -> (int)v + "%"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
