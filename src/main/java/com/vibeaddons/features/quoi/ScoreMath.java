package com.vibeaddons.features.quoi;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The score formulas and sidebar parsing behind {@link ScoreCalculator}. No game classes in here, so it can be tested. */
final class ScoreMath {
   private static final double[] SECRET_RATIO = {0.3, 0.3, 0.4, 0.5, 0.6, 0.7, 0.85, 1.0};
   private static final Pattern CLEARED = Pattern.compile("cleared:(\\d+)%");
   private static final Pattern ELAPSED = Pattern.compile("elapsed:(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?");
   /** Keeps 0.85 / 0.85 * 40 and friends from flooring to one point less. */
   private static final double EPS = 1e-6;

   private ScoreMath() {
   }

   /** What the tab list, sidebar and chat say about the run. */
   record Run(int floor, boolean master, double secretsPct, int secretsFound, int rooms, int cleared, boolean bloodDone, boolean inBoss,
      int puzzles, int puzzlesDone, int puzzlesFailed, int deaths, boolean spiritPet, int seconds, int bonus) {
   }

   /** Hypixel puts an emoji somewhere inside every sidebar line, even in the middle of a number. */
   private static String squash(String line) {
      StringBuilder b = new StringBuilder(line.length());
      for (int i = 0; i < line.length(); i++) {
         char c = line.charAt(i);
         if (c < 128 && (Character.isLetterOrDigit(c) || c == ':' || c == '%' || c == '(')) {
            b.append(c);
         }
      }
      return b.toString().toLowerCase(Locale.ROOT);
   }

   /** Percent from "Cleared: 45% (120)", or -1 if this isn't that line. Takes a line without colour codes. */
   static int cleared(String line) {
      Matcher m = CLEARED.matcher(squash(line));
      return m.find() ? Integer.parseInt(m.group(1)) : -1;
   }

   /** Seconds from "Time Elapsed: 04m 12s", or -1 if this isn't that line. Takes a line without colour codes. */
   static int elapsed(String line) {
      Matcher m = ELAPSED.matcher(squash(line));
      if (!m.find() || m.group(1) == null && m.group(2) == null && m.group(3) == null) {
         return -1;
      }
      return num(m.group(1)) * 3600 + num(m.group(2)) * 60 + num(m.group(3));
   }

   private static int num(String s) {
      return s == null ? 0 : Integer.parseInt(s);
   }

   /** Share of the dungeon's secrets that gives the full 40 points. */
   static double secretsNeeded(int floor, boolean master) {
      return master ? 1.0 : SECRET_RATIO[Math.max(0, Math.min(7, floor))];
   }

   static int speed(int floor, boolean master, int secs) {
      int limit = master ? (floor == 6 ? 600 : floor == 7 ? 840 : 480) : (floor == 4 || floor == 6 ? 720 : floor == 7 ? 840 : 600);
      if (secs <= limit) {
         return 100;
      }
      double pct = (secs - limit) * 100.0 / limit;
      double cut = 0;
      double[][] steps = {{20, 2.0}, {20, 3.5}, {10, 4.0}, {10, 5.0}};
      for (double[] st : steps) {
         double part = Math.max(0, Math.min(st[0], pct));
         cut += part / st[1];
         pct -= part;
      }
      cut += Math.max(0, pct) / 6.0;
      return Math.max(0, (int)(100 - cut));
   }

   private static int skill(double ratio, int badPuzzles, Run r) {
      int deathPenalty = Math.max(0, r.deaths() * 2 - (r.spiritPet() ? 1 : 0));
      return Math.max(20, Math.min(100, 20 + (int)Math.floor(ratio * 80 + EPS) - Math.max(0, badPuzzles) * 10 - deathPenalty));
   }

   static ScoreCalculator.Score score(Run r) {
      int total = r.cleared() > 0 ? Math.max(r.rooms(), Math.round(r.rooms() * 100.0F / r.cleared())) : 36;
      // Blood and the boss room are counted ahead of time: every finished run has them.
      int completed = r.rooms() + (r.bloodDone() ? 0 : 1) + (r.inBoss() ? 0 : 1);
      double ratio = total > 0 ? Math.max(0, Math.min(1, completed / (double)total)) : 0;
      double need = secretsNeeded(r.floor(), r.master());
      int secrets = (int)Math.max(0, Math.min(40, Math.floor(r.secretsPct() / 100.0 / need * 40.0 + EPS)));
      return new ScoreCalculator.Score(secrets, (int)Math.floor(ratio * 60 + EPS), skill(ratio, r.puzzles() - r.puzzlesDone(), r),
         speed(r.floor(), r.master(), r.seconds()), r.bonus());
   }

   /**
    * Secrets still to find for 300 once the remaining rooms and puzzles are done, with the bonus points so far.
    * 0 when there are enough, -1 when secrets alone can't get there or the total isn't known yet.
    */
   static int secretsFor300(Run r) {
      if (r.secretsPct() <= 0 || r.secretsFound() <= 0) {
         return -1;
      }
      int points = 300 - (60 + skill(1.0, r.puzzlesFailed(), r) + speed(r.floor(), r.master(), r.seconds()) + r.bonus());
      if (points > 40) {
         return -1;
      }
      long totalSecrets = Math.round(r.secretsFound() * 100.0 / r.secretsPct());
      double wanted = Math.max(0, points) / 40.0 * totalSecrets * secretsNeeded(r.floor(), r.master());
      return Math.max(0, (int)Math.ceil(wanted - EPS) - r.secretsFound());
   }
}
