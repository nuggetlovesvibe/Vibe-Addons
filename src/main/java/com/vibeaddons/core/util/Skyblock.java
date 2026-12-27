package com.vibeaddons.core.util;

import com.vibeaddons.features.tunnelmaps.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/** Location checks from the vanilla scoreboard, so no other mod is needed. */
public final class Skyblock {
   private static final java.util.regex.Pattern SPACES = java.util.regex.Pattern.compile("\\s+");
   private static long checkedAt;
   private static boolean inSkyblock;
   private static String area = "";
   private static boolean inMineshaft;
   private static String island = "";
   /** Hypixel island names as the tab list's "Area:" line spells them, used to tidy up whatever the tab shows. */
   private static final String[] ISLANDS = {"Private Island", "Garden", "Hub", "The Barn", "The Farming Islands", "The Park", "Golemforge", "Gold Mine",
      "Deep Caverns", "Dwarven Mines", "Crystal Hollows", "Mineshaft", "Spider's Den", "The End", "Crimson Isle", "Kuudra", "The Rift",
      "Jerry's Workshop", "Dungeon Hub", "Catacombs", "Backwater Bayou", "Galatea", "Dark Auction", "Mirrorverse"};

   private Skyblock() {
   }

   /** Removes § colour codes. Same result as {@code replaceAll("§.", "")}, without the regex. */
   public static String strip(String s) {
      if (s == null) {
         return "";
      }
      int at = s.indexOf('§');
      if (at < 0) {
         return s;
      }
      int n = s.length();
      StringBuilder b = new StringBuilder(n);
      int from = 0;
      while (at >= 0 && at + 1 < n) {
         char c = s.charAt(at + 1);
         if (c == '\n' || c == '\r' || c == '\u0085' || c == '\u2028' || c == '\u2029') {
            at = s.indexOf('§', at + 1); // a § at the end of a line is not a code
            continue;
         }
         b.append(s, from, at);
         from = at + 1 + Character.charCount(s.codePointAt(at + 1));
         at = s.indexOf('§', from);
      }
      return b.append(s, from, n).toString();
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
            island = "";
            inMineshaft = false;
            return;
         }
         Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
         inSkyblock = obj != null && strip(obj.getDisplayName().getString()).toUpperCase().contains("SKYBLOCK");
         String a = "";
         boolean shaft = false;
         for (String line : Area.sidebarLines()) {
            if (a.isEmpty() && (line.contains("⏣") || line.contains("ф"))) {
               a = cleanName(line);
            }
            // Hypixel splits sidebar words with emoji/odd glyphs, so match on ASCII letters only.
            if (squash(line).contains("mineshaft")) {
               shaft = true;
            }
         }
         String isl = "";
         if (mc.getConnection() != null) {
            for (net.minecraft.client.multiplayer.PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
               net.minecraft.network.chat.Component n = p.getTabListDisplayName();
               if (n == null) {
                  continue;
               }
               String raw = strip(n.getString());
               String sq = squash(raw);
               if (isl.isEmpty() && (sq.startsWith("area:") || sq.startsWith("dungeon:"))) {
                  isl = canonicalIsland(raw.substring(raw.indexOf(':') + 1));
               }
            }
         }
         if (squash(isl).equals("mineshaft")) {
            shaft = true;
         }
         area = a;
         island = isl;
         inMineshaft = shaft;
      } catch (Throwable t) {
         inSkyblock = false;
      }
   }

   /**
    * A sidebar / tab name with Hypixel's icons and hidden glyphs taken out. The glyphs sit inside words
    * (like "Dwa?rven Mines"), so they are dropped rather than turned into spaces.
    */
   public static String cleanName(String raw) {
      String t = strip(raw);
      StringBuilder b = new StringBuilder(t.length());
      for (int i = 0; i < t.length(); i++) {
         char c = t.charAt(i);
         if (c < 128 && (Character.isLetterOrDigit(c) || c == ' ' || c == '\'' || c == '-' || c == '.' || c == ',' || c == '(' || c == ')')) {
            b.append(c);
         }
      }
      return SPACES.matcher(b).replaceAll(" ").trim();
   }

   private static String canonicalIsland(String raw) {
      String clean = cleanName(raw);
      String sq = squash(clean);
      for (String i : ISLANDS) {
         if (squash(i).equals(sq)) {
            return i;
         }
      }
      for (String i : ISLANDS) {
         if (sq.contains(squash(i))) {
            return i;
         }
      }
      return clean;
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

   /** Connected to Hypixel, in any lobby or game. */
   public static boolean onHypixel() {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return false;
      }
      String brand = mc.getConnection().serverBrand();
      if (brand != null && brand.toLowerCase(java.util.Locale.ROOT).contains("hypixel")) {
         return true;
      }
      net.minecraft.client.multiplayer.ServerData s = mc.getCurrentServer();
      return s != null && s.ip.toLowerCase(java.util.Locale.ROOT).contains("hypixel.net");
   }

   public static boolean inSkyblock() {
      refresh();
      return inSkyblock;
   }

   /** The island from the tab list's "Area:" (or "Dungeon:") line, like "Crystal Hollows". Empty if unknown. */
   public static String island() {
      refresh();
      return island;
   }

   /** On any of these islands (tab "Area:"), ignoring case, spaces and Hypixel's glyphs. */
   public static boolean inIsland(String... names) {
      String i = squash(island());
      if (i.isEmpty()) {
         return false;
      }
      for (String n : names) {
         if (i.contains(squash(n))) {
            return true;
         }
      }
      return false;
   }

   /** The sidebar location (sub-area) or the island names this place, ignoring case, spaces and Hypixel's glyphs. */
   public static boolean inArea(String... names) {
      String a = squash(area());
      String i = squash(island);
      for (String n : names) {
         String q = squash(n);
         if (!q.isEmpty() && (a.contains(q) || i.contains(q))) {
            return true;
         }
      }
      return false;
   }

   /** The sidebar location line, like "Dwarven Mines". Empty if unknown. */
   public static String area() {
      refresh();
      return area;
   }
}
