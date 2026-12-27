package com.vibeaddons.features.npcchat;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.Skyblock;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hide NPC Chat: hides "[NPC] Name: ..." lines while on. The built-in spam lists of Chat Tweaks and Chat Replacements
 * skip NPC lines (see {@link #isNpc}), so this module alone decides whether they show.
 */
public final class HideNpcChat extends Feature {
   public static final HideNpcChat INSTANCE = new HideNpcChat();
   private static final Logger LOG = LoggerFactory.getLogger("vibeaddons");
   private static final Pattern NPC = Pattern.compile("^\\s*\\[NPC] ");

   private HideNpcChat() {
      super("hidenpcchat", "Hide NPC Chat", "Hides everything NPCs say in chat. Turn it off to see NPC messages", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "☺";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   /** Whether this message, with its colour codes removed, is an NPC talking. */
   public static boolean isNpc(String plain) {
      return NPC.matcher(plain).find();
   }

   @Override
   public void init() {
      // The game only logs chat lines that nothing hid. Logging NPC lines as they arrive shows whether one that is
      // missing from chat was sent at all.
      PacketHooks.register(packet -> {
         if (packet instanceof ClientboundSystemChatPacket p && !p.overlay()) {
            String s = Skyblock.strip(p.content().getString());
            if (isNpc(s)) {
               LOG.info("[Vibe Addons] NPC line received (Hide NPC Chat {}): {}", this.isEnabled() ? "on" : "off", s);
            }
         }
         return false;
      });
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
         overlay || !this.isEnabled() || !isNpc(Skyblock.strip(message.getString())));
   }
}
