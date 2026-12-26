package com.vibeaddons.core.util;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

/**
 * Dungeon secrets you just got: chests, levers, wither essence / redstone key skulls, secret items near you and secret
 * bats. Skull owner ids and the secret item list are the ones NoammAddons and Odin use.
 */
public final class SecretEvents {
   public enum Kind {
      CHEST, LEVER, SKULL, ITEM, BAT
   }

   public interface Listener {
      void onSecret(Kind kind, BlockPos pos);
   }

   private static final Set<String> SKULL_OWNERS = Set.of("2865274b-3097-394e-8149-ec629c72d850", "e0f3e929-869e-3dca-9504-54c666ee6f23",
      "fed95410-aba1-39df-9b95-1d4f361eb66e");
   private static final String[] ITEMS = {"healing potion", "healing viii", "healing 8", "health potion", "decoy", "inflatable jerry", "spirit leap", "trap",
      "training weights", "defuse kit", "dungeon chest key", "treasure talisman", "revive stone", "architect's first draft", "secret dye", "candycomb"};
   /** How close a secret item or bat has to be to count as yours. */
   private static final double ITEM_RANGE = 6.0;
   private static final double BAT_RANGE = 20.0;
   private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
   /** Item entities already reported (a pickup sends both a take and a remove packet). */
   private static final Set<Integer> ITEMS_DONE = new HashSet<>();
   private static boolean registered;

   private SecretEvents() {
   }

   public static void listen(Listener l) {
      LISTENERS.add(l);
      if (!registered) {
         registered = true;
         register();
      }
   }

   public static boolean isSecretItem(String name) {
      String n = name.toLowerCase(Locale.ROOT);
      for (String i : ITEMS) {
         if (n.contains(i)) {
            return true;
         }
      }
      return false;
   }

   /** A wither essence or redstone key skull. */
   public static boolean isSecretSkull(BlockGetter level, BlockPos pos) {
      return level.getBlockEntity(pos) instanceof SkullBlockEntity s && s.getOwnerProfile() != null
         && SKULL_OWNERS.contains(String.valueOf(s.getOwnerProfile().partialProfile().id()));
   }

   private static void fire(Kind kind, BlockPos pos) {
      for (Listener l : LISTENERS) {
         try {
            l.onSecret(kind, pos);
         } catch (Throwable ignored) {
         }
      }
   }

   private static void item(Minecraft mc, int id) {
      if (mc.level == null || mc.player == null) {
         return;
      }
      Entity e = mc.level.getEntity(id);
      if (e instanceof ItemEntity it && e.distanceTo(mc.player) <= ITEM_RANGE && isSecretItem(Skyblock.strip(it.getItem().getHoverName().getString()))
         && ITEMS_DONE.add(id)) {
         if (ITEMS_DONE.size() > 200) {
            ITEMS_DONE.clear();
            ITEMS_DONE.add(id);
         }
         fire(Kind.ITEM, e.blockPosition());
      }
   }

   private static void register() {
      UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
         if (world.isClientSide() && Dungeon.inClear()) {
            BlockPos pos = hit.getBlockPos().immutable();
            Block b = world.getBlockState(pos).getBlock();
            if (b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST) {
               fire(Kind.CHEST, pos);
            } else if (b == Blocks.LEVER) {
               fire(Kind.LEVER, pos);
            } else if ((b == Blocks.PLAYER_HEAD || b == Blocks.PLAYER_WALL_HEAD) && isSecretSkull(world, pos)) {
               fire(Kind.SKULL, pos);
            }
         }
         return InteractionResult.PASS;
      });
      PacketHooks.register(packet -> {
         Minecraft mc = Minecraft.getInstance();
         if (packet instanceof ClientboundTakeItemEntityPacket t) {
            if (Dungeon.inClear()) {
               item(mc, t.getItemId());
            }
         } else if (packet instanceof ClientboundRemoveEntitiesPacket r) {
            if (Dungeon.inClear()) {
               //#if MC >= 26.3
               //$$ r.entityIds().forEach((int id) -> item(mc, id));
               //#else
               r.getEntityIds().forEach((int id) -> item(mc, id));
               //#endif
            }
         } else if (packet instanceof ClientboundSoundPacket s && s.getSound().value() == SoundEvents.BAT_DEATH && mc.player != null && Dungeon.inClear()
            && mc.player.distanceToSqr(s.getX(), s.getY(), s.getZ()) <= BAT_RANGE * BAT_RANGE) {
            fire(Kind.BAT, BlockPos.containing(s.getX(), s.getY(), s.getZ()));
         }
         return false;
      });
   }
}
