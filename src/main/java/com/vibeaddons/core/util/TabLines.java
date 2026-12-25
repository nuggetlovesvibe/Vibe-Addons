package com.vibeaddons.core.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/** Tab list text lines (colour codes kept), in tab order, cached for half a second. Also reads Hypixel tab widgets. */
public final class TabLines {
   private static final Comparator<PlayerInfo> ORDER = Comparator
      .comparingInt((PlayerInfo info) -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
      .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
      .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
   private static List<String> cache = List.of();
   private static long at;

   private TabLines() {
   }

   private static List<PlayerInfo> infos = List.of();
   private static long infosTick = -1L;
   private static Object infosFrom;

   /** The tab list's entries in the order the game shows them. Sorted once per tick for every module; read-only. */
   public static List<PlayerInfo> infos() {
      var connection = Minecraft.getInstance().getConnection();
      if (connection == null) return List.of();
      if (infosTick != Ticks.now() || infosFrom != connection) {
         List<PlayerInfo> sorted = new ArrayList<>(connection.getListedOnlinePlayers());
         sorted.sort(ORDER);
         infos = java.util.Collections.unmodifiableList(sorted);
         infosTick = Ticks.now();
         infosFrom = connection;
      }
      return infos;
   }

   /** Formatted lines (with § codes). */
   public static List<String> lines() {
      long now = System.currentTimeMillis();
      if (now - at < 500L) return cache;
      at = now;
      List<String> out = new ArrayList<>();
      try {
         Minecraft mc = Minecraft.getInstance();
         if (mc.getConnection() != null) {
            for (PlayerInfo info : infos()) {
               Component name = info.getTabListDisplayName();
               if (name != null) out.add(ItemData.formatted(name));
            }
         }
      } catch (Throwable ignored) {
      }
      cache = out;
      return out;
   }

   /**
    * A Hypixel tab widget: the header line whose plain text starts with {@code header} (like "Composter:"), plus the
    * indented lines under it. Empty when the widget isn't shown.
    */
   public static List<String> widget(String header) {
      List<String> all = lines();
      List<String> out = new ArrayList<>();
      for (int i = 0; i < all.size(); i++) {
         String plain = Skyblock.strip(all.get(i));
         if (!plain.trim().startsWith(header)) continue;
         out.add(all.get(i).trim());
         for (int j = i + 1; j < all.size(); j++) {
            String p = Skyblock.strip(all.get(j));
            if (p.isBlank() || !p.startsWith(" ")) break;
            out.add(all.get(j).trim());
         }
         break;
      }
      return out;
   }

   /** First plain tab line containing text, or null. */
   public static String find(String text) {
      for (String l : lines()) {
         String p = Skyblock.strip(l);
         if (p.contains(text)) return p.trim();
      }
      return null;
   }
}
