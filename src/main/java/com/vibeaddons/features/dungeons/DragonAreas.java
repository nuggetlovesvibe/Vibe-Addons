package com.vibeaddons.features.dungeons;

import com.vibeaddons.features.dungeons.F7Helpers.Drag;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

/** Which M7 dragons are up, from the moment they start spawning until they die. Client thread only. */
final class DragonAreas {
   /** How long after its spawn time a dragon may still show up (lag) before it's forgotten. */
   private static final long LATE_MS = 3000L;
   /** Dragons about to spawn -> time (ms) they should. */
   private final Map<Drag, Long> due = new EnumMap<>(Drag.class);
   /** dragon -> its entity id, kept while it's out of sight so its area comes back with it. */
   private final Map<Drag, Integer> ids = new EnumMap<>(Drag.class);
   /** Every dragon entity seen so far: only a new one can be the one that was about to spawn. */
   private final Set<Integer> seen = new HashSet<>();
   private final Set<Drag> active = EnumSet.noneOf(Drag.class);

   void spawning(Drag d, long at) {
      if (this.active.add(d)) this.due.put(d, at);
   }

   /** @param alive id and position of every living dragon the client knows */
   void update(Map<Integer, Vec3> alive, long now) {
      for (Map.Entry<Integer, Vec3> e : alive.entrySet()) {
         if (!this.seen.add(e.getKey())) continue;
         Vec3 p = e.getValue();
         for (Drag d : Drag.values()) {
            if (this.due.containsKey(d) && p.x >= d.area.minX && p.x <= d.area.maxX && p.z >= d.area.minZ && p.z <= d.area.maxZ) {
               this.due.remove(d);
               this.ids.put(d, e.getKey());
            }
         }
      }
      this.due.values().removeIf(at -> now > at + LATE_MS);
      this.active.clear();
      this.active.addAll(this.due.keySet());
      this.ids.forEach((d, id) -> {
         if (alive.containsKey(id)) this.active.add(d);
      });
   }

   Set<Drag> active() {
      return this.active;
   }

   /** The dragon still to appear that comes first in the priority ("ROBPG"), or null. */
   Drag next(String priority) {
      Drag best = null;
      int bestRank = Integer.MAX_VALUE;
      for (Drag d : this.due.keySet()) {
         int r = priority.indexOf(d.letter);
         if (r < 0) r = 50;
         if (r < bestRank) {
            bestRank = r;
            best = d;
         }
      }
      return best;
   }

   void clear() {
      this.due.clear();
      this.ids.clear();
      this.seen.clear();
      this.active.clear();
   }
}
