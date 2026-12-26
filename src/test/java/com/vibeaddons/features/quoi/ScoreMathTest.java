package com.vibeaddons.features.quoi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScoreMathTest {
   private static ScoreMath.Run run(int floor, boolean master, double pct, int found, int rooms, int cleared, boolean blood, boolean boss,
      int done, int failed, int deaths, int secs, int bonus) {
      return new ScoreMath.Run(floor, master, pct, found, rooms, cleared, blood, boss, 3, done, failed, deaths, true, secs, bonus);
   }

   @Test
   void readsSidebarLinesWithEmojiInside() {
      assertEquals(45, ScoreMath.cleared("Cleared: 4\uD83C\uDF205% (120)"));
      assertEquals(100, ScoreMath.cleared("Clea\uD83D\uDC7Dred: 100% (300)"));
      assertEquals(-1, ScoreMath.cleared("Keys: 1"));
      assertEquals(252, ScoreMath.elapsed("Time Elapsed: \uD83C\uDF2004m 12s"));
      assertEquals(612, ScoreMath.elapsed("Time Elap\uD83C\uDF20sed: 10m 1\uD83C\uDF202s"));
      assertEquals(3723, ScoreMath.elapsed("Time Elapsed: 1h 02m 03s"));
      assertEquals(9, ScoreMath.elapsed("Time Elapsed: 9s"));
      assertEquals(-1, ScoreMath.elapsed("Time Elapsed: "));
   }

   @Test
   void fullRunIs300PlusBonus() {
      assertEquals(300, ScoreMath.score(run(7, true, 100, 50, 36, 100, true, true, 3, 0, 0, 400, 0)).total());
      assertEquals(317, ScoreMath.score(run(7, true, 100, 50, 36, 100, true, true, 3, 0, 0, 400, 17)).total());
      // F6 needs 85% of the secrets for all 40 points.
      assertEquals(40, ScoreMath.score(run(6, false, 85, 50, 36, 100, true, true, 3, 0, 0, 400, 0)).secrets());
      assertEquals(20, ScoreMath.score(run(6, false, 42.5, 25, 36, 100, true, true, 3, 0, 0, 400, 0)).secrets());
   }

   @Test
   void bloodAndBossCountAheadAndPenaltiesApply() {
      // 34 of 36 rooms with only blood and boss left.
      ScoreCalculator.Score s = ScoreMath.score(run(7, false, 50, 25, 34, 94, false, false, 2, 0, 2, 400, 5));
      assertEquals(new ScoreCalculator.Score(20, 60, 87, 100, 5), s); // one puzzle left -10, two deaths -3
   }

   @Test
   void secretsFor300() {
      // M7, 50 secrets, full clear: every bonus point saves a point of secrets.
      assertEquals(30, ScoreMath.secretsFor300(run(7, true, 40, 20, 10, 28, false, false, 0, 0, 0, 200, 0)));
      assertEquals(12, ScoreMath.secretsFor300(run(7, true, 40, 20, 10, 28, false, false, 0, 0, 0, 200, 15)));
      assertEquals(-1, ScoreMath.secretsFor300(run(7, true, 40, 20, 10, 28, false, false, 0, 1, 0, 200, 5)));
      assertEquals(0, ScoreMath.secretsFor300(run(1, false, 40, 20, 10, 28, false, false, 0, 0, 0, 200, 0)));
   }
}
