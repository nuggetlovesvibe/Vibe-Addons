package com.vibeaddons.features.etherwarp;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.util.PacketHooks;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Etherwarp Overlay: shows where an Etherwarp will land, green if it will work and red if not.
 * Ported from Odin 0.4.2 by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause; voxel traversal by Bloom.
 * See LICENSE-BSD-3-Clause.txt.
 */
public final class EtherwarpOverlay extends Feature {
   public static final EtherwarpOverlay INSTANCE = new EtherwarpOverlay();

   static final String[] SOUND_NAMES = {"Orb Pickup", "Pling", "Level Up", "Amethyst Chime", "Bell", "Arrow Hit", "Blaze Hurt", "Cat Meow"};
   private static final String[] SOUND_IDS = {
      "entity.experience_orb.pickup", "block.note_block.pling", "entity.player.levelup", "block.amethyst_block.chime",
      "block.note_block.bell", "entity.arrow.hit_player", "entity.blaze.hurt", "entity.cat.ambient"
   };
   static final String[] STYLES = {"Filled", "Outline", "Filled + Outline"};

   private static final int AIR = 1;
   private static final int PASSABLE = 2;
   private static final int OBSTRUCTS = 4;
   private static final int STAND_SHIFT = 3;
   private static int[] flags;
   private static Result lastResult;
   private static long lastResultAt;

   private EtherwarpOverlay() {
      super("etherwarp", "Etherwarp Overlay", "Shows where your Etherwarp will land and whether it will work", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "✧";
   }

   @Override
   public int iconColor() {
      return 0xFFB98CFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new EtherwarpScreen(parent);
   }

   private static EtherwarpConfig c() {
      return EtherwarpConfig.get();
   }

   @Override
   public void init() {
      EtherwarpConfig.get();
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
      PacketHooks.register(packet -> {
         if (!this.isEnabled() || !c().customSound || !(packet instanceof ClientboundSoundPacket p)) {
            return false;
         }
         if (p.getSound().value() != SoundEvents.ENDER_DRAGON_HURT || p.getVolume() != 1.0F || p.getPitch() != 0.53968257F) {
            return false;
         }
         playSound();
         return true;
      });
   }

   static void playSound() {
      EtherwarpConfig c = c();
      String id = SOUND_IDS[Math.max(0, Math.min(SOUND_IDS.length - 1, c.sound))];
      SoundEvent ev = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, c.soundPitch, c.soundVolume)));
   }

   /** Custom data of an Etherwarp-capable item, or null. */
   static CompoundTag etherwarpData(ItemStack stack) {
      CustomData data = stack.get(DataComponents.CUSTOM_DATA);
      if (data == null) {
         return null;
      }
      // Only read from, so the item's own tag is used instead of a copy (this runs every frame).
      CompoundTag tag = data.tag;
      return tag.getIntOr("ethermerge", 0) == 1 || "ETHERWARP_CONDUIT".equals(tag.getStringOr("id", "")) ? tag : null;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      EtherwarpConfig c = c();
      if (!this.isEnabled() || !c.showGuess || mc.gui.screen() != null || mc.player == null || mc.level == null) {
         return;
      }
      LocalPlayer player = mc.player;
      CompoundTag data = etherwarpData(player.getMainHandItem());
      if (data == null) {
         return;
      }
      boolean conduit = "ETHERWARP_CONDUIT".equals(data.getStringOr("id", ""));
      // Optional preview while standing: only with an Aspect of the Void, traced as if you were crouching.
      boolean standingPreview = false;
      if (!player.isShiftKeyDown() && !conduit) {
         if (!c.aotvUncrouched || !"ASPECT_OF_THE_VOID".equals(data.getStringOr("id", ""))) {
            return;
         }
         standingPreview = true;
      }
      double distance = 57.0 + data.getIntOr("tuned_transmission", 0);
      // Position and look for this frame: the camera moves every frame, the tick position only 20 times a second,
      // which made the box jump around while turning or walking.
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 pos;
      boolean sneaking;
      if (c.serverPosition) {
         pos = new Vec3(player.xLast, player.yLast, player.zLast);
         sneaking = player.getLastSentInput().shift();
      } else {
         pos = player.getPosition(pt);
         sneaking = player.isCrouching();
      }
      if (standingPreview) {
         sneaking = true;
      }
      double eye = player.getPose() == Pose.SWIMMING ? 0.4 : sneaking ? 1.27 : 1.62;
      Vec3 start = pos.add(0.0, eye, 0.0);
      Vec3 end = start.add(player.getViewVector(pt).scale(distance));
      Result r = traverse(mc.level, start, end);
      long now = System.currentTimeMillis();
      if (r == null || r.pos == null) {
         // Keep the last box for a moment instead of blinking out for a single frame.
         if (lastResult == null || now - lastResultAt > 120L) {
            return;
         }
         r = lastResult;
      } else {
         lastResult = r;
         lastResultAt = now;
      }
      if (!r.success && !c.showFailed) {
         return;
      }
      AABB box = new AABB(r.pos);
      if (!c.fullBlock) {
         VoxelShape shape = mc.level.getBlockState(r.pos).getShape(mc.level, r.pos);
         if (!shape.isEmpty()) {
            box = shape.bounds().move(r.pos);
         }
      }
      // Slightly bigger than the block so the box never z-fights with the block's faces (that made it flash).
      box = box.inflate(0.004);
      int rgb = Colors.argb(r.success ? c.successColor : c.failColor) & 0xFFFFFF;
      if (c.style != 1) {
         int a = Math.round(c.fillOpacity / 100.0F * 255.0F);
         WorldBoxes.filled(ctx, box, a << 24 | rgb, c.throughWalls);
      }
      if (c.style != 0) {
         WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
      }
   }

   private record Result(boolean success, BlockPos pos) {
   }

   /** Steps through blocks from start to end and returns the first one the Etherwarp would hit. @author Bloom */
   private static Result traverse(ClientLevel level, Vec3 start, Vec3 end) {
      int[] f = flags();
      double x0 = start.x;
      double y0 = start.y;
      double z0 = start.z;
      double dx = end.x - x0;
      double dy = end.y - y0;
      double dz = end.z - z0;
      int x = (int)Math.floor(x0);
      int y = (int)Math.floor(y0);
      int z = (int)Math.floor(z0);
      int sx = (int)Math.signum(dx);
      int sy = (int)Math.signum(dy);
      int sz = (int)Math.signum(dz);
      double tdx = Math.abs(1.0 / dx);
      double tdy = Math.abs(1.0 / dy);
      double tdz = Math.abs(1.0 / dz);
      double tmx = (sx < 0 ? x0 - x : x + 1 - x0) * tdx;
      double tmy = (sy < 0 ? y0 - y : y + 1 - y0) * tdy;
      double tmz = (sz < 0 ? z0 - z : z + 1 - z0) * tdz;
      int remaining = Math.abs((int)Math.floor(end.x) - x) + Math.abs((int)Math.floor(end.y) - y) + Math.abs((int)Math.floor(end.z) - z);
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      while (true) {
         LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
         if (chunk == null) {
            return null;
         }
         BlockState state = chunk.getBlockState(pos.set(x, y, z));
         int fl = f[Block.getId(state)];
         if ((fl & PASSABLE) == 0) {
            int feetY = y + (fl >>> STAND_SHIFT);
            boolean ok = !obstructs(chunk, f, x, feetY, z) && !obstructs(chunk, f, x, feetY + 1, z);
            return new Result(ok, pos.immutable());
         }
         if (remaining-- == 0) {
            return (fl & AIR) != 0 ? null : new Result(false, pos.immutable());
         }
         if (tmx <= tmy && tmx <= tmz) {
            tmx += tdx;
            x += sx;
         } else if (tmy <= tmz) {
            tmy += tdy;
            y += sy;
         } else {
            tmz += tdz;
            z += sz;
         }
      }
   }

   private static boolean obstructs(LevelChunk chunk, int[] f, int x, int y, int z) {
      return (f[Block.getId(chunk.getBlockState(new BlockPos(x, y, z)))] & OBSTRUCTS) != 0;
   }

   private static int[] flags() {
      if (flags == null) {
         int n = Block.BLOCK_STATE_REGISTRY.size();
         int[] out = new int[n];
         for (int id = 0; id < n; id++) {
            BlockState s = Block.BLOCK_STATE_REGISTRY.byId(id);
            out[id] = s == null ? 0 : compute(s);
         }
         flags = out;
      }
      return flags;
   }

   private static int compute(BlockState state) {
      Block block = state.getBlock();
      VoxelShape collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
      boolean noHitbox = block instanceof SignBlock || block instanceof AbstractBannerBlock || block instanceof TripWireHookBlock || block instanceof BasePressurePlateBlock;
      boolean passable = !noHitbox && (block instanceof ButtonBlock || block instanceof SkullBlock || block instanceof WallSkullBlock
         || block instanceof LadderBlock || block instanceof BubbleColumnBlock || block instanceof FlowerPotBlock || block instanceof PistonHeadBlock
         || block instanceof LeverBlock || block instanceof NetherWartBlock || block instanceof ComparatorBlock || block instanceof RedstoneTorchBlock
         || block instanceof RepeaterBlock || collision.isEmpty());
      boolean blocksFeet = block instanceof SkullBlock || block instanceof WallSkullBlock || block instanceof ComparatorBlock
         || block instanceof RepeaterBlock || block instanceof FlowerPotBlock || block instanceof LadderBlock;
      int standOffset = Math.max(1, (int)Math.ceil(collision.isEmpty() ? 0.0 : collision.max(Direction.Axis.Y)));
      return standOffset << STAND_SHIFT | (state.isAir() ? AIR : 0) | (passable ? PASSABLE : 0) | (!passable && !noHitbox || blocksFeet ? OBSTRUCTS : 0);
   }
}
