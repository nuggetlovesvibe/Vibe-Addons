package com.vibeaddons.features.crystalhollows;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Skyblock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Crystal Hollows waypoints: remembers the special locations you find (from the "You have found ..." chat line and
 * your position), and marks them so you can get back. Also accepts "x, y, z name" sent in chat.
 */
public final class CrystalWaypoints extends Feature {
   public static final CrystalWaypoints INSTANCE = new CrystalWaypoints();
   private static final Pattern FOUND = Pattern.compile("You have (?:found|entered) (?:the )?(.+?)[.!]");
   private static final Pattern COORD = Pattern.compile("(-?\\d{1,4})[,\\s]+(-?\\d{1,3})[,\\s]+(-?\\d{1,4})\\s*(.*)");
   private static final Map<String, Integer> CORE = new LinkedHashMap<>();

   static {
      CORE.put("Jungle Temple", 0xFF55FF55);
      CORE.put("Mines of Divan", 0xFF55FFFF);
      CORE.put("Goblin Queen's Den", 0xFFFFAA00);
      CORE.put("Lost Precursor City", 0xFFFFFF55);
      CORE.put("Khazad-dûm", 0xFFFF5555);
      CORE.put("Fairy Grotto", 0xFFFF77FF);
      CORE.put("Dragon's Lair", 0xFFAA00AA);
      CORE.put("Precursor Remnants", 0xFFFFFFFF);
   }

   private final Map<String, Vec3> found = new LinkedHashMap<>();

   Map<String, Vec3> found() {
      return this.found;
   }

   private CrystalWaypoints() {
      super("crystalwaypoints", "Crystal Hollows Waypoints", "Remembers and marks the special locations you find in the Crystal Hollows", Category.MINING, false);
   }

   @Override
   public String icon() {
      return "✧";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public void init() {
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) this.onChat(Skyblock.strip(message.getString()).trim());
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || this.found.isEmpty()) return;
         try {
            synchronized (this.found) {
               for (Map.Entry<String, Vec3> e : this.found.entrySet()) {
                  int col = CORE.getOrDefault(e.getKey(), 0xFF55FFFF);
                  Vec3 p = e.getValue();
                  AABB box = new AABB(p.x - 0.5, p.y - 0.5, p.z - 0.5, p.x + 0.5, p.y + 0.5, p.z + 0.5);
                  WorldBoxes.filled(ctx, box, 0x40000000 | (col & 0xFFFFFF), true);
                  WorldBoxes.outline(ctx, box, col, 2.0F, true);
                  WorldBoxes.text(ctx, p.add(0, 1.2, 0), "§f" + e.getKey(), 1.0F, true);
               }
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private void onChat(String s) {
      if (!Skyblock.area().contains("Crystal Hollows")) return;
      Matcher f = FOUND.matcher(s);
      if (f.find()) {
         String name = f.group(1).trim();
         for (String key : CORE.keySet()) {
            if (name.equalsIgnoreCase(key) || name.contains(key)) {
               var p = net.minecraft.client.Minecraft.getInstance().player;
               if (p != null) {
                  synchronized (this.found) {
                     this.found.put(key, p.position());
                  }
                  Chat.mod("§bMarked §f" + key + " §bhere.");
               }
               return;
            }
         }
      }
      Matcher c = COORD.matcher(s);
      if (c.matches() && !c.group(4).isBlank()) {
         String name = c.group(4).trim();
         synchronized (this.found) {
            this.found.put(name, new Vec3(Integer.parseInt(c.group(1)), Integer.parseInt(c.group(2)), Integer.parseInt(c.group(3))));
         }
         Chat.mod("§bWaypoint §f" + name + " §badded.");
      }
   }
}
