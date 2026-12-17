package com.vibeaddons.features.tunnelmaps;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class TunnelMaps {
   static final Pattern COLLECTOR = Pattern.compile("(?<what>\\w+(?: \\w+)?) Collector");
   static final Pattern GLACITE_REWARD = Pattern.compile("- [\\d,]+ Glacite Powder");
   static final Pattern INVALID_GOAL = Pattern.compile("Glacite|Scrap");
   static final Pattern COMPLETED = Pattern.compile("COMPLETED");
   static final Pattern OLD_GEM = Pattern.compile(".*(?:Ruby|Amethyst|Jade|Sapphire|Amber|Topaz).*");
   static final Pattern NEW_GEM = Pattern.compile(".*(?:Aquamarine|Onyx|Citrine|Peridot).*");
   static volatile Graph graph = new Graph();
   static Graph.Node campfire;
   static Map<String, List<Graph.Node>> possibleLocations = new LinkedHashMap<>();
   static Map<String, Graph.Node> fairySouls = new LinkedHashMap<>();
   static Map<String, List<Graph.Node>> gemstones = new LinkedHashMap<>();
   static Map<String, List<Graph.Node>> normalLocations = new LinkedHashMap<>();
   private static final Map<String, String> translateTable = new HashMap<>();
   static String active = "";
   static Graph.Node goal;
   static Graph.Node prevGoal;
   static boolean goalReached;
   static Graph.Node closestNode;
   static Graph.Path path;
   static final Map<Graph.Node, Long> cooldowns = new HashMap<>();
   static boolean isCommission;
   static long lastBaseCampWarp;
   static long nextSpotDelay;
   private static Vec3 lastPlayerPos;
   private static int nextGoalInTicks = -1;
   static Map<Integer, String> clickTranslate = new HashMap<>();

   private TunnelMaps() {
   }

   /** Loads the Glacite Tunnels map bundled in the jar. No downloads, no other mods. */
   public static void loadGraph() {
      try (InputStream in = TunnelMaps.class.getResourceAsStream("/assets/vibeaddons/tunnelmaps/GLACITE_TUNNELS.json")) {
         if (in != null) {
            setGraph(Graph.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
         }
      } catch (Exception var5) {
         TunnelMapsFeature.LOGGER.warn("Couldn't load bundled Glacite Tunnels map", var5);
      }

   }

   static void setGraph(Graph g) {
      graph = g;
      Map<String, List<Graph.Node>> byName = new LinkedHashMap<>();

      for (Graph.Node n : g.nodes) {
         if (n.name != null) {
            byName.computeIfAbsent(n.name, k -> new ArrayList<>()).add(n);
         }
      }

      possibleLocations = byName;
      Map<String, Graph.Node> fairy = new LinkedHashMap<>();
      Map<String, List<Graph.Node>> oldGem = new LinkedHashMap<>();
      Map<String, List<Graph.Node>> newGem = new LinkedHashMap<>();
      Map<String, List<Graph.Node>> other = new LinkedHashMap<>();
      byName.forEach((key, value) -> {
         if (key.contains("Campfire")) {
            campfire = value.get(0);
         } else if (key.contains("Fairy")) {
            fairy.put(key, value.get(0));
         } else if (NEW_GEM.matcher(key).matches()) {
            newGem.put(key, value);
         } else if (OLD_GEM.matcher(key).matches()) {
            oldGem.put(key, value);
         } else if (!Graph.clean(key).equals(key)) {
            other.put(key, value);
         }
      });
      fairySouls = fairy;
      Map<String, List<Graph.Node>> gems = new LinkedHashMap<>(newGem);
      gems.putAll(oldGem);
      gemstones = gems;
      normalLocations = other;
      translateTable.clear();
      if (goal != null && goal.name != null) {
         setActiveAndGoal(active);
      }

      closestNode = null;
   }

   public static boolean isEnabled() {
      return TunnelMapsFeature.INSTANCE.isEnabled() && Minecraft.getInstance().player != null && Area.inTunnels();
   }

   static Graph.Node getNext(String name) {
      Graph.Node fairy = fairySouls.get(name);
      if (fairy != null) {
         goalReached = false;
         return fairy;
      } else {
         Graph.Node closest = closestNode;
         List<Graph.Node> list = possibleLocations.get(name);
         if (closest != null && list != null && !list.isEmpty()) {
            long now = System.currentTimeMillis();
            Graph.Node best = null;
            double bestDist = Double.MAX_VALUE;

            for (Graph.Node n : list) {
               Long cd = cooldowns.get(n);
               if (cd == null || cd <= now) {
                  double d = Graph.shortestDistance(closest, n);
                  if (d < bestDist) {
                     bestDist = d;
                     best = n;
                  }
               }
            }

            if (best == null) {
               best = list.stream().min(Comparator.comparingLong(nx -> cooldowns.getOrDefault(nx, 0L))).orElse(list.get(0));
            }

            Long cd = cooldowns.get(best);
            if (cd == null || cd <= now) {
               cooldowns.put(best, now + 5000L);
            }

            goalReached = false;
            return best;
         } else {
            return null;
         }
      }
   }

   static boolean hasNext() {
      List<Graph.Node> list = possibleLocations.get(active);
      return list != null && list.size() > 1;
   }

   static void setGoal(Graph.Node g) {
      prevGoal = goal;
      goal = g;
   }

   static void setActiveAndGoal(String name) {
      active = name;
      setGoal(getNext(name));
   }

   static void guiSetActive(String name) {
      isCommission = false;
      if (closestNode == null && Minecraft.getInstance().player != null) {
         closestNode = graph.nearest(Minecraft.getInstance().player.position());
      }

      setActiveAndGoal(name);
   }

   static void campfireOverride() {
      goalReached = false;
      setGoal(campfire);
   }

   static void clearPath() {
      path = null;
      setGoal(null);
   }

   static void setNextGoal() {
      setGoal(getNext(active));
   }

   static void nextSpot() {
      long now = System.currentTimeMillis();
      if (now >= nextSpotDelay) {
         nextSpotDelay = now + 500L;
         setNextGoal();
      }
   }

   static void campfireKey() {
      long now = System.currentTimeMillis();
      if (now - lastBaseCampWarp >= 2000L) {
         lastBaseCampWarp = now;
         Minecraft mc = Minecraft.getInstance();
         if (TunnelMapsConfig.get().travelScroll && mc.getConnection() != null) {
            mc.getConnection().sendCommand("warp basecamp");
         } else {
            campfireOverride();
         }
      }
   }

   static String getGenericName(String input) {
      return translateTable.computeIfAbsent(input, k -> {
         for (String key : possibleLocations.keySet()) {
            if (Graph.clean(key).toUpperCase(Locale.ROOT).contains(k.toUpperCase(Locale.ROOT))) {
               return key;
            }
         }

         return "";
      });
   }

   static void onCommissionsOpened(Map<Integer, List<String>> slotLore) {
      clickTranslate = new HashMap<>();

      for (Entry<Integer, List<String>> e : slotLore.entrySet()) {
         List<String> lore = e.getValue();
         if (!lore.stream().noneMatch(lx -> GLACITE_REWARD.matcher(lx).find()) && !lore.stream().anyMatch(lx -> COMPLETED.matcher(lx).find())) {
            String type = null;

            for (String l : lore) {
               Matcher m = COLLECTOR.matcher(l);
               if (m.find()) {
                  type = m.group("what");
                  break;
               }
            }

            if (type != null && !INVALID_GOAL.matcher(type).find()) {
               String mapName = getGenericName(type);
               if (mapName.isEmpty()) {
                  TunnelMapsFeature.LOGGER.warn("Unknown collection commission '{}' (not in the map)", type);
               } else {
                  clickTranslate.put(e.getKey(), mapName);
               }
            }
         }
      }

      if (TunnelMapsConfig.get().autoCommission) {
         Optional<String> first = clickTranslate.entrySet().stream().min(Entry.comparingByKey()).map(Entry::getValue);
         if (first.isPresent()) {
            isCommission = true;
            ensureClosest();
            setActiveAndGoal(first.get());
         } else if (isCommission) {
            active = "";
            clearPath();
            isCommission = false;
         }
      }
   }

   static void onCommissionRightClick(int slot) {
      String name = clickTranslate.get(slot);
      if (name != null) {
         isCommission = true;
         ensureClosest();
         setActiveAndGoal(name);
      }
   }

   private static void ensureClosest() {
      if (closestNode == null && Minecraft.getInstance().player != null) {
         closestNode = graph.nearest(Minecraft.getInstance().player.position());
      }
   }

   public static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         Vec3 pos = mc.player.position();
         if (lastPlayerPos != null && pos.distanceToSqr(lastPlayerPos) > 400.0 && goal != null) {
            nextGoalInTicks = 1;
         }

         lastPlayerPos = pos;
         if (nextGoalInTicks >= 0 && nextGoalInTicks-- == 0) {
            setNextGoal();
         }

         if (!isEnabled()) {
            if (closestNode != null) {
               closestNode = null;
               clearPath();
               cooldowns.clear();
               goalReached = false;
            }
         } else if (!checkGoalReached()) {
            Graph.Node prevClosest = closestNode;
            closestNode = graph.nearest(eyeBlockPos(mc));
            Graph.Node closest = closestNode;
            Graph.Node g = goal;
            if (closest != null && g != null) {
               if (closest != prevClosest || g != prevGoal || path == null) {
                  prevGoal = g;
                  Graph.Path p = Graph.shortestPath(closest, g);
                  if (p == null) {
                     path = null;
                  } else {
                     List<Graph.Node> nodes = p.nodes();
                     Graph.Node first = nodes.isEmpty() ? null : nodes.get(0);
                     Graph.Node second = nodes.size() > 1 ? nodes.get(1) : null;
                     Vec3 player = mc.player.position();
                     double nodeDistance = first != null ? player.distanceTo(center(first)) : 0.0;
                     if (first != null && second != null) {
                        double direct = player.distanceTo(center(second));
                        double firstPath = first.neighbours.getOrDefault(second, 0.0);
                        if (direct < nodeDistance + firstPath) {
                           path = new Graph.Path(nodes.subList(1, nodes.size()), p.distance() - firstPath + direct);
                           return;
                        }
                     }

                     path = new Graph.Path(nodes, p.distance() + nodeDistance);
                  }
               }
            }
         }
      }
   }

   private static Vec3 eyeBlockPos(Minecraft mc) {
      Vec3 e = mc.player.getEyePosition();
      return new Vec3(Math.floor(e.x), Math.floor(e.y), Math.floor(e.z));
   }

   static Vec3 center(Graph.Node n) {
      return n.pos.add(0.5, 0.5, 0.5);
   }

   private static boolean checkGoalReached() {
      if (goalReached) {
         return true;
      } else {
         Graph.Node g = goal;
         if (g == null) {
            return false;
         } else {
            Minecraft mc = Minecraft.getInstance();
            double distSq = g.pos.distanceToSqr(mc.player.position());
            double limit = g == campfire ? 225.0 : 36.0;
            goalReached = distSq < limit;
            if (!goalReached) {
               return false;
            } else {
               if (g != campfire || campfire != null && active.equals(campfire.name)) {
                  cooldowns.put(g, System.currentTimeMillis() + 60000L);
                  clearPath();
               } else {
                  setNextGoal();
               }

               return true;
            }
         }
      }
   }

   static int pathColor() {
      TunnelMapsConfig c = TunnelMapsConfig.get();
      if (c.dynamicPathColor && goal != null) {
         char code = Graph.firstColorCode(goal.name);
         if (code != 0 && code != 'f') {
            return 0xFF000000 | colorOf(code);
         }
      }

      return c.pathColor;
   }

   static int colorOf(char code) {
      return switch (code) {
         case '0' -> 0;
         case '1' -> 170;
         case '2' -> 43520;
         case '3' -> 43690;
         case '4' -> 11141120;
         case '5' -> 11141290;
         case '6' -> 16755200;
         case '7' -> 11184810;
         case '8' -> 5592405;
         case '9' -> 5592575;
         default -> 16777215;
         case 'a' -> 5635925;
         case 'b' -> 5636095;
         case 'c' -> 16733525;
         case 'd' -> 16733695;
         case 'e' -> 16777045;
      };
   }

   static void message(String text) {
      if (Minecraft.getInstance().player != null) {
         com.vibeaddons.core.ui.HudMessage.show(com.vibeaddons.core.ui.Draw.title(text));
      }
   }
}
