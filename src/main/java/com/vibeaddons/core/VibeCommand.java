package com.vibeaddons.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.update.Updater;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** /vibe opens the menu, /vibe list lists features, /vibe toggle &lt;id&gt; flips one, /vibe disableall turns every module off, /vibe update checks for / installs updates. Stand-in until the main menu exists. */
public final class VibeCommand {
   private VibeCommand() {
   }

   public static void register() {
      ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
         ClientCommands.literal("vibe")
            .executes(ctx -> {
               if (!License.allowed()) {
                  return keyHelp(ctx.getSource());
               }
               VibeAddons.requestOpenMenu();
               return 1;
            })
            .then(ClientCommands.literal("key")
               .executes(ctx -> keyHelp(ctx.getSource()))
               .then(ClientCommands.argument("key", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     License.setKey(StringArgumentType.getString(ctx, "key"));
                     ctx.getSource().sendFeedback(Component.literal("§7Checking key..."));
                     return 1;
                  })))
            .then(ClientCommands.literal("namekey")
               .executes(ctx -> {
                  ctx.getSource().sendFeedback(Component.literal("§dName key: §f/vibe namekey <key> §7(lets you set a custom name and prefix in the Custom Names settings)"));
                  return 1;
               })
               .then(ClientCommands.argument("key", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     var c = com.vibeaddons.features.customnames.CustomNamesConfig.get();
                     c.nameKey = StringArgumentType.getString(ctx, "key").trim().toUpperCase();
                     c.save();
                     com.vibeaddons.features.customnames.CustomNames.INSTANCE.upload(true);
                     ctx.getSource().sendFeedback(Component.literal("§7Name key saved for this account. Set your name and prefix in §f/vibe §7> Custom Names or on the website."));
                     return 1;
                  })))
            .then(ClientCommands.literal("cape")
               .executes(ctx -> {
                  ctx.getSource().sendFeedback(Component.literal("§dCape: §f/vibe cape <link> §7(image or GIF from Discord, Giphy, Tenor, Imgur...) or §f/vibe cape off"));
                  return 1;
               })
               .then(ClientCommands.argument("link", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     if (!License.allowed()) {
                        return keyHelp(ctx.getSource());
                     }
                     com.vibeaddons.features.cape.CapeFeature.INSTANCE.setCape(StringArgumentType.getString(ctx, "link"));
                     return 1;
                  })))
            .then(ClientCommands.literal("list").executes(ctx -> list(ctx.getSource())))
            .then(ClientCommands.literal("ferodebug").executes(ctx -> {
               com.vibeaddons.features.endermanferocity.EndermanFerocity.toggleDebug();
               return 1;
            }))
            .then(ClientCommands.literal("dungeondebug").executes(ctx -> {
               com.vibeaddons.core.util.Dungeon.dump();
               return 1;
            }))
            .then(ClientCommands.literal("dojodebug").executes(ctx -> {
               com.vibeaddons.features.dojo.Dojo.dump();
               return 1;
            }))
            .then(ClientCommands.literal("slayerdebug").executes(ctx -> {
               com.vibeaddons.features.partyslayer.PartySlayer.dump();
               return 1;
            }))
            .then(ClientCommands.literal("update").executes(ctx -> update(ctx.getSource())))
            .then(ClientCommands.literal("disableall").executes(ctx -> disableAll(ctx.getSource())))
            .then(ClientCommands.literal("toggle")
               .then(ClientCommands.argument("feature", StringArgumentType.word())
                  .suggests((ctx, b) -> {
                     FeatureManager.all().forEach(f -> b.suggest(f.id));
                     return b.buildFuture();
                  })
                  .executes(ctx -> toggle(ctx.getSource(), StringArgumentType.getString(ctx, "feature")))))));
   }

   private static int keyHelp(FabricClientCommandSource src) {
      String st = switch (License.state()) {
         case VALID -> "§aActive";
         case CHECKING -> "§7Checking...";
         case NO_KEY -> "§cNo key entered";
         case OFFLINE -> License.allowed() ? "§eLicense server offline, still unlocked" : "§cCan't reach the license server";
         case INVALID -> "§cRejected: " + License.reason();
      };
      if (License.keysOff()) {
         st = "§aKeys are turned off, no key needed";
      }
      src.sendFeedback(Component.literal("§dVibe Addons license: " + st));
      if (!License.allowed()) {
         src.sendFeedback(Component.literal("§7Type §f/vibe key <your key> §7to unlock the mod."));
      }
      return 1;
   }

   private static int list(FabricClientCommandSource src) {
      src.sendFeedback(t("§d" + VibeAddons.NAME + " §7V" + VibeAddons.version()));
      for (Category c : Category.values()) {
         var features = FeatureManager.in(c);
         if (features.isEmpty() || c == Category.ALL) {
            continue;
         }
         src.sendFeedback(t("§5" + c.displayName));
         for (Feature f : features) {
            src.sendFeedback(t((f.isEnabled() ? " §a● " : " §c○ ") + "§f" + f.name + " §8(" + f.id + ") §7" + f.description));
         }
      }
      return 1;
   }

   /** Chat text in Title Case. */
   private static Component t(String s) {
      return Component.literal(Draw.title(s));
   }

   private static int update(FabricClientCommandSource src) {
      switch (Updater.state()) {
         case AVAILABLE -> {
            Updater.downloadAndInstallAsync();
            src.sendFeedback(t("§dDownloading V" + Updater.latestVersion() + "..."));
         }
         case READY -> Updater.restartNow();
         case CHECKING, DOWNLOADING -> src.sendFeedback(t("§7Busy, try again in a moment"));
         default -> {
            Updater.checkAsync();
            src.sendFeedback(t("§7Checking for updates... run /vibe update again to install"));
         }
      }
      return 1;
   }

   /** Turns every module off (saved to config). Core services (updater, license, cosmetic sync, menu settings) aren't modules, so they keep running. */
   private static int disableAll(FabricClientCommandSource src) {
      if (!License.allowed()) {
         return keyHelp(src);
      }
      int n = 0;
      for (Feature f : FeatureManager.all()) {
         if (f.isEnabled()) {
            f.setEnabled(false);
            n++;
         }
      }
      src.sendFeedback(t("§dDisabled " + n + " module" + (n == 1 ? "" : "s")));
      return 1;
   }

   private static int toggle(FabricClientCommandSource src, String id) {
      var feature = FeatureManager.byId(id);
      if (feature.isEmpty()) {
         src.sendError(t("Unknown feature: " + id));
         return 0;
      }
      Feature f = feature.get();
      f.setEnabled(!f.isEnabled());
      src.sendFeedback(t("§d" + f.name + (f.isEnabled() ? " §aenabled" : " §cdisabled")));
      return 1;
   }
}
