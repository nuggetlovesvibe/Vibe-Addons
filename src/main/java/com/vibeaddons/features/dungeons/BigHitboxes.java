package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.SecretEvents;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Big Hitboxes: chests, levers, buttons and mushrooms are easier to click. Based on NoammAddons' secret hitboxes.
 * Only what you aim at (and its outline) grows. Collision stays vanilla, so you never walk differently from what the
 * server expects.
 */
public final class BigHitboxes extends Feature {
   public static final BigHitboxes INSTANCE = new BigHitboxes();
   private static final String ID = "bighitboxes";
   /** Floor 7 lights device: levers that must stay off, from NoammAddons. They keep their normal size. */
   private static final Set<BlockPos> LIGHTS_OFF = Set.of(
      new BlockPos(61, 136, 142), new BlockPos(60, 136, 142), new BlockPos(59, 136, 142),
      new BlockPos(62, 135, 142), new BlockPos(61, 135, 142), new BlockPos(59, 135, 142), new BlockPos(58, 135, 142),
      new BlockPos(62, 134, 142), new BlockPos(61, 134, 142), new BlockPos(59, 134, 142), new BlockPos(58, 134, 142),
      new BlockPos(61, 133, 142), new BlockPos(60, 133, 142), new BlockPos(59, 133, 142));

   private static final Sized LEVERS = new Sized(BigHitboxes::leverBase);
   private static final Sized BUTTONS = new Sized(s -> buttonBase(s, 2.0));
   private static final Sized PRESSED = new Sized(s -> buttonBase(s, 1.0));

   private BigHitboxes() {
      super(ID, "Big Hitboxes", "Makes chests, levers, buttons and mushrooms easier to click by growing their hitbox", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "B";
   }

   @Override
   public void init() {
   }

   /** The bigger shape for a block the player aims at, or the vanilla one. */
   public static VoxelShape resize(VoxelShape vanilla, BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      if (!INSTANCE.isEnabled()) {
         return vanilla;
      }
      try {
         Minecraft mc = Minecraft.getInstance();
         // Singleplayer's server thread and other entities' rays come through here too.
         if (mc.player == null || !(context instanceof EntityCollisionContext e) || e.getEntity() != mc.player) {
            return vanilla;
         }
         VoxelShape big = bigger(state, level, pos);
         return big == null || Opts.b(ID, "dungeons", true) && !Dungeon.inDungeon() ? vanilla : big;
      } catch (Throwable t) {
         return vanilla;
      }
   }

   private static VoxelShape bigger(BlockState state, BlockGetter level, BlockPos pos) {
      Block b = state.getBlock();
      if (b instanceof ChestBlock) {
         return Opts.b(ID, "chests", true) ? Shapes.block() : null;
      }
      if (b instanceof LeverBlock) {
         if (!Opts.b(ID, "levers", true) || LIGHTS_OFF.contains(pos) && Dungeon.floor() == 7) {
            return null;
         }
         return LEVERS.get(state, Opts.n(ID, "leversize", 1.0));
      }
      if (b instanceof ButtonBlock) {
         if (!Opts.b(ID, "buttons", true)) {
            return null;
         }
         return (state.getValue(ButtonBlock.POWERED) ? PRESSED : BUTTONS).get(state, Opts.n(ID, "buttonsize", 1.0));
      }
      if (b instanceof MushroomBlock) {
         return Opts.b(ID, "mushrooms", true) ? Shapes.block() : null;
      }
      if (b instanceof SkullBlock || b instanceof WallSkullBlock) {
         return Opts.b(ID, "skulls", false) && SecretEvents.isSecretSkull(level, pos) ? Shapes.block() : null;
      }
      return null;
   }

   /** A lever on a north-facing wall: size 1 is the whole block. */
   static VoxelShape leverBase(double size) {
      double px = size * 16.0;
      return Block.boxZ(px, px, 16.0 - px, 16.0);
   }

   /** A button on a north-facing wall: size 1 covers the whole face, as thick as the normal button. */
   static VoxelShape buttonBase(double size, double thickness) {
      return Block.boxZ(size * 16.0, 16.0 - thickness, 16.0);
   }

   /** Rotated shapes for one size, rebuilt only when the slider moves. */
   static final class Sized {
      private final java.util.function.DoubleFunction<VoxelShape> base;
      private double size = -1.0;
      private Map<AttachFace, Map<Direction, VoxelShape>> shapes;

      Sized(java.util.function.DoubleFunction<VoxelShape> base) {
         this.base = base;
      }

      VoxelShape get(BlockState state, double size) {
         return this.get(state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE), state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING), size);
      }

      VoxelShape get(AttachFace face, Direction facing, double size) {
         if (this.shapes == null || this.size != size) {
            this.shapes = Shapes.rotateAttachFace(this.base.apply(size));
            this.size = size;
         }
         return this.shapes.get(face).get(facing);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .toggle("dungeons", "Only in dungeons", true)
         .toggle("chests", "Chests", true)
         .toggle("levers", "Levers", true)
         .slider("leversize", "Lever size", 0.5, 1.0, 0.05, 1.0, BigHitboxes::percent)
         .toggle("buttons", "Buttons", true)
         .slider("buttonsize", "Button size", 0.4, 1.0, 0.05, 1.0, BigHitboxes::percent)
         .toggle("mushrooms", "Mushrooms", true)
         .toggle("skulls", "Wither essence and redstone keys", false));
   }

   private static String percent(double v) {
      return String.format(Locale.ROOT, "%.0f%%", v * 100.0);
   }
}
