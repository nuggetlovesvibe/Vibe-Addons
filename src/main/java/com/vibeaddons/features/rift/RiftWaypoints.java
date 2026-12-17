package com.vibeaddons.features.rift;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.tunnelmaps.Area;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Rift waypoints from position data in SkyHanni-REPO (MIT, see licenses/LICENSE-SkyHanni-REPO-MIT.txt):
 * Enigma Souls, Blood Effigies, and the Mirrorverse lava maze and upside-down parkour routes.
 */
public final class RiftWaypoints {
   record Spot(String name, Vec3 pos) {
   }

   private RiftWaypoints() {
   }

   static JsonObject load(String file) {
      try (InputStream in = RiftWaypoints.class.getResourceAsStream("/assets/vibeaddons/rift/" + file)) {
         return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
      } catch (Throwable t) {
         return new JsonObject();
      }
   }

   static Vec3 pos(String s) {
      String[] p = s.split(":");
      return new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
   }

   static List<Vec3> list(String file) {
      List<Vec3> out = new ArrayList<>();
      JsonObject o = load(file);
      if (o.has("locations")) for (JsonElement e : o.getAsJsonArray("locations")) out.add(pos(e.getAsString()));
      return out;
   }

   static AABB block(Vec3 p) {
      return new AABB(p.x, p.y, p.z, p.x + 1, p.y + 1, p.z + 1);
   }

   /** Enigma Souls: all 52 souls with names; the one you're next to is hidden once you collect it. */
   public static final class Souls extends Feature {
      public static final Souls INSTANCE = new Souls();
      private final List<Spot> spots = new ArrayList<>();
      private final java.util.Set<Vec3> found = new java.util.HashSet<>();

      private Souls() {
         super("enigmasouls", "Enigma Soul Waypoints", "Shows every Enigma Soul in the Rift; ones you collect this session disappear", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "✪";
      }

      @Override
      public void init() {
         JsonObject o = load("EnigmaSouls.json");
         if (o.has("areas")) for (Map.Entry<String, JsonElement> a : o.getAsJsonObject("areas").entrySet())
            for (JsonElement e : a.getValue().getAsJsonArray()) {
               JsonObject s = e.getAsJsonObject();
               this.spots.add(new Spot(s.get("name").getAsString(), pos(s.get("position").getAsString())));
            }
         ChatBus.listen((msg, overlay) -> {
            if (overlay || !this.isEnabled()) return;
            String t = Skyblock.strip(msg.getString());
            if (!t.contains("Enigma Soul")) return;
            var mc = Minecraft.getInstance();
            if (mc.player == null) return;
            Spot best = null;
            for (Spot s : this.spots) if (best == null || s.pos.distanceToSqr(mc.player.position()) < best.pos.distanceToSqr(mc.player.position())) best = s;
            if (best != null && best.pos.distanceToSqr(mc.player.position()) < 100) this.found.add(best.pos);
         });
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || !Rift.inRift()) return;
            try {
               for (Spot s : this.spots) {
                  if (this.found.contains(s.pos)) continue;
                  WorldBoxes.outline(ctx, block(s.pos), 0xFFAA55FF, 2.0F, true);
                  int d = (int) Math.sqrt(s.pos.distanceToSqr(mc.player.position()));
                  WorldBoxes.text(ctx, s.pos.add(0.5, 1.6, 0.5), "§5" + s.name + " §7" + d + "m", 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Effigy Waypoints: the six Blood Effigies, red when up, grey when down (read from the sidebar). */
   public static final class Effigies extends Feature {
      public static final Effigies INSTANCE = new Effigies();
      private List<Vec3> spots = List.of();

      private Effigies() {
         super("effigywaypoints", "Effigy Waypoints", "Marks the six Blood Effigies in Stillgore Château: red = up, grey = down", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "⧯";
      }

      @Override
      public void init() {
         this.spots = list("RiftEffigies.json");
         Rift.startReader();
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || !Rift.inRift()) return;
            try {
               String e = Rift.effigies;
               List<Boolean> up = new ArrayList<>();
               for (int i = 0; i + 2 < e.length(); i++) if (e.charAt(i) == '§' && e.charAt(i + 2) == '⧯') up.add(e.charAt(i + 1) == 'c');
               for (int i = 0; i < this.spots.size(); i++) {
                  boolean isUp = i < up.size() ? up.get(i) : true;
                  Vec3 p = this.spots.get(i);
                  WorldBoxes.outline(ctx, block(p), isUp ? 0xFFFF3333 : 0xFF888888, 2.0F, true);
                  WorldBoxes.text(ctx, p.add(0.5, 1.6, 0.5), (isUp ? "§cEffigy " : "§7Effigy ") + (i + 1), 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Mirrorverse Parkour: shows the safe path for the lava maze and the upside-down parkour, a few steps ahead. */
   public static final class Parkour extends Feature {
      public static final Parkour INSTANCE = new Parkour();
      private List<Vec3> lava = List.of(), upside = List.of();

      private Parkour() {
         super("mirrorverseparkour", "Mirrorverse Parkour", "Shows the path for the Mirrorverse lava maze and upside-down parkour", Category.RIFT, false);
      }

      @Override
      public String icon() {
         return "➹";
      }

      private static void draw(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext ctx, List<Vec3> route, Vec3 me) {
         if (route.isEmpty() || route.get(0).distanceToSqr(me) > 60 * 60 && route.get(route.size() - 1).distanceToSqr(me) > 60 * 60) return;
         int near = 0;
         for (int i = 1; i < route.size(); i++) if (route.get(i).distanceToSqr(me) < route.get(near).distanceToSqr(me)) near = i;
         int end = Math.min(route.size(), near + 8);
         for (int i = Math.max(0, near - 1); i < end; i++) {
            Vec3 p = route.get(i);
            int col = i == near + 1 ? 0xFF55FF55 : 0xFFFFFF55;
            WorldBoxes.outline(ctx, block(p), col, 2.0F, true);
            if (i + 1 < end) WorldBoxes.line(ctx, p.add(0.5, 1, 0.5), route.get(i + 1).add(0.5, 1, 0.5), 0xFF55FF55, 2.0F, true);
         }
      }

      @Override
      public void init() {
         this.lava = list("RiftLavaMazeParkour.json");
         this.upside = list("RiftUpsideDownParkour.json");
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (!this.isEnabled() || mc.player == null || !Rift.inRift()) return;
            try {
               draw(ctx, this.lava, mc.player.position());
               draw(ctx, this.upside, mc.player.position());
            } catch (Throwable ignored) {
            }
         });
      }
   }
}
