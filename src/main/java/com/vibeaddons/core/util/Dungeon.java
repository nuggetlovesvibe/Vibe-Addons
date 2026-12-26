package com.vibeaddons.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/**
 * Catacombs state read from the sidebar and tab list. Boss-room bounds and the tab-list format come from NoammAddons
 * (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class Dungeon {
   /** "[45] Name ♲ (Mage XL)" / "[12] [MVP+] Name (DEAD)". */
   private static final Pattern TAB = Pattern.compile("\\[\\d+] (?:\\[[^]]+] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");
   private static final AABB[] BOSS = {
      box(-14, 55, 49, -72, 146, -40),
      box(-40, 99, -40, 24, 54, 59),
      box(-40, 118, -40, 42, 64, 37),
      box(-40, 112, -40, 50, 53, 47),
      box(-40, 112, -8, 50, 53, 118),
      box(-40, 51, -8, 22, 110, 134),
      box(-8, 0, -8, 134, 254, 147)
   };

   public record Teammate(String name, String clazz, boolean dead) {
   }

   private static long teamAt;
   private static List<Teammate> team = List.of();

   private Dungeon() {
   }

   private static AABB box(double x0, double y0, double z0, double x1, double y1, double z1) {
      return new AABB(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1));
   }

   private static final DungeonState STATE = new DungeonState();
   private static long locAt;
   private static ClientLevel level;

   /** Listens for the chat lines that name the floor. Call before any feature that reads chat. */
   public static void register() {
      ChatBus.listen((msg, overlay) -> {
         if (!overlay) {
            checkWorld();
            STATE.chat(Skyblock.strip(msg.getString()), System.currentTimeMillis());
         }
      });
   }

   private static void checkWorld() {
      ClientLevel now = Minecraft.getInstance().level;
      if (now != level) {
         level = now;
         locAt = 0L;
         STATE.newWorld();
      }
   }

   private static void refreshLocation() {
      checkWorld();
      long now = System.currentTimeMillis();
      if (level == null || now - locAt < 1000L) {
         return;
      }
      locAt = now;
      try {
         Minecraft mc = Minecraft.getInstance();
         List<String> sidebar = new ArrayList<>();
         for (String raw : com.vibeaddons.features.tunnelmaps.Area.sidebarLines()) {
            sidebar.add(Skyblock.strip(raw));
         }
         List<String> tab = new ArrayList<>();
         if (mc.getConnection() != null) {
            for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
               Component name = p.getTabListDisplayName();
               if (name != null) {
                  tab.add(Skyblock.strip(name.getString()));
               }
            }
         }
         Objective obj = level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
         boolean skyblock = obj == null || Skyblock.strip(obj.getDisplayName().getString()).toUpperCase(java.util.Locale.ROOT).contains("SKYBLOCK");
         STATE.read(sidebar, tab, skyblock, now);
      } catch (Throwable ignored) {
      }
   }

   /** When this run began (ms), from the sidebar's "Time Elapsed", or 0 if unknown. */
   public static long runStart() {
      refreshLocation();
      return STATE.runStart();
   }

   /** Master Mode run (from "The Catacombs (M7)"). */
   public static boolean master() {
      refreshLocation();
      return STATE.master();
   }

   public static boolean inDungeon() {
      refreshLocation();
      return STATE.in();
   }

   /** 1-7 from "The Catacombs (M7)", 0 for Entrance, -1 when unknown. */
   public static int floor() {
      refreshLocation();
      return STATE.floor();
   }

   public static boolean inBoss() {
      Minecraft mc = Minecraft.getInstance();
      int f = floor();
      if (mc.player == null || !STATE.in() || f == 0) {
         return false;
      }
      // Every room sits at negative x and z, so past that you are in a boss room whatever the floor is.
      if (mc.player.getX() > 0 || mc.player.getZ() > 0) {
         return true;
      }
      if (f < 1 || f > 7) {
         return false;
      }
      return BOSS[f - 1].contains(mc.player.position());
   }

   /** In a dungeon but not in the boss room. */
   public static boolean inClear() {
      return inDungeon() && !inBoss();
   }

   /** Party members in tab-list order (yourself included). Cached for a quarter of a second. */
   public static List<Teammate> teammates() {
      long now = System.currentTimeMillis();
      if (now - teamAt < 250L) {
         return team;
      }
      teamAt = now;
      List<Teammate> out = new ArrayList<>();
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.getConnection() != null) {
            for (PlayerInfo p : TabLines.infos()) {
               Component name = p.getTabListDisplayName();
               if (name == null) {
                  continue;
               }
               Matcher m = TAB.matcher(Skyblock.strip(name.getString()).trim());
               if (m.find()) {
                  String clazz = m.group(2);
                  boolean dead = clazz.equalsIgnoreCase("DEAD");
                  String prev = "";
                  for (Teammate t : team) {
                     if (t.name().equals(m.group(1))) {
                        prev = t.clazz();
                     }
                  }
                  out.add(new Teammate(m.group(1), dead ? prev : clazz, dead));
               }
            }
         }
      } catch (Throwable ignored) {
      }
      team = out;
      return out;
   }

   public static Teammate teammate(String name) {
      for (Teammate t : teammates()) {
         if (t.name().equalsIgnoreCase(name)) {
            return t;
         }
      }
      return null;
   }

   /** Default text colour of a dungeon class. */
   public static int classColor(String clazz) {
      return switch (clazz == null ? "" : clazz) {
         case "Archer" -> 0xFFFF5555;
         case "Berserk" -> 0xFFFFAA00;
         case "Healer" -> 0xFFFF55FF;
         case "Mage" -> 0xFF55FFFF;
         case "Tank" -> 0xFF55FF55;
         default -> 0xFFAAAAAA;
      };
   }

   /** /vibe dungeondebug: what the dungeon features see. */
   public static void dump() {
      locAt = 0L;
      teamAt = 0L;
      Chat.mod("§7In dungeon: §f" + inDungeon() + " §7floor: §f" + floor() + " §7master: §f" + master() + " §7boss: §f" + inBoss());
      for (String raw : com.vibeaddons.features.tunnelmaps.Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (!l.isEmpty()) {
            Chat.mod("§8sidebar: §7" + l);
         }
      }
      StringBuilder t = new StringBuilder();
      for (Teammate m : teammates()) {
         t.append(m.name()).append(" (").append(m.clazz()).append(m.dead() ? ", dead" : "").append(") ");
      }
      Chat.mod("§7Teammates: §f" + (t.length() == 0 ? "none" : t.toString()));
      Chat.mod("§7Score: §f" + com.vibeaddons.features.quoi.ScoreCalculator.INSTANCE.describe());
      Chat.mod("§7Map heads: §f" + com.vibeaddons.features.dungeons.qmap.QScan.describeMates());
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         int stars = 0;
         String sample = null;
         for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e.hasCustomName() && e.distanceToSqr(mc.player) < 40 * 40) {
               String n = Skyblock.strip(e.getCustomName().getString());
               if (n.contains("✯")) {
                  stars++;
                  if (sample == null) {
                     sample = n + " [" + e.getClass().getSimpleName() + "]";
                  }
               }
            }
         }
         Chat.mod("§7Starred tags within 40 blocks: §f" + stars + (sample == null ? "" : " §7e.g. §f" + sample));
         int blazes = 0;
         String blazeSample = null;
         for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (e.hasCustomName() && e.distanceToSqr(mc.player) < 40 * 40) {
               String n = Skyblock.strip(e.getCustomName().getString());
               if (n.contains("Blaze") && n.endsWith("❤")) {
                  blazes++;
                  if (blazeSample == null) {
                     blazeSample = n + " [" + e.getClass().getSimpleName() + "]";
                  }
               }
            }
         }
         Chat.mod("§7Blaze tags within 40 blocks: §f" + blazes + (blazeSample == null ? "" : " §7e.g. §f" + blazeSample));
         Chat.mod("§7Puzzles: §f" + com.vibeaddons.features.dungeons.PuzzleSolvers.INSTANCE.describe());
         com.vibeaddons.features.dungeons.map.DungeonScan.Unique room = com.vibeaddons.features.dungeons.map.DungeonScan.currentRoom;
         if (room != null) {
            int n = 0;
            for (java.util.List<net.minecraft.core.BlockPos> l : room.secrets.values()) {
               n += l.size();
            }
            Chat.mod("§7Room: §f" + room.name + " §7shape: §f" + (room.data == null ? "?" : room.data.shape()) + " §7rotation: §f"
               + room.rotation + " §7corner: §f" + (room.clay == null ? "none" : room.clay.getX() + " " + room.clay.getZ())
               + " §7secret waypoints: §f" + n);
         } else {
            Chat.mod("§7Room: §fnone");
         }
      }
   }
}
