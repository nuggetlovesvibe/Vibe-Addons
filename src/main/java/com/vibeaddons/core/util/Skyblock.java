package com.vibeaddons.core.util;

import com.vibeaddons.features.tunnelmaps.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/** Location checks from the vanilla scoreboard, so no other mod is needed. */
public final class Skyblock {
   /** Same as {@code replaceAll("§.", "")}, compiled once instead of on every call. */
   private static final java.util.regex.Pattern CODES = java.util.regex.Pattern.compile("§.");
   private static long checkedAt;
   private static boolean inSkyblock;
   private static String area = "";
   private static boolean inMineshaft;

   private Skyblock() {
   }

   public static String strip(String s) {
      if (s == null) {
         return "";
      }
      // Most strings have no codes: skip the regex entirely.
      return s.indexOf('§') < 0 ? s : CODES.matcher(s).replaceAll("");
   }

   private static void refresh() {
      long now = System.currentTimeMillis();
      if (now - checkedAt < 1000L) {
         return;
      }
      checkedAt = now;
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            inSkyblock = false;
            area = "";
            inMineshaft = false;
            return;
         }
         Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
         inSkyblock = obj != null && strip(obj.getDisplayName().getString()).toUpperCase().contains("SKYBLOCK");
         String a = "";
         boolean shaft = false;
         for (String line : Area.sidebarLines()) {
            if (a.isEmpty() && (line.contains("⏣") || line.contains("ф"))) {
               a = Area.plain(line);
            }
            // Hypixel splits sidebar words with emoji/odd glyphs, so match on ASCII letters only.
            if (squash(line).contains("mineshaft")) {
               shaft = true;
            }
         }
         if (!shaft && mc.getConnection() != null) {
            for (net.minecraft.client.multiplayer.PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
               net.minecraft.network.chat.Component n = p.getTabListDisplayName();
               if (n != null && squash(n.getString()).startsWith("area:mineshaft")) {
                  shaft = true;
                  break;
               }
            }
         }
         area = a;
         inMineshaft = shaft;
      } catch (Throwable t) {
         inSkyblock = false;
      }
   }

   /** Lowercase ASCII letters, digits and ':' only (drops codes, spaces, emoji). */
   private static String squash(String raw) {
      String t = strip(raw);
      StringBuilder b = new StringBuilder(t.length());
      for (int i = 0; i < t.length(); i++) {
         char c = t.charAt(i);
         if (c < 128 && (Character.isLetterOrDigit(c) || c == ':')) {
            b.append(Character.toLowerCase(c));
         }
      }
      return b.toString();
   }

   /** In a Glacite Mineshaft (sidebar or tab "Area: Mineshaft"), robust to Hypixel's mid-word glyph splitting. */
   public static boolean inMineshaft() {
      refresh();
      return inMineshaft;
   }

   public static boolean inSkyblock() {
      refresh();
      return inSkyblock;
   }

   /** The sidebar location line, like "Dwarven Mines". Empty if unknown. */
   public static String area() {
      refresh();
      return area;
   }
}
