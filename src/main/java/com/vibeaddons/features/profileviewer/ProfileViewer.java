package com.vibeaddons.features.profileviewer;

import com.vibeaddons.core.Api;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.util.Http;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Profile Viewer: /pv [name] opens a player's SkyBlock profile. Data comes through the Vibe Addons server. */
public final class ProfileViewer extends Feature {
   public static final ProfileViewer INSTANCE = new ProfileViewer();

   private ProfileViewer() {
      super("profileviewer", "Profile Viewer (locked)", "Locked: not available yet", Category.MISC, false);
   }

   /** Locked off: it needs the Vibe server's Hypixel lookup, which isn't set up. */
   @Override
   public boolean isEnabled() {
      return false;
   }

   @Override
   public void setEnabled(boolean enabled) {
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
         msg("Profile Viewer is locked for now.");
         return 0;
      }
      msg("Loading §f" + name + "§7's profile...");
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/pv?name=" + URLEncoder.encode(name, StandardCharsets.UTF_8)))
         .timeout(Duration.ofSeconds(20)).GET().build();
      Http.CLIENT.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
         JsonObject o = null;
         try {
            if (err == null) {
               o = JsonParser.parseString(res.body()).getAsJsonObject();
            }
         } catch (Exception ignored) {
         }
         JsonObject data = o;
         Minecraft.getInstance().execute(() -> {
            if (data == null) {
               msg("§cCouldn't reach the Vibe Addons server.");
            } else if (!data.has("ok") || !data.get("ok").getAsBoolean()) {
               String r = data.has("reason") ? data.get("reason").getAsString() : "error";
               msg("§c" + switch (r) {
                  case "unknown_player" -> "No player called " + name + ".";
                  case "no_api_key" -> "The profile viewer isn't set up on the server yet.";
                  case "rate_limited" -> "Too many lookups right now, try again in a minute.";
                  default -> "Couldn't load that profile (" + r + ").";
               });
            } else if (data.getAsJsonArray("profiles").isEmpty()) {
               msg("§c" + name + " has no SkyBlock profiles.");
            } else {
               Minecraft.getInstance().gui.setScreen(new PvScreen(data));
            }
         });
      });
      return 1;
   }
}
