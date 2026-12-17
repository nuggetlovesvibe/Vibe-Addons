package com.vibeaddons.core.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.util.Util;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Server TPS (from time updates) and your ping. TPS logic ported from Odin (odtheking), BSD-3-Clause. */
public final class ServerStats {
   private static final int HISTORY = 20;
   private static final float[] LOG = new float[HISTORY];
   private static int index;
   private static int count;
   private static long prevTime;
   private static float tps = 20.0F;
   /** Measured round trip in ms (-1 until the first reply). Hypixel's tab list latency is useless (often 1ms). */
   private static volatile int measuredPing = -1;
   private static long lastPingSent;

   private ServerStats() {
   }

   public static void register() {
      // Every 2 seconds send a ping request; the server answers with a pong carrying our timestamp back.
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.getConnection() == null || mc.player == null) {
            measuredPing = -1;
            return;
         }
         // Only measure while a module shows ping, so no extra packets are sent otherwise.
         if (!pingWanted()) {
            return;
         }
         long now = Util.getMillis();
         if (now - lastPingSent >= 2000L) {
            lastPingSent = now;
            mc.getConnection().send(new ServerboundPingRequestPacket(now));
         }
      });
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundSetTimePacket) {
            long now = System.currentTimeMillis();
            if (prevTime != 0L) {
               tps = Math.max(0.0F, Math.min(20.0F, 20000.0F / (now - prevTime + 1)));
               LOG[index] = tps;
               index = (index + 1) % HISTORY;
               count = Math.min(HISTORY, count + 1);
            }
            prevTime = now;
         }
         return false;
      });
   }

   /** Perf HUD, Break Ticks and Chat Commands (!ping) read ping(). */
   private static boolean pingWanted() {
      return com.vibeaddons.features.perfhud.PerfHud.INSTANCE.isEnabled()
         || com.vibeaddons.features.breakticks.BreakTicks.INSTANCE.isEnabled()
         || com.vibeaddons.features.chatcommands.ChatCommands.INSTANCE.isEnabled();
   }

   private static String f(float v) {
      return String.format("%.1f", v);
   }

   /** Latest TPS reading (20 until the server has sent two time updates). */
   public static float tps() {
      return tps;
   }

   public static String tpsString() {
      if (count == 0) {
         return "Current: " + f(tps);
      }
      float max = Float.NEGATIVE_INFINITY;
      float min = Float.POSITIVE_INFINITY;
      float sum = 0.0F;
      for (int i = 0; i < count; i++) {
         max = Math.max(max, LOG[i]);
         min = Math.min(min, LOG[i]);
         sum += LOG[i];
      }
      return "Current: " + f(tps) + " (max/min/avg) " + f(max) + "/" + f(min) + "/" + f(sum / count);
   }

   /** A pong came back carrying the Util.getMillis() time we (or the debug ping chart) sent. */
   public static void onPong(long sentAt) {
      long rtt = Util.getMillis() - sentAt;
      if (rtt >= 0 && rtt < 60000) {
         int prev = measuredPing;
         measuredPing = prev < 0 ? (int)rtt : Math.round(prev * 0.6F + rtt * 0.4F);
      }
   }

   public static int ping() {
      if (measuredPing >= 0) {
         return measuredPing;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.getConnection() == null) {
         return 0;
      }
      PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
      return info == null ? 0 : info.getLatency();
   }
}
