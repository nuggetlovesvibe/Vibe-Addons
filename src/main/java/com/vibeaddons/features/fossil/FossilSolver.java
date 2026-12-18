package com.vibeaddons.features.fossil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fossil Excavator solver: counts every placement of every fossil (with its allowed rotations / flips) that fits the
 * board as revealed so far, and picks the dirt tile covered by the most placements. Before anything is found it uses
 * a fixed opening sequence. Ported from SkyHanni's FossilSolver (LGPL-2.1, hannibal002 and contributors).
 * Pure logic, no Minecraft classes, so it can be unit tested.
 */
public final class FossilSolver {
   public static final int W = 9, H = 6;

   /** Rotations / flips, as in SkyHanni's FossilMutation. */
   enum Mutation {
      R0(0, false), R90(90, false), R180(180, false), R270(270, false),
      F0(0, true), F90(90, true), F180(180, true), F270(270, true);

      static final List<Mutation> ALL = List.of(values());
      static final List<Mutation> ROTATIONS = List.of(R0, R90, R180, R270);

      final int degree;
      final boolean flip;

      Mutation(int degree, boolean flip) {
         this.degree = degree;
         this.flip = flip;
      }

      int[][] apply(int[][] shape) {
         int[][] s = rotate(shape, this.degree);
         return this.flip ? flip(s) : s;
      }
   }

   public enum Type {
      TUSK("Tusk", "12.5%", Mutation.ALL, new int[][]{{0, 2}, {0, 3}, {0, 4}, {1, 1}, {2, 0}, {3, 1}, {3, 3}, {4, 2}}),
      WEBBED("Webbed", "10%", List.of(Mutation.R0, Mutation.F0),
         new int[][]{{0, 2}, {1, 1}, {2, 0}, {3, 0}, {3, 1}, {3, 2}, {3, 3}, {4, 0}, {5, 1}, {6, 2}}),
      CLUB("Club", "9.1%", List.of(Mutation.R0, Mutation.R180, Mutation.F0, Mutation.F180),
         new int[][]{{0, 2}, {0, 3}, {1, 2}, {1, 3}, {2, 1}, {3, 0}, {4, 0}, {5, 0}, {6, 0}, {6, 2}, {7, 1}}),
      SPINE("Spine", "8.3%", Mutation.ROTATIONS,
         new int[][]{{0, 2}, {1, 1}, {1, 2}, {2, 0}, {2, 1}, {2, 2}, {3, 0}, {3, 1}, {3, 2}, {4, 1}, {4, 2}, {5, 2}}),
      CLAW("Claw", "7.7%", Mutation.ALL,
         new int[][]{{0, 3}, {1, 2}, {1, 4}, {2, 1}, {2, 3}, {3, 1}, {3, 2}, {3, 4}, {4, 0}, {4, 1}, {4, 2}, {4, 3}, {5, 1}}),
      FOOTPRINT("Footprint", "7.7%", Mutation.ROTATIONS,
         new int[][]{{0, 2}, {1, 1}, {1, 2}, {1, 3}, {2, 1}, {2, 2}, {2, 3}, {3, 0}, {3, 2}, {3, 4}, {4, 0}, {4, 2}, {4, 4}}),
      HELIX("Helix", "7.1%", Mutation.ALL,
         new int[][]{{0, 0}, {0, 1}, {0, 2}, {0, 4}, {1, 0}, {1, 2}, {1, 4}, {2, 0}, {2, 4}, {3, 0}, {3, 1}, {3, 2}, {3, 3}, {3, 4}}),
      UGLY("Ugly", "6.2%", Mutation.ROTATIONS,
         new int[][]{{0, 1}, {1, 0}, {1, 1}, {1, 2}, {2, 0}, {2, 1}, {2, 2}, {2, 3}, {3, 0}, {3, 1}, {3, 2}, {3, 3}, {4, 0}, {4, 1}, {4, 2}, {5, 1}});

      public final String displayName;
      /** Excavation progress the first found tile shows (1 / tile count). */
      public final String firstPercentage;
      /** Every distinct orientation, each normalised to start at 0,0. */
      final List<int[][]> orientations = new ArrayList<>();

      Type(String displayName, String firstPercentage, List<Mutation> mutations, int[][] shape) {
         this.displayName = displayName;
         this.firstPercentage = firstPercentage;
         for (Mutation m : mutations) {
            this.orientations.add(m.apply(shape));
         }
      }
   }

   /** Opening clicks while nothing is found: slot, chance, placements left. Fewer than 18 charges. */
   private static final int[][] RISKY = {{4, 2, 515, 404}, {5, 3, 393, 196}, {3, 2, 513, 119}, {7, 2, 345, 58}, {1, 3, 342, 38}, {3, 4, 600, 25}, {5, 1, 800, 10}, {4, 3, 1000, 2}};
   /** 18+ charges: always solves in 18 clicks. */
   private static final int[][] SAFE = {{4, 2, 515, 404}, {5, 4, 413, 196}, {3, 3, 461, 115}, {5, 2, 387, 62}, {3, 1, 342, 38}, {7, 3, 480, 25}, {1, 2, 846, 13}, {3, 4, 1000, 2}};

   public enum State { NEXT, DONE, IMPOSSIBLE }

   /** slot = next tile to click (0..53), chance 0..1, placements = possible fossil placements left. */
   public record Result(State state, int slot, double chance, int placements, Set<Type> types) {
   }

   private FossilSolver() {
   }

   private static int[][] rotate(int[][] s, int degree) {
      int w = 0, h = 0;
      for (int[] t : s) {
         w = Math.max(w, t[0]);
         h = Math.max(h, t[1]);
      }
      int[][] out = new int[s.length][];
      for (int i = 0; i < s.length; i++) {
         int x = s[i][0], y = s[i][1];
         out[i] = switch (degree) {
            case 90 -> new int[]{y, w - x};
            case 180 -> new int[]{w - x, h - y};
            case 270 -> new int[]{h - y, x};
            default -> new int[]{x, y};
         };
      }
      return out;
   }

   private static int[][] flip(int[][] s) {
      int h = 0;
      for (int[] t : s) {
         h = Math.max(h, t[1]);
      }
      int[][] out = new int[s.length][];
      for (int i = 0; i < s.length; i++) {
         out[i] = new int[]{s[i][0], h - s[i][1]};
      }
      return out;
   }

   public static Set<Type> byPercentage(String pct) {
      Set<Type> out = new LinkedHashSet<>();
      for (Type t : Type.values()) {
         if (t.firstPercentage.equals(pct)) {
            out.add(t);
         }
      }
      return out;
   }

   /**
    * @param fossil slots (0..53) showing a found fossil piece
    * @param dirt slots still covered by dirt; every other slot was dug and is empty
    * @param percentage "Fossil Excavation Progress" from the first found tile, or null
    * @param maxCharges chisel charges at the start (picks the opening sequence)
    */
   public static Result solve(Set<Integer> fossil, Set<Integer> dirt, String percentage, int maxCharges) {
      boolean[] blocked = new boolean[W * H];
      List<Integer> dug = new ArrayList<>();
      for (int i = 0; i < W * H; i++) {
         if (!fossil.contains(i) && !dirt.contains(i)) {
            blocked[i] = true;
            dug.add(i);
         }
      }
      Set<Type> types = percentage == null ? new LinkedHashSet<>(List.of(Type.values())) : byPercentage(percentage);
      Set<Type> shownTypes = percentage == null ? Set.of() : types;

      int[][] seq = maxCharges < 18 ? RISKY : SAFE;
      if (fossil.isEmpty() && dug.stream().allMatch(i -> inSequence(seq, i))) {
         if (dug.size() >= seq.length) {
            return new Result(State.IMPOSSIBLE, -1, 0, 0, shownTypes);
         }
         int[] m = seq[dug.size()];
         return new Result(State.NEXT, m[0] + m[1] * W, m[2] / 1000.0, m[3], shownTypes);
      }

      Map<Integer, Integer> counts = new HashMap<>();
      int total = 0;
      for (Type t : types) {
         for (int[][] o : t.orientations) {
            for (int x = 0; x < W; x++) {
               for (int y = 0; y < H; y++) {
                  if (!fits(o, x, y, blocked, fossil)) {
                     continue;
                  }
                  total++;
                  for (int[] p : o) {
                     counts.merge(p[0] + x + (p[1] + y) * W, 1, Integer::sum);
                  }
               }
            }
         }
      }
      int best = -1, bestCount = 0;
      for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
         if (fossil.contains(e.getKey())) {
            continue;
         }
         if (e.getValue() > bestCount || e.getValue() == bestCount && e.getKey() < best) {
            best = e.getKey();
            bestCount = e.getValue();
         }
      }
      if (best < 0) {
         return new Result(fossil.isEmpty() ? State.IMPOSSIBLE : State.DONE, -1, 0, total, shownTypes);
      }
      return new Result(State.NEXT, best, bestCount / (double) total, total, shownTypes);
   }

   private static boolean inSequence(int[][] seq, int slot) {
      for (int[] m : seq) {
         if (m[0] + m[1] * W == slot) {
            return true;
         }
      }
      return false;
   }

   private static boolean fits(int[][] shape, int dx, int dy, boolean[] blocked, Set<Integer> fossil) {
      Set<Integer> covered = new HashSet<>();
      for (int[] p : shape) {
         int x = p[0] + dx, y = p[1] + dy;
         if (x >= W || y >= H || blocked[x + y * W]) {
            return false;
         }
         covered.add(x + y * W);
      }
      return covered.containsAll(fossil);
   }
}
