package com.vibeaddons.features.dungeons;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vibeaddons.features.dungeons.WaterBoard.Lever;
import com.vibeaddons.features.dungeons.WaterBoard.Step;
import java.util.List;
import org.junit.jupiter.api.Test;

class WaterBoardTest {
   private static final String[] GATES = {"012", "013", "014", "023", "024", "034", "123", "124", "134", "234"};

   /** Follows the plan to the end. */
   private static void play(WaterBoard b) {
      List<Step> order;
      while (!(order = b.order()).isEmpty()) {
         Lever l = order.getFirst().lever();
         if (l == Lever.WATER) {
            b.waterOn();
         } else {
            b.flick(l);
         }
      }
   }

   @Test
   void everyBoardIsOneFlow() {
      for (int p = 0; p < 4; p++) {
         for (String g : GATES) {
            WaterBoard b = new WaterBoard();
            assertTrue(b.plan(p, g), p + " " + g);
            assertEquals(1, b.order().stream().filter(s -> s.lever() == Lever.WATER).count(), p + " " + g);
            play(b);
            assertTrue(b.started());
         }
      }
   }

   @Test
   void unknownGatesHaveNoPlan() {
      WaterBoard b = new WaterBoard();
      assertFalse(b.plan(0, "01"));
      assertFalse(b.planned());
   }

   @Test
   void wrongFlickIsUndoneAndPlanUnchanged() {
      for (Lever l : Lever.values()) {
         if (l == Lever.WATER) {
            continue;
         }
         WaterBoard b = new WaterBoard();
         b.plan(0, "124");
         List<Step> before = b.order();
         boolean due = before.stream().anyMatch(s -> s.lever() == l && s.time() == 0);
         b.flick(l);
         assertEquals(!due, b.order().getFirst().undo());
         if (!due) {
            b.flick(l);
            assertEquals(before, b.order());
         }
      }
   }

   @Test
   void replanPutsLeversBack() {
      WaterBoard fresh = new WaterBoard();
      fresh.plan(1, "012");
      for (int flicks = 0; flicks < 8; flicks++) {
         WaterBoard b = new WaterBoard();
         b.plan(1, "012");
         boolean[] flipped = new boolean[Lever.values().length];
         for (int i = 0; i < flicks && !b.order().isEmpty(); i++) {
            Lever l = b.order().getFirst().lever();
            if (l == Lever.WATER) {
               b.waterOn();
            } else {
               b.flick(l);
               flipped[l.ordinal()] ^= true;
            }
         }
         b.plan(1, "012");
         for (Lever l : Lever.values()) {
            long want = fresh.order().stream().filter(s -> s.lever() == l).count() + (flipped[l.ordinal()] ? 1 : 0);
            long now = b.order().stream().filter(s -> s.lever() == l).count();
            assertEquals(want % 2, now % 2, flicks + " " + l);
         }
      }
   }
}
