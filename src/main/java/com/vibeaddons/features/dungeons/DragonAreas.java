package com.vibeaddons.features.dungeons;

import com.vibeaddons.features.dungeons.F7Helpers.Drag;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

/** Which M7 dragons are up, from the moment they start spawning until they die. Client thread only. */
final class DragonAreas {
   /** How long after its spawn time a dragon may still show up (lag) before it's forgotten. */
   private static final long LATE_MS = 5000L;
   /** dragon -> time (ms) it spawns. Present while its area matters. */
   private final Map<Drag, Long> due = new EnumMap<>(Drag.class);
   /** dragon -> its entity id, once it is in the world. */
   private final Map<Drag, Integer> ids = new EnumMap<>(Drag.class);

   void spawning(Drag d, long at) {
      this.due.putIfAbsent(d, at);
   }

   /** @param alive id and position of every living dragon in the world */
   void update(Map<Integer, Vec3> alive, long now) {
      Map<Integer, Vec3> fresh = new HashMap<>(alive);
      fresh.keySet().removeAll(this.ids.values());
      this.due.entrySet().removeIf(e -> {
         Drag d = e.getKey();
         Integer id = this.ids.get(d);
         if (id == null) {
            for (Map.Entry<Integer, Vec3> f : fresh.entrySet()) {
               Vec3 p = f.getValue();
               if (p.x >= d.area.minX && p.x <= d.area.maxX && p.z >= d.area.minZ && p.z <= d.area.maxZ) id = f.getKey();
            }
            if (id == null) return now > e.getValue() + LATE_MS;
            this.ids.put(d, id);
            return false;
         }
         if (alive.containsKey(id)) return false;
         this.ids.remove(d);
         return true;
      });
   }

   Set<Drag> active() {
      return this.due.keySet();
   }

   /** The dragon still to spawn that comes first in the priority ("ROBPG"), or null. */
   Drag next(String priority, long now) {
      Drag best = null;
      int bestRank = Integer.MAX_VALUE;
      for (Map.Entry<Drag, Long> e : this.due.entrySet()) {
         if (e.getValue() <= now || this.ids.containsKey(e.getKey())) continue;
         int r = priority.indexOf(e.getKey().letter);
         if (r < 0) r = 50;
         if (r < bestRank) {
            bestRank = r;
            best = e.getKey();
         }
      }
      return best;
   }

   void clear() {
      this.due.clear();
      this.ids.clear();
   }
}
