package com.vibeaddons.core.util;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;

/** Clientbound packets, seen before the game handles them. A listener returns true to drop the packet. */
public final class PacketHooks {
   private static final List<Predicate<Packet<?>>> LISTENERS = new CopyOnWriteArrayList<>();

   private PacketHooks() {
   }

   public static void register(Predicate<Packet<?>> listener) {
      LISTENERS.add(listener);
   }

   /** Called from the packet mixin. */
   public static boolean cancel(Packet<?> packet) {
      // Bundled packets are handled inside the bundle and never reach the mixin one by one: show them to the listeners too.
      // They can't be dropped on their own.
      if (packet instanceof BundlePacket<?> bundle) {
         for (Packet<?> p : bundle.subPackets()) {
            cancel(p);
         }
         return false;
      }
      boolean cancel = false;
      for (Predicate<Packet<?>> l : LISTENERS) {
         try {
            cancel |= l.test(packet);
         } catch (Throwable ignored) {
         }
      }
      return cancel;
   }
}
