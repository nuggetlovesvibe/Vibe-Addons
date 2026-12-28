package com.vibeaddons.features.dungeons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Water Board plan and progress: which lever to flick, and when. The solutions are one flow: the water goes on once and
 * stays on. They are Odin's optimised solutions (https://github.com/odtheking/Odin, BSD-3-Clause, see
 * qmap/LICENSE-Odin-BSD-3.txt).
 */
final class WaterBoard {
   enum Lever {
      QUARTZ("quartz_block"), GOLD("gold_block"), COAL("coal_block"), DIAMOND("diamond_block"), EMERALD("emerald_block"),
      CLAY("hardened_clay"), WATER("water");

      final String key;

      Lever(String key) {
         this.key = key;
      }

      String nice() {
         return this == WATER ? "Water" : this.name().charAt(0) + this.name().substring(1).toLowerCase(Locale.ROOT);
      }
   }

   /** Time in seconds after the water went on; 0 is before it. undo: a wrong flick to take back right away. */
   record Step(Lever lever, double time, boolean undo) {
   }

   private static JsonObject table;

   private final Map<Lever, List<Step>> left = new EnumMap<>(Lever.class);
   /** Levers standing the other way round than when the room was fresh. */
   private final Set<Lever> flipped = EnumSet.noneOf(Lever.class);
   private boolean planned;
   private boolean started;

   private static synchronized JsonObject table() {
      if (table == null) {
         try (InputStream in = WaterBoard.class.getResourceAsStream("/assets/vibeaddons/water_one_flow.json")) {
            table = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         } catch (Exception e) {
            throw new IllegalStateException("water solutions missing", e);
         }
      }
      return table;
   }

   boolean planned() {
      return this.planned;
   }

   boolean started() {
      return this.started;
   }

   void clear() {
      this.flipped.clear();
      this.drop();
   }

   /** Forgets the plan, but not how the levers stand. */
   void drop() {
      this.left.clear();
      this.planned = false;
      this.started = false;
   }

   /** Plans a flow from the start. Levers left the wrong way round by an earlier try are put back first. */
   boolean plan(int pattern, String gates) {
      this.drop();
      JsonObject byGates = table().getAsJsonObject(String.valueOf(pattern));
      JsonElement solution = byGates == null ? null : byGates.get(gates);
      if (solution == null) {
         return false;
      }
      for (Lever l : Lever.values()) {
         List<Step> steps = new ArrayList<>();
         JsonElement times = solution.getAsJsonObject().get(l.key);
         if (times != null) {
            for (JsonElement t : times.getAsJsonArray()) {
               steps.add(new Step(l, t.getAsDouble(), false));
            }
         }
         if (l != Lever.WATER && this.flipped.contains(l)) {
            if (!steps.isEmpty() && steps.getFirst().time() == 0) {
               steps.removeFirst();
            } else {
               steps.addFirst(new Step(l, 0, false));
            }
         }
         this.left.put(l, steps);
      }
      this.planned = true;
      return true;
   }

   /** A gate lever was flicked, by anyone. */
   void flick(Lever l) {
      if (!this.flipped.remove(l)) {
         this.flipped.add(l);
      }
      if (!this.planned) {
         return;
      }
      List<Step> steps = this.left.get(l);
      // Before the water is on only the flicks due before it count: anything else has to be taken back.
      boolean wanted = !steps.isEmpty() && (this.started || steps.getFirst().time() == 0);
      if (wanted) {
         steps.removeFirst();
      } else {
         steps.addFirst(new Step(l, 0, true));
      }
   }

   void waterOn() {
      if (this.planned && !this.started) {
         this.started = true;
         this.left.get(Lever.WATER).clear();
      }
   }

   /** What is left, soonest first. The water comes after every flick due before it. */
   List<Step> order() {
      List<Step> out = new ArrayList<>();
      for (List<Step> s : this.left.values()) {
         out.addAll(s);
      }
      out.sort(Comparator.comparingDouble((Step s) -> s.undo() ? -1 : s.lever() == Lever.WATER ? 0.001 : s.time()));
      return out;
   }
}
