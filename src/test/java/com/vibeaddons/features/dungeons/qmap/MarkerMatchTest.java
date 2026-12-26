package com.vibeaddons.features.dungeons.qmap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class MarkerMatchTest {
   private static final float[] A = {10, 10};
   private static final float[] B = {50, 10};
   private static final float[] C = {90, 90};
   private static final float[] D = {10, 90};

   private static float[][] at(float[]... p) {
      return p;
   }

   @Test
   void sameCountIsTabOrder() {
      // Positions don't matter: everyone can have leapt at once.
      assertArrayEquals(new int[]{0, 1, 2, 3}, MarkerMatch.inOrder(at(D, C, B, A), at(A, B, C, D)));
      assertArrayEquals(new int[]{0, 1}, MarkerMatch.inOrder(at(A, B), at(null, null)));
   }

   @Test
   void markerGoneBeforeTheTabListSaysDead() {
      assertArrayEquals(new int[]{0, -1, 1, 2}, MarkerMatch.inOrder(at(A, C, D), at(A, B, C, D)));
      assertArrayEquals(new int[]{-1, -1}, MarkerMatch.inOrder(at(), at(A, B)));
   }

   @Test
   void tabListSaysDeadBeforeTheMarkerGoes() {
      assertArrayEquals(new int[]{0, 2, 3}, MarkerMatch.inOrder(at(A, B, C, D), at(A, C, D)));
      assertArrayEquals(new int[]{}, MarkerMatch.inOrder(at(A), at()));
   }

   @Test
   void loadedTeammatesFixAWrongOrder() {
      assertArrayEquals(new int[]{2, 1, 0}, MarkerMatch.corrected(at(A, B, C), at(C, null, null), null));
      assertArrayEquals(new int[]{1, 2, 0}, MarkerMatch.corrected(at(A, B, C), at(B, C, null), null));
   }

   @Test
   void leavesTheOrderAloneWhenItHoldsOrNothingFits() {
      assertNull(MarkerMatch.corrected(at(A, B, C), at(A, null, C), null));
      assertNull(MarkerMatch.corrected(at(A, B), at(null, null), null));
      // Just leapt here, their marker hasn't caught up and no other marker is near.
      assertNull(MarkerMatch.corrected(at(A, B), at(C, null), null));
      // Leapt next to B: the only near marker is B's own.
      assertNull(MarkerMatch.corrected(at(A, B), at(B, B), null));
   }

   @Test
   void theTeammateYouLeftDoesNotComeAlong() {
      // You leapt from the first teammate to the second, the order is off by one, so the first got the second's marker.
      assertArrayEquals(new int[]{1, 0, 2}, MarkerMatch.corrected(at(B, A, C), at(null, B, null), B));
      // Nobody else can own that marker either: leave it.
      assertNull(MarkerMatch.corrected(at(B, A), at(null, null), B));
      // The right order is left alone after the leap.
      assertNull(MarkerMatch.corrected(at(A, B, C), at(null, B, null), B));
   }
}
