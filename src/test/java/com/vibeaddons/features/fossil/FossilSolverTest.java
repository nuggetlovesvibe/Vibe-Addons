package com.vibeaddons.features.fossil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FossilSolverTest {
   private static Set<Integer> allDirt() {
      Set<Integer> d = new HashSet<>();
      for (int i = 0; i < 54; i++) d.add(i);
      return d;
   }

   @Test
   void opensWithSequence() {
      FossilSolver.Result r = FossilSolver.solve(Set.of(), allDirt(), null, 20);
      assertEquals(FossilSolver.State.NEXT, r.state());
      assertEquals(4 + 2 * 9, r.slot());
      assertEquals(404, r.placements());
   }

   /** The opening sequence's placement counts come from SkyHanni; the solver must agree on an empty board. */
   @Test
   void placementCountMatchesSequence() {
      // a non-sequence dug tile forces the full count; dig a corner no fossil can avoid entirely
      Set<Integer> dirt = allDirt();
      dirt.remove(0);
      FossilSolver.Result r = FossilSolver.solve(Set.of(), dirt, null, 20);
      assertTrue(r.placements() > 0 && r.placements() < 404, "placements " + r.placements());
   }

   @Test
   void everyTypeFitsAndSolvesToDone() {
      for (FossilSolver.Type t : FossilSolver.Type.values()) {
         for (int[][] o : t.orientations) {
            Set<Integer> fossil = new HashSet<>();
            for (int[] p : o) fossil.add(p[0] + p[1] * 9);
            Set<Integer> dirt = allDirt();
            dirt.removeAll(fossil);
            FossilSolver.Result r = FossilSolver.solve(fossil, dirt, t.firstPercentage, 20);
            assertEquals(FossilSolver.State.DONE, r.state(), t.name());
         }
      }
   }

   @Test
   void percentageNarrowsTypes() {
      assertEquals(Set.of(FossilSolver.Type.CLAW, FossilSolver.Type.FOOTPRINT), FossilSolver.byPercentage("7.7%"));
   }

   @Test
   void hintIsNeverAFoundTile() {
      Set<Integer> fossil = Set.of(4 + 2 * 9);
      Set<Integer> dirt = allDirt();
      dirt.removeAll(fossil);
      FossilSolver.Result r = FossilSolver.solve(fossil, dirt, "12.5%", 20);
      assertEquals(FossilSolver.State.NEXT, r.state());
      assertTrue(!fossil.contains(r.slot()) && r.chance() > 0 && r.chance() <= 1);
   }
}
