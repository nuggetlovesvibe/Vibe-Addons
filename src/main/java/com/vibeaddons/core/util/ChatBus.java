package com.vibeaddons.core.util;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Every incoming game message (chat and action bar), exactly as the server sent it, BEFORE any hider or reformatter
 * (ours or another mod's) can cancel or change it. Use this for detection; only hiders should use ALLOW_GAME /
 * MODIFY_GAME. Runs in an ALLOW_GAME phase ordered before the default phase, and never cancels.
 */
public final class ChatBus {
   public interface Listener {
      void onMessage(Component message, boolean overlay);
   }

   private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
   private static final Identifier PHASE = Identifier.fromNamespaceAndPath("vibeaddons", "detect");

   static {
      ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
      ClientReceiveMessageEvents.ALLOW_GAME.register(PHASE, (message, overlay) -> {
         for (Listener l : LISTENERS) {
            try {
               l.onMessage(message, overlay);
            } catch (Throwable ignored) {
            }
         }
         return true;
      });
   }

   private ChatBus() {
   }

   public static void listen(Listener listener) {
      LISTENERS.add(listener);
   }
}
