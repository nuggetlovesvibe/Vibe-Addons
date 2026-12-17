package com.vibeaddons.features.foraging;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.TabLines;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Galatea / forest helpers and the Heart of the Forest display. */
public final class ForagingHelpers {
   private ForagingHelpers() {
   }

   /** Saved waypoints and HUD positions. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos hotf = new HudPos(0.01F, 0.45F);
      public List<Wp> waypoints = new ArrayList<>();

      public static final class Wp {
         public String name = "";
         public int x, y, z;
      }

      static Cfg get() {
         if (instance == null) instance = JsonConfig.load("forestHelpers", Cfg.class, Cfg::new);
         return instance;
      }

      void save() {
         JsonConfig.save("forestHelpers", this);
      }
   }

   static boolean inForest() {
      String a = Skyblock.area();
      String tab = TabLines.find("Area:");
      return a.contains("Galatea") || a.contains("Forest") || a.contains("Moonglade") || a.contains("Westbound") || tab != null && tab.contains("Galatea");
   }

   /** Galatea Helper: your own named waypoints on Galatea, plus the forest's tab info. */
   public static final class Galatea extends Feature {
      public static final Galatea INSTANCE = new Galatea();

      private Galatea() {
         super("galateahelper", "Galatea Helper", "Waypoints on Galatea: /galateawp add <name> saves where you stand, /galateawp remove <name>, /galateawp list, /galateawp clear", Category.FORAGING, false);
      }

      @Override
      public String icon() {
         return "♣";
      }

      @Override
      public void init() {
         ClientCommandRegistrationCallback.EVENT.register((d, c) -> d.register(ClientCommands.literal("galateawp")
            .then(ClientCommands.literal("add").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
               var p = Minecraft.getInstance().player;
               Cfg.Wp w = new Cfg.Wp();
               w.name = StringArgumentType.getString(ctx, "name");
               w.x = p.getBlockX();
               w.y = p.getBlockY();
               w.z = p.getBlockZ();
               Cfg.get().waypoints.removeIf(o -> o.name.equalsIgnoreCase(w.name));
               Cfg.get().waypoints.add(w);
               Cfg.get().save();
               Chat.mod("§aSaved waypoint §f" + w.name + " §7(" + w.x + ", " + w.y + ", " + w.z + ")");
               return 1;
            })))
            .then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
               String n = StringArgumentType.getString(ctx, "name");
               boolean ok = Cfg.get().waypoints.removeIf(o -> o.name.equalsIgnoreCase(n));
               Cfg.get().save();
               Chat.mod(ok ? "§aRemoved §f" + n : "§cNo waypoint called " + n);
               return 1;
            })))
            .then(ClientCommands.literal("clear").executes(ctx -> {
               Cfg.get().waypoints.clear();
               Cfg.get().save();
               Chat.mod("§aCleared all Galatea waypoints");
               return 1;
            }))
            .then(ClientCommands.literal("list").executes(ctx -> {
               if (Cfg.get().waypoints.isEmpty()) Chat.mod("§7No waypoints. §f/galateawp add <name>");
               for (Cfg.Wp w : Cfg.get().waypoints) Chat.mod("§f" + w.name + " §7(" + w.x + ", " + w.y + ", " + w.z + ")");
               return 1;
            }))));
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || Cfg.get().waypoints.isEmpty() || !inForest()) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player == null) return;
               for (Cfg.Wp w : Cfg.get().waypoints) {
                  AABB box = new AABB(w.x, w.y, w.z, w.x + 1, w.y + 1, w.z + 1);
                  WorldBoxes.filled(ctx, box, 0x5555FF55, true);
                  WorldBoxes.outline(ctx, box, 0xFF55FF55, 2.0F, true);
                  double dist = Math.sqrt(mc.player.distanceToSqr(w.x + 0.5, w.y, w.z + 0.5));
                  WorldBoxes.text(ctx, new Vec3(w.x + 0.5, w.y + 1.6, w.z + 0.5), w.name + " §7" + (int) dist + "m", 0x55FF55, 1.2F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Heart of the Forest Display: whispers and HOTF info from the tab list. */
   public static final class Hotf extends Feature {
      public static final Hotf INSTANCE = new Hotf();

      private Hotf() {
         super("hotfdisplay", "Heart of the Forest Display", "Shows your Forest Whispers and Heart of the Forest info from the tab list on screen", Category.FORAGING, false);
      }

      @Override
      public String icon() {
         return "❦";
      }

      @Override
      public void init() {
         TextHud.register("Heart of the Forest", "hotfdisplay", () -> Cfg.get().hotf, new HudPos(0.01F, 0.45F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 130, preview -> {
            List<String> out = new ArrayList<>(TabLines.widget("Heart of the Forest"));
            if (out.isEmpty()) {
               for (String l : TabLines.lines()) {
                  String p = Skyblock.strip(l);
                  if (p.contains("Whispers") || p.contains("HOTF") || p.contains("Forest Essence")) out.add(l.trim());
               }
               if (!out.isEmpty()) out.add(0, "§2Heart of the Forest");
            }
            if (out.isEmpty() && preview) return List.of("§2Heart of the Forest", "§7Forest Whispers: §b12,345");
            return out;
         });
      }
   }
}
