package com.vibeaddons.features.waypointer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

/** Vibe Addons: wraps Waypointer's event listeners so nothing runs while the Waypoints module is off. */
public final class WaypointsGate {
   private WaypointsGate() {
   }

   public static ClientTickEvents.EndTick end(ClientTickEvents.EndTick l) {
      return mc -> {
         if (WaypointsFeature.on()) l.onEndTick(mc);
      };
   }

   public static ClientTickEvents.StartTick start(ClientTickEvents.StartTick l) {
      return mc -> {
         if (WaypointsFeature.on()) l.onStartTick(mc);
      };
   }

   public static ClientReceiveMessageEvents.ModifyGame modify(ClientReceiveMessageEvents.ModifyGame l) {
      return (m, overlay) -> WaypointsFeature.on() ? l.modifyReceivedGameMessage(m, overlay) : m;
   }

   public static ClientReceiveMessageEvents.Game game(ClientReceiveMessageEvents.Game l) {
      return (m, overlay) -> {
         if (WaypointsFeature.on()) l.onReceiveGameMessage(m, overlay);
      };
   }

   public static LevelRenderEvents.EndMain endMain(LevelRenderEvents.EndMain l) {
      return ctx -> {
         if (WaypointsFeature.on()) l.endMain(ctx);
      };
   }

   public static LevelRenderEvents.CollectSubmits submits(LevelRenderEvents.CollectSubmits l) {
      return ctx -> {
         if (WaypointsFeature.on()) l.collectSubmits(ctx);
      };
   }
}
