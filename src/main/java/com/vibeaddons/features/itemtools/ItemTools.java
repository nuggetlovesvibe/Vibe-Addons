package com.vibeaddons.features.itemtools;

import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Chat;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Shared bits of the item modules: commands that open a screen, and opening it from inside a server menu. */
final class ItemTools {
   private static Supplier<Screen> next;
   private static boolean hooked;

   private ItemTools() {
   }

   /** Opens the screen next tick (commands run while chat is still open), closing any server menu first. */
   static void open(Supplier<Screen> screen) {
      next = screen;
   }

   /** Registers /name, which opens the screen while the module is on. */
   static void command(String name, Feature feature, Supplier<Screen> screen) {
      hook();
      ClientCommandRegistrationCallback.EVENT.register((d, c) -> d.register(ClientCommands.literal(name).executes(ctx -> {
         openFor(feature, screen);
         return 1;
      })));
   }

   static void openFor(Feature feature, Supplier<Screen> screen) {
      if (feature.isEnabled()) {
         open(screen);
      } else {
         Chat.mod("§7Turn on §f" + feature.name + " §7in /vibe first.");
      }
   }

   static synchronized void hook() {
      if (hooked) {
         return;
      }
      hooked = true;
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         Supplier<Screen> s = next;
         if (s == null || mc.player == null) {
            return;
         }
         next = null;
         if (mc.player.containerMenu != mc.player.inventoryMenu) {
            mc.player.closeContainer();
         }
         mc.gui.setScreen(s.get());
      });
   }

   /** Runs a server command after closing the current screen. */
   static void run(String command) {
      Minecraft.getInstance().gui.setScreen(null);
      Chat.command(command);
   }
}
