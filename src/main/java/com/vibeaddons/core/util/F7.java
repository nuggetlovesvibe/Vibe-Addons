package com.vibeaddons.core.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Floor 7 boss state shared by the F7 features: phase (from height, as NoammAddons does), Goldor section, server
 * ticks (Hypixel pings every tick), block changes from the server, and where teammates were last seen.
 */
public final class F7 {
   private static final AABB[] SECTIONS = {
      box(90, 158, 123, 111, 105, 32),
      box(16, 158, 122, 111, 105, 143),
      box(19, 158, 48, -3, 106, 142),
      box(91, 158, 50, -3, 106, 30)
   };
   public static final List<BiConsumer<BlockPos, BlockState>> BLOCKS = new CopyOnWriteArrayList<>();
   public static final List<Runnable> SERVER_TICK = new CopyOnWriteArrayList<>();
   public static final Map<String, Vec3> LAST_SEEN = new HashMap<>();
   private static long serverTicks;
   private static ClientLevel level;

   private F7() {
   }

   private static AABB box(double x0, double y0, double z0, double x1, double y1, double z1) {
      return new AABB(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1));
   }

   public static void register() {
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundPingPacket) {
            serverTicks++;
            for (Runnable r : SERVER_TICK) {
               try {
                  r.run();
               } catch (Throwable ignored) {
               }
            }
         } else if (!BLOCKS.isEmpty() && packet instanceof ClientboundBlockUpdatePacket p) {
            fire(p.getPos(), p.getBlockState());
         } else if (!BLOCKS.isEmpty() && packet instanceof ClientboundSectionBlocksUpdatePacket p) {
            p.runUpdates((pos, st) -> fire(pos.immutable(), st));
         }
         return false;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != level) {
            level = mc.level;
            LAST_SEEN.clear();
         }
         if (mc.level != null && phase() == 3) {
            for (Player p : mc.level.players()) {
               LAST_SEEN.put(p.getGameProfile().name(), p.position());
            }
         }
      });
   }

   private static void fire(BlockPos pos, BlockState st) {
      for (BiConsumer<BlockPos, BlockState> l : BLOCKS) {
         try {
            l.accept(pos, st);
         } catch (Throwable ignored) {
         }
      }
   }

   /** Server ticks since the game started (counts Hypixel's per-tick pings). */
   public static long serverTicks() {
      return serverTicks;
   }

   public static boolean inBoss() {
      return Dungeon.floor() == 7 && Dungeon.inBoss();
   }

   /** 1 Maxor, 2 Storm, 3 Goldor, 4 Necron, 5 Wither King / done; 0 outside the F7 boss. */
   public static int phase() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !inBoss()) {
         return 0;
      }
      double y = mc.player.getY();
      return y > 210 ? 1 : y > 155 ? 2 : y > 100 ? 3 : y > 45 ? 4 : 5;
   }

   /** Goldor section 1-4 you're standing in, or 0. */
   public static int section() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || phase() != 3) {
         return 0;
      }
      for (int i = 0; i < SECTIONS.length; i++) {
         if (SECTIONS[i].contains(mc.player.position())) {
            return i + 1;
         }
      }
      return 0;
   }
}
