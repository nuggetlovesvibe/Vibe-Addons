package com.vibeaddons.features.tunnelmaps;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Works out which SkyBlock area you're in from Hypixel's sidebar (e.g. "⏣ Dwarven Base Camp"),
 * with the tab list ("Area: ...") as a fallback. Reads the vanilla scoreboard only; needs no other mod.
 */
public final class Area {
   /** Compiled once instead of on every call (same regex as before). */
   private static final java.util.regex.Pattern RX_SPACES = java.util.regex.Pattern.compile("\\s+");
   public static final Set<String> TUNNEL_AREAS = Set.of("Glacite Tunnels", "Dwarven Base Camp", "Great Glacite Lake", "Fossil Research Center");
   private static String cached = "";
   private static long cachedAt;

   private Area() {
   }

   public static String current() {
      long now = System.currentTimeMillis();
      if (now - cachedAt >= 500L) {
         cachedAt = now;
         try {
            cached = read();
         } catch (Throwable t) {
            cached = "";
         }
      }
      return cached;
   }

   public static boolean inTunnels() {
      return TUNNEL_AREAS.contains(current());
   }

   /** Strips colour codes and anything that isn't a letter, digit, space or common punctuation (icons, padding glyphs). */
   public static String plain(String s) {
      String t = Graph.clean(s);
      StringBuilder b = new StringBuilder(t.length());
      for (int i = 0; i < t.length(); i++) {
         char c = t.charAt(i);
         if (Character.isLetterOrDigit(c) || c == ' ' || c == '\'' || c == '-' || c == ':' || c == '.' || c == ',') {
            b.append(c);
         } else {
            b.append(' ');
         }
      }
      return RX_SPACES.matcher(b.toString()).replaceAll(" ").trim();
   }

   /** Client ticks so far; the sidebar cache below is rebuilt once per tick. */
   private static int tick;
   private static int linesTick = -1;
   private static Object linesLevel;
   private static List<String> lines = List.of();

   static {
      net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.START_CLIENT_TICK.register(mc -> tick++);
   }

   /**
    * The sidebar's lines, top to bottom. About 15 modules read this, some several times a frame, so it is built once
    * per client tick (at most one tick old) and each caller gets its own copy, as before.
    */
   public static List<String> sidebarLines() {
      Minecraft mc = Minecraft.getInstance();
      if (tick != linesTick || mc.level != linesLevel) {
         lines = readSidebarLines(mc);
         linesTick = tick;
         linesLevel = mc.level;
      }
      return new ArrayList<>(lines);
   }

   private static List<String> readSidebarLines(Minecraft mc) {
      List<String> out = new ArrayList<>();
      if (mc.level == null) {
         return out;
      }
      Scoreboard sb = mc.level.getScoreboard();
      Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
      if (obj == null) {
         return out;
      }
      for (PlayerScoreEntry e : sb.listPlayerScores(obj)) {
         if (e.isHidden()) {
            continue;
         }
         PlayerTeam team = sb.getPlayersTeam(e.owner());
         // ownerName() is the entry's display text if the server set one, else its name; the team adds prefix/suffix.
         out.add(PlayerTeam.formatNameForTeam(team, e.ownerName()).getString());
         if (e.display() != null) {
            out.add(e.display().getString());
         }
      }
      return out;
   }

   private static String read() {
      List<String> lines = new ArrayList<>();
      for (String l : sidebarLines()) {
         lines.add(plain(l));
      }
      // 1. Any sidebar line naming a known tunnel area.
      for (String l : lines) {
         for (String a : TUNNEL_AREAS) {
            if (l.contains(a)) {
               return a;
            }
         }
      }
      // 2. Tab list "Area: X" fallback (area names there are island-level, e.g. "Dwarven Mines").
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() != null) {
         for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
            Component name = p.getTabListDisplayName();
            if (name == null) {
               continue;
            }
            String l = plain(name.getString());
            for (String a : TUNNEL_AREAS) {
               if (l.contains(a)) {
                  return a;
               }
            }
         }
      }
      // 3. For the inventory hint: the sidebar's location line, which starts with an icon on Hypixel.
      for (String raw : sidebarLines()) {
         String c = Graph.clean(raw).trim();
         if (!c.isEmpty() && (c.charAt(0) == '⏣' || c.charAt(0) == 'ф')) {
            return plain(c);
         }
      }
      return "";
   }
}
