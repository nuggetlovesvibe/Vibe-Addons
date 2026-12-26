package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.features.partyfinder.HypixelStats;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Profile Viewer: /pv [name] opens a player's SkyBlock profile. Asks Hypixel directly with the user's own API key. */
public final class ProfileViewer extends Feature {
   public static final ProfileViewer INSTANCE = new ProfileViewer();

   private ProfileViewer() {
      super("profileviewer", "Profile Viewer", "/pv [name] shows a player's SkyBlock profile. Needs your own Hypixel API key (/vibe hypixelkey)", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "☺";
   }

   @Override
   public int iconColor() {
      return 0xFFB98CFF;
   }

   @Override
   public void init() {
      SafeEvents.END_CLIENT_TICK.register(mc -> {
         String name = this.next;
         if (name != null && mc.player != null) {
            this.next = null;
            mc.gui.setScreen(new PvScreen(name));
         }
      });
      ClientCommandRegistrationCallback.EVENT.register((d, ctx) -> {
         for (String cmd : new String[]{"pv", "vibepv"}) {
            d.register(ClientCommands.literal(cmd)
               .executes(c -> open(Minecraft.getInstance().getUser().getName()))
               .then(ClientCommands.argument("player", StringArgumentType.word()).suggests((c, b) -> {
                  // Names of players in the current lobby (tab list), skipping Hypixel's fake tab entries.
                  var conn = Minecraft.getInstance().getConnection();
                  String rem = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
                  if (conn != null) {
                     conn.getOnlinePlayers().stream().map(i -> i.getProfile().name()).filter(n -> n != null && n.matches("[A-Za-z0-9_]{3,16}"))
                        .filter(n -> n.toLowerCase(java.util.Locale.ROOT).startsWith(rem)).distinct().sorted(String.CASE_INSENSITIVE_ORDER).forEach(b::suggest);
                  }
                  return b.buildFuture();
               }).executes(c -> open(StringArgumentType.getString(c, "player")))));
         }
      });
   }

   /** A player's name for a chat line: clicking it opens their profile. A rank in front of the name is fine. */
   public static MutableComponent clickableName(String color, String name) {
      String player = name.substring(name.lastIndexOf(' ') + 1);
      return Component.literal(color + name).withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/vibepv " + player))
         .withHoverEvent(new HoverEvent.ShowText(Component.literal("§eClick to view §b" + player + "§e's profile"))));
   }

   static void msg(String s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal("§d[Vibe Addons] §7" + s));
      }
   }

   /** Player to show on the next tick: the chat screen closes itself after running a command. */
   private String next;

   public int open(String name) {
      if (!this.isEnabled()) {
         msg("Turn on Profile Viewer in the Vibe menu first.");
         return 0;
      }
      if (!HypixelStats.hasKey()) {
         msg("The profile viewer needs your own Hypixel API key.");
         HypixelStats.keyHelp();
         return 0;
      }
      this.next = name;
      return 1;
   }
}
