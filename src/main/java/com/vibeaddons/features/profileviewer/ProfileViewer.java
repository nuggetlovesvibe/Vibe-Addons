package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.features.partyfinder.HypixelStats;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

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

   static void msg(String s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal("§d[Vibe Addons] §7" + s));
      }
   }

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
      msg("Loading §f" + name + "§7's profile...");
      HypixelStats.profiles(name, (root, realName, uuid, error) -> {
         if (error != null) {
            msg("§c" + switch (error) {
               case "unknown player" -> "No player called " + name + ".";
               case "API key rejected" -> "Hypixel rejected your API key. Get a new one at developer.hypixel.net, then /vibe hypixelkey <key>.";
               case "API limit reached" -> "Too many lookups right now, try again in a minute.";
               default -> "Couldn't load that profile (" + error + ").";
            });
            return;
         }
         JsonObject data = viewerData(root, realName, uuid);
         if (data.getAsJsonArray("profiles").isEmpty()) {
            msg("§c" + realName + " has no SkyBlock profiles.");
         } else {
            Minecraft.getInstance().gui.setScreen(new PvScreen(data));
         }
      });
      return 1;
   }

   /** Hypixel's skyblock/profiles answer in the form {@link PvScreen} reads: one entry per profile with this player's own data. */
   static JsonObject viewerData(JsonObject root, String name, String uuid) {
      JsonArray profiles = new JsonArray();
      if (root.get("profiles") instanceof JsonArray list) {
         for (JsonElement e : list) {
            if (!(e instanceof JsonObject p) || !(p.get("members") instanceof JsonObject members) || !(members.get(uuid) instanceof JsonObject member)) {
               continue;
            }
            JsonObject out = new JsonObject();
            out.addProperty("selected", p.get("selected") instanceof JsonPrimitive s && s.getAsBoolean());
            out.addProperty("cute", p.get("cute_name") instanceof JsonPrimitive c ? c.getAsString() : "Unknown");
            out.addProperty("mode", p.get("game_mode") instanceof JsonPrimitive m ? m.getAsString() : "normal");
            out.addProperty("members", members.size());
            out.add("bank", p.get("banking") instanceof JsonObject b && b.get("balance") instanceof JsonPrimitive v ? v : JsonNull.INSTANCE);
            out.add("member", member);
            profiles.add(out);
         }
      }
      JsonObject data = new JsonObject();
      data.addProperty("name", name);
      data.addProperty("uuid", uuid);
      data.add("profiles", profiles);
      return data;
   }
}
