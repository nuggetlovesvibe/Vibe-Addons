package com.vibeaddons.core.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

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

   private static long locAt;
   private static boolean inDungeon;
   private static int floor = -1;
   private static boolean master;
   private static final Pattern FLOOR = Pattern.compile("\\((?:([FM])(\\d)|E)\\)");
   private static final Pattern TAB_AREA = Pattern.compile("(?:Area|Dungeon):\\s*(?:The\\s*)?Catacombs", Pattern.CASE_INSENSITIVE);

   /** Keeps letters, digits, spaces and brackets: Hypixel splits sidebar lines with emoji/odd glyphs mid-word. */
   private static String letters(String raw) {
      String t = Skyblock.strip(raw);
      StringBuilder b = new StringBuilder(t.length());
      for (int i = 0; i < t.length(); i++) {
         char c = t.charAt(i);
         if (c < 128 && (Character.isLetterOrDigit(c) || c == ' ' || c == '(' || c == ')' || c == ':')) {
            b.append(c);
         }
      }
      return b.toString();
   }

   private static void refreshLocation() {
      long now = System.currentTimeMillis();
      if (now - locAt < 1000L) {
         return;
      }
      locAt = now;
      boolean in = false;
      int f = -1;
      boolean m7 = false;
      try {
         for (String raw : com.vibeaddons.features.tunnelmaps.Area.sidebarLines()) {
            String l = letters(raw);
            String squashed = l.replace(" ", "").toLowerCase(java.util.Locale.ROOT);
            if (squashed.contains("thecatacombs")) {
               in = true;
               Matcher m = FLOOR.matcher(l.replace(" ", ""));
               if (m.find()) {
                  f = m.group(2) == null ? 0 : m.group(2).charAt(0) - '0';
                  m7 = "M".equals(m.group(1));
               }
            }
         }
         if (!in) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() != null) {
               for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
                  Component name = p.getTabListDisplayName();
                  if (name != null && TAB_AREA.matcher(letters(name.getString())).find()) {
                     in = true;
                     break;
                  }
               }
            }
         }
      } catch (Throwable ignored) {
      }
      inDungeon = in;
      floor = in ? f : -1;
      master = in && m7;
   }

   /** Master Mode run (from "The Catacombs (M7)"). */
   public static boolean master() {
      refreshLocation();
      return master;
   }

   public static boolean inDungeon() {
      refreshLocation();
      return inDungeon;
   }

   /** 1-7 from "The Catacombs (M7)", 0 for Entrance, -1 when unknown. */
   public static int floor() {
      refreshLocation();
      return floor;
   }

   public static boolean inBoss() {
      Minecraft mc = Minecraft.getInstance();
      int f = floor();
      if (mc.player == null || f < 1 || f > 7) {
         return false;
      }
      return BOSS[f - 1].contains(mc.player.position());
   }

   /** In a dungeon but not in the boss room. */
   public static boolean inClear() {
      return inDungeon() && !inBoss();
   }

   /** Party members from the tab list (yourself included). Cached for half a second. */
   public static List<Teammate> teammates() {
      long now = System.currentTimeMillis();
      if (now - teamAt < 500L) {
         return team;
      }
      teamAt = now;
      List<Teammate> out = new ArrayList<>();
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.getConnection() != null) {
            for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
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
      Chat.mod("§7In dungeon: §f" + inDungeon() + " §7floor: §f" + floor() + " §7boss: §f" + inBoss());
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
