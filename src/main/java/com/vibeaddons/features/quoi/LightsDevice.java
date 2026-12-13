package com.vibeaddons.features.quoi;

import com.vibeaddons.core.Category;
import com.vibeaddons.features.floor7.F7Devices;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.PacketHooks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Floor 7 lights device helper, ported from quoi! by jcnlk (https://github.com/jcnlk/quoi, GPL-3.0, see
 * LICENSE-GPL-3.0.txt here): hides the levers that do nothing, highlights the ones still off, and an optional
 * triggerbot that flips a correct lever when you look at it.
 */
public final class LightsDevice extends Feature {
   public static final LightsDevice INSTANCE = new LightsDevice();
   private static final List<BlockPos> LEVERS = List.of(
      new BlockPos(58, 136, 142), new BlockPos(58, 133, 142), new BlockPos(60, 135, 142),
      new BlockPos(60, 134, 142), new BlockPos(62, 136, 142), new BlockPos(62, 133, 142));
   private static final List<BlockPos> USELESS = List.of(
      new BlockPos(61, 136, 142), new BlockPos(60, 136, 142), new BlockPos(59, 136, 142), new BlockPos(58, 135, 142),
      new BlockPos(59, 135, 142), new BlockPos(61, 135, 142), new BlockPos(62, 135, 142), new BlockPos(62, 134, 142),
      new BlockPos(61, 134, 142), new BlockPos(59, 134, 142), new BlockPos(58, 134, 142), new BlockPos(59, 133, 142),
      new BlockPos(60, 133, 142), new BlockPos(61, 133, 142));
   private final Map<BlockPos, Long> pending = new HashMap<>();
   private long lastTrigger;

   private LightsDevice() {
      super("lightsdevice", "Lights Device", "F7 lights device: hide useless levers, highlight the right ones, optional triggerbot", Category.DUNGEONS, false);
   }

   /** Part of {@link F7Devices}: on when that module and this device's toggle are. */
   @Override
   public boolean isEnabled() {
      return F7Devices.on(2);
   }

   @Override
   public void setEnabled(boolean enabled) {
      F7Devices.set(2, enabled);
   }

   @Override
   public String icon() {
      return "☀";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   private static boolean offLever(BlockState st) {
      return st.is(Blocks.LEVER) && !st.getValue(LeverBlock.POWERED);
   }

   /** A lever still to flip: its lamp is off (Hypixel lights the lamp), or with no lamp, the lever is off. */
   private static boolean needsClick(net.minecraft.world.level.Level lvl, BlockPos pos) {
      BlockState st = lvl.getBlockState(pos);
      if (!st.is(Blocks.LEVER)) {
         return false;
      }
      for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
         BlockState n = lvl.getBlockState(pos.relative(d));
         if (n.is(Blocks.REDSTONE_LAMP)) {
            return !n.getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT);
         }
      }
      return !st.getValue(LeverBlock.POWERED);
   }

   private boolean ghost(BlockPos pos) {
      return this.isEnabled() && Config.get().hideUseless && USELESS.contains(pos) && F7.phase() == 3;
   }

   @Override
   public void init() {
      Config.get();
      PacketHooks.register(p -> p instanceof ClientboundBlockUpdatePacket b && this.ghost(b.getPos()));
      UseBlockCallback.EVENT.register((player, lvl, hand, hit) -> {
         if (this.ghost(hit.getBlockPos())) {
            return InteractionResult.FAIL;
         }
         if (this.isEnabled() && LEVERS.contains(hit.getBlockPos())) {
            this.pending.put(hit.getBlockPos().immutable(), System.currentTimeMillis());
         }
         return InteractionResult.PASS;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.level == null || mc.player == null || mc.gameMode == null || F7.phase() != 3) {
            this.pending.clear();
            return;
         }
         Config c = Config.get();
         long now = System.currentTimeMillis();
         this.pending.entrySet().removeIf(e -> !needsClick(mc.level, e.getKey()) || now - e.getValue() >= Math.max(c.delay + 150L, 1000L));
         if (c.hideUseless && mc.player.distanceToSqr(60, 135, 142) < 400) {
            for (BlockPos p : USELESS) {
               if (!mc.level.getBlockState(p).isAir()) {
                  mc.level.setBlock(p, Blocks.AIR.defaultBlockState(), 0);
               }
            }
         }
         if (!c.triggerbot || mc.gui.screen() != null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
         }
         BlockPos pos = hit.getBlockPos();
         if (!LEVERS.contains(pos) || this.pending.containsKey(pos) || !needsClick(mc.level, pos) || now - this.lastTrigger < c.delay) {
            return;
         }
         InteractionResult r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
         if (r.consumesAction()) {
            //#if MC >= 26.3
            //$$ mc.player.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
            //#else
            mc.player.swing(InteractionHand.MAIN_HAND);
            //#endif
            this.lastTrigger = now;
            this.pending.put(pos.immutable(), now);
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         var mc = net.minecraft.client.Minecraft.getInstance();
         Config c = Config.get();
         if (!this.isEnabled() || !c.highlight || mc.level == null || F7.phase() != 3) {
            return;
         }
         int rgb = Palette.rgb(c.color, 0.0F);
         for (BlockPos p : LEVERS) {
            if (needsClick(mc.level, p) && !this.pending.containsKey(p)) {
               AABB box = new AABB(p).deflate(0.25);
               WorldBoxes.filled(ctx, box, 0x60000000 | rgb, true);
               WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, 2.0F, true);
            }
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean hideUseless = true;
      public boolean highlight = true;
      public int color = 18;
      public boolean triggerbot = false;
      public int delay = 200;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("lightsdevice", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("lightsdevice", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Lights Device", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Hide useless levers", () -> c.hideUseless, v -> c.hideUseless = v));
         this.rows.add(new Toggle("Highlight levers still off", () -> c.highlight, v -> c.highlight = v));
         this.rows.add(new ColorPicker("Highlight colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Toggle("Triggerbot", () -> c.triggerbot, v -> c.triggerbot = v));
         this.rows.add(new Slider("Triggerbot delay", 70, 500, 10, () -> c.delay, v -> c.delay = (int)Math.round(v), v -> Math.round(v) + "ms"));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
