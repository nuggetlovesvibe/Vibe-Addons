package com.vibeaddons.core.util;

import com.vibeaddons.core.Feature;
import com.vibeaddons.core.FeatureManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * Drop-in versions of the Fabric tick, world and HUD events for modules. An error in one module is logged and skipped
 * instead of closing the game, and {@code /vibe perf} can measure how much time each module takes.
 */
public final class SafeEvents {
   private static final List<Slot> SLOTS = new ArrayList<>();
   private static final long LOG_EVERY_MS = 60_000L;
   private static boolean measuring;
   private static long measureStart;

   public static final StartTicks START_CLIENT_TICK = new StartTicks();
   public static final EndTicks END_CLIENT_TICK = new EndTicks();
   public static final World COLLECT_SUBMITS = new World();

   private SafeEvents() {
   }

   public static final class StartTicks {
      public void register(ClientTickEvents.StartTick listener) {
         Slot s = new Slot("tick");
         ClientTickEvents.START_CLIENT_TICK.register(mc -> s.run(() -> listener.onStartTick(mc)));
      }
   }

   public static final class EndTicks {
      public void register(ClientTickEvents.EndTick listener) {
         Slot s = new Slot("tick");
         ClientTickEvents.END_CLIENT_TICK.register(mc -> s.run(() -> listener.onEndTick(mc)));
      }
   }

   public static final class World {
      public void register(LevelRenderEvents.CollectSubmits listener) {
         Slot s = new Slot("world");
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            PoseStack pose = ctx.poseStack();
            PoseStack.Pose before = pose.last();
            if (!s.run(() -> listener.collectSubmits(ctx))) {
               // Undo whatever the failed module pushed: the game closes if the stack isn't back where it was.
               while (pose.last() != before && !pose.isEmpty()) {
                  pose.popPose();
               }
            }
         });
      }
   }

   public static void attachElementAfter(Identifier anchor, Identifier id, HudElement element) {
      HudElementRegistry.attachElementAfter(anchor, id, hud(element));
   }

   public static void attachElementBefore(Identifier anchor, Identifier id, HudElement element) {
      HudElementRegistry.attachElementBefore(anchor, id, hud(element));
   }

   private static HudElement hud(HudElement element) {
      Slot s = new Slot("HUD");
      return (g, delta) -> s.run(() -> element.extractRenderState(g, delta));
   }

   /** One registered handler and the module it belongs to. */
   private static final class Slot {
      private final String module;
      private final String kind;
      private long nanos;
      private long loggedAt;

      Slot(String kind) {
         Feature f = FeatureManager.initializing();
         this.module = f == null ? "Core" : f.name;
         this.kind = kind;
         SLOTS.add(this);
      }

      /** False when the handler failed. */
      boolean run(Runnable r) {
         long from = measuring ? System.nanoTime() : 0L;
         try {
            r.run();
            return true;
         } catch (OutOfMemoryError e) {
            throw e;
         } catch (Throwable t) {
            long now = System.currentTimeMillis();
            if (now - this.loggedAt > LOG_EVERY_MS) {
               this.loggedAt = now;
               LoggerFactory.getLogger("vibeaddons").error("{} ({}) failed", this.module, this.kind, t);
            }
            return false;
         } finally {
            if (from != 0L) {
               this.nanos += System.nanoTime() - from;
            }
         }
      }
   }

   /** /vibe perf: measures every module for some seconds, then lists the slowest in chat. */
   public static void measure(int seconds) {
      if (measuring) {
         Chat.mod("§7Already measuring.");
         return;
      }
      for (Slot s : SLOTS) {
         s.nanos = 0L;
      }
      measureStart = System.nanoTime();
      measuring = true;
      Chat.mod("§7Measuring modules for §f" + seconds + "s§7, keep playing...");
      Ticks.later(seconds * 20, SafeEvents::report);
   }

   private static void report() {
      measuring = false;
      double total = Math.max(1L, System.nanoTime() - measureStart);
      java.util.Map<String, Long> by = new java.util.HashMap<>();
      long all = 0L;
      for (Slot s : SLOTS) {
         by.merge(s.module, s.nanos, Long::sum);
         all += s.nanos;
      }
      Chat.mod("§7Modules used §f" + percent(all / total) + " §7of the time at §f" + Minecraft.getInstance().getFps() + " FPS§7. Slowest:");
      by.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(10).filter(e -> e.getValue() > 0L)
         .forEach(e -> Chat.local(net.minecraft.network.chat.Component.literal("§8- §f" + e.getKey() + " §7" + percent(e.getValue() / total))));
   }

   private static String percent(double part) {
      return String.format(Locale.ROOT, "%.2f%%", part * 100.0);
   }
}
