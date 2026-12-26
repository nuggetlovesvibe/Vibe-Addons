package com.vibeaddons.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.update.Updater;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** /vibe opens the menu, /vibe list lists features, /vibe toggle &lt;id&gt; flips one, /vibe disableall turns every module off, /vibe update checks for / installs updates, /vibe config shows the shareable config folder. Stand-in until the main menu exists. */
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
            .then(ClientCommands.literal("config")
               .executes(ctx -> configFolder(ctx.getSource()))
               .then(ClientCommands.literal("save")
                  .then(ClientCommands.argument("name", StringArgumentType.word())
                     .executes(ctx -> configSave(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
               .then(ClientCommands.literal("load")
                  .then(ClientCommands.argument("name", StringArgumentType.word())
                     .suggests((ctx, b) -> {
                        ConfigFolder.profileNames().forEach(b::suggest);
                        return b.buildFuture();
                     })
                     .executes(ctx -> configLoad(ctx.getSource(), StringArgumentType.getString(ctx, "name"))))))
            .then(ClientCommands.literal("list").executes(ctx -> list(ctx.getSource())))
            .then(ClientCommands.literal("perf").executes(ctx -> {
               com.vibeaddons.core.util.SafeEvents.measure(10);
               return 1;
            }))
            .then(ClientCommands.literal("hypixelkey")
               .executes(ctx -> {
                  com.vibeaddons.features.partyfinder.HypixelStats.keyHelp();
                  return 1;
               })
               .then(ClientCommands.argument("key", StringArgumentType.greedyString())
                  .executes(ctx -> {
                     com.vibeaddons.features.partyfinder.HypixelStats.setKey(StringArgumentType.getString(ctx, "key"));
                     return 1;
                  })))
            .then(com.vibeaddons.features.partyfinder.PartyBlacklist.command())
            .then(com.vibeaddons.features.partyfinder.PositionMessages.command())
            .then(ClientCommands.literal("ferodebug").executes(ctx -> {
               com.vibeaddons.features.endermanferocity.EndermanFerocity.toggleDebug();
               return 1;
            }))
            .then(ClientCommands.literal("dungeondebug").executes(ctx -> {
               com.vibeaddons.core.util.Dungeon.dump();
               return 1;
            }))
            .then(ClientCommands.literal("chestdebug").executes(ctx -> {
               com.vibeaddons.features.croesus.ChestProfit.INSTANCE.dump();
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
            .then(ClientCommands.literal("requeue").then(ClientCommands.literal("cancel").executes(ctx -> {
               boolean was = com.vibeaddons.features.dungeons.AutoRequeue.INSTANCE.cancel();
               ctx.getSource().sendFeedback(Component.literal(was ? "§dAuto Requeue cancelled." : "§7No requeue pending."));
               return 1;
            })))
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

   private static int configFolder(FabricClientCommandSource src) {
      java.nio.file.Path dir = ConfigFolder.dir();
      src.sendFeedback(Component.literal("§dConfig folder: §f" + dir.toAbsolutePath()));
      src.sendFeedback(Component.literal("§7Saved on every setting change. Copy it into another .minecraft (game closed) to share your setup."));
      src.sendFeedback(Component.literal("§7Presets: §f/vibe config save <name>§7, §f/vibe config load <name>"));
      var names = ConfigFolder.profileNames();
      if (!names.isEmpty()) {
         src.sendFeedback(Component.literal("§7Saved presets: §f" + String.join(", ", names)));
      }
      return 1;
   }

   private static int configSave(FabricClientCommandSource src, String raw) {
      String name = ConfigFolder.cleanName(raw);
      if (name == null) {
         src.sendError(Component.literal("Bad preset name"));
         return 0;
      }
      try {
         int n = ConfigFolder.saveProfile(name);
         src.sendFeedback(Component.literal("§dSaved preset §f" + name + " §7(" + n + " files)"));
         return 1;
      } catch (Exception e) {
         src.sendError(Component.literal("Couldn't save preset: " + e.getMessage()));
         return 0;
      }
   }

   private static int configLoad(FabricClientCommandSource src, String raw) {
      String name = ConfigFolder.cleanName(raw);
      try {
         int n = name == null ? -1 : ConfigFolder.loadProfile(name);
         if (n < 0) {
            src.sendError(Component.literal("No preset named " + raw));
            return 0;
         }
         src.sendFeedback(Component.literal("§dPreset §f" + name + " §dwill load on next launch §7(" + n + " files). Restart Minecraft to apply."));
         return 1;
      } catch (Exception e) {
         src.sendError(Component.literal("Couldn't load preset: " + e.getMessage()));
         return 0;
      }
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
