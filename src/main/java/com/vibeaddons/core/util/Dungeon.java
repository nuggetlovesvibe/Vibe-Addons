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
   private static final Pattern TAB = Pattern.compile("^\\[\\d+] (?:\\[[^]]+] )*([A-Za-z0-9_]{1,16}) .*\\((\\w+)(?: (\\w+))?\\)$");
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

   public static boolean inDungeon() {
      return Skyblock.area().contains("Catacombs");
   }

   /** 1-7 from "The Catacombs (M7)", 0 for Entrance, -1 when unknown. */
   public static int floor() {
      String a = Skyblock.area();
      int open = a.indexOf('(');
      int close = a.indexOf(')', open + 1);
      if (open < 0 || close < 0) {
         return -1;
      }
      char c = a.charAt(close - 1);
      return Character.isDigit(c) ? c - '0' : 0;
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
               if (m.matches()) {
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
}
