package com.vibeaddons.features.customnames;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;

/** Swaps usernames for custom names in any rendered text, and the Hypixel rank in front of them for custom prefixes. */
public final class NameReplacer {
   private static final Object SAME = new Object();
   private static final Map<Object, Object> CACHE = new WeakHashMap<>();
   private static volatile Map<String, CustomNames.Entry> names = Map.of();
   /** A Hypixel rank right before a name, e.g. "[MVP+] ". Starts with a letter so SkyBlock levels ("[312] ") don't count. */
   private static final Pattern RANK = Pattern.compile("\\[[A-Z][A-Z+]*\\] $");
   /** Spots where a name without a rank would have one: line start, after a level "[312] ", "Party > ", "From ", "To ". */
   private static final Pattern RANK_SLOT = Pattern.compile("(?:^\\s*|\\] |> |^(?:From|To) )$");
   private static volatile Pattern pattern;
   /**
    * Hashes of the usernames for {@link NameScan}, and text already found to hold none of them. The array is a plain
    * identity table without a lock: a lost or overwritten entry only means that text is scanned again.
    */
   private record Known(it.unimi.dsi.fastutil.ints.IntSet hashes, FormattedCharSequence[] clean) {
   }

   /** Replaced as a whole when the names change. Null to search every text with the pattern. */
   private static volatile Known known;

   private NameReplacer() {
   }

   /** Installs a new lowercase-username to name map. */
   static void setNames(Map<String, CustomNames.Entry> map) {
      Pattern p = null;
      if (!map.isEmpty()) {
         StringBuilder sb = new StringBuilder("(?<![A-Za-z0-9_])(?:");
         map.keySet().stream().sorted((a, b) -> b.length() - a.length()).forEach(k -> sb.append(Pattern.quote(k)).append('|'));
         sb.setLength(sb.length() - 1);
         sb.append(")(?![A-Za-z0-9_])");
         p = Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE);
      }
      synchronized (CACHE) {
         names = map;
         var hashes = NameScan.hashes(map.keySet());
         known = hashes == null ? null : new Known(hashes, new FormattedCharSequence[2048]);
         pattern = p;
         CACHE.clear();
      }
   }

   private static boolean active() {
      return pattern != null && CustomNames.INSTANCE.isEnabled();
   }

   public static FormattedCharSequence replace(FormattedCharSequence seq) {
      if (seq == null || !active()) {
         return seq;
      }
      // Nearly all text has no username in it: that is settled here, without a lock or any copying.
      Known k0 = known;
      if (k0 != null) {
         int slot = System.identityHashCode(seq) & k0.clean.length - 1;
         if (k0.clean[slot] == seq) {
            return seq;
         }
         NameScan scan = new NameScan(k0.hashes);
         seq.accept(scan);
         if (!scan.found()) {
            k0.clean[slot] = seq;
            return seq;
         }
      }
      Object hit;
      synchronized (CACHE) {
         hit = CACHE.get(seq);
      }
      if (hit != null) {
         return hit == SAME ? seq : (FormattedCharSequence)hit;
      }
      StringBuilder plain = new StringBuilder();
      seq.accept((idx, style, cp) -> {
         appendKey(plain, cp);
         return true;
      });
      if (!mayMatch(plain)) {
         store(seq, seq);
         return seq;
      }
      List<Integer> cps = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      seq.accept((idx, style, cp) -> {
         cps.add(cp);
         styles.add(style);
         return true;
      });
      FormattedCharSequence result = seq;
      if (rewrite(cps, styles)) {
         int[] outCp = cps.stream().mapToInt(Integer::intValue).toArray();
         Style[] outSt = styles.toArray(new Style[0]);
         result = sink -> {
            for (int k = 0; k < outCp.length; k++) {
               if (!sink.accept(k, outSt[k], outCp[k])) {
                  return false;
               }
            }
            return true;
         };
      }
      store(seq, result);
      return result;
   }

   public static Component replace(Component c) {
      if (c == null || !active()) {
         return c;
      }
      Known k0 = known;
      if (k0 != null) {
         NameScan scan = new NameScan(k0.hashes);
         StringDecomposer.iterateFormatted(c, Style.EMPTY, scan);
         if (!scan.found()) {
            return c;
         }
      }
      Object hit;
      synchronized (CACHE) {
         hit = CACHE.get(c);
      }
      if (hit != null) {
         return hit == SAME ? c : (Component)hit;
      }
      // Walk the text the way it is drawn: legacy "§" colour codes (Hypixel's team prefixes use them) become styles
      // instead of letters. Reading them as letters hid names ("§bName" has a letter right before the name) and
      // ranks ("[MVP§c+§b]"), so the width of a name tag was measured on different text than was drawn.
      StringBuilder plain = new StringBuilder();
      List<Integer> cps = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      StringDecomposer.iterateFormatted(c, Style.EMPTY, (idx, style, cp) -> {
         appendKey(plain, cp);
         cps.add(cp);
         styles.add(style);
         return true;
      });
      if (!mayMatch(plain)) {
         store(c, c);
         return c;
      }
      Component result = c;
      if (rewrite(cps, styles)) {
         MutableComponent out = Component.empty();
         StringBuilder run = new StringBuilder();
         Style runStyle = null;
         for (int k = 0; k < cps.size(); k++) {
            Style s = styles.get(k);
            if (runStyle != null && !s.equals(runStyle)) {
               out.append(Component.literal(run.toString()).setStyle(runStyle));
               run.setLength(0);
            }
            runStyle = s;
            run.appendCodePoint(cps.get(k));
         }
         if (runStyle != null) {
            out.append(Component.literal(run.toString()).setStyle(runStyle));
         }
         result = out;
      }
      store(c, result);
      return result;
   }

   private static void store(Object key, Object value) {
      synchronized (CACHE) {
         if (CACHE.size() > 4000) {
            CACHE.clear();
         }
         CACHE.put(key, value == key ? SAME : value);
      }
   }

   /** One char per code point, so match positions line up with code point indices. */
   private static void appendKey(StringBuilder sb, int cp) {
      sb.append(Character.isBmpCodePoint(cp) ? (char)cp : '\uffff');
   }

   /** False when {@link #rewrite} would find nothing to replace in this text. */
   private static boolean mayMatch(CharSequence text) {
      Pattern p = pattern;
      return p != null && text.length() > 0 && p.matcher(text).find();
   }

   /** Replaces every username in place. Returns false if nothing matched. */
   private static boolean rewrite(List<Integer> cps, List<Style> styles) {
      Pattern p = pattern;
      Map<String, CustomNames.Entry> map = names;
      CustomNamesConfig cfg = CustomNamesConfig.get();
      if (p == null || cps.isEmpty()) {
         return false;
      }
      StringBuilder sb = new StringBuilder(cps.size());
      for (int cp : cps) {
         appendKey(sb, cp);
      }
      Matcher m = p.matcher(sb);
      if (!m.find()) {
         return false;
      }
      List<Integer> newCps = new ArrayList<>(cps.size() + 16);
      List<Style> newStyles = new ArrayList<>(cps.size() + 16);
      int last = 0;
      do {
         CustomNames.Entry entry = map.get(m.group().toLowerCase());
         if (entry == null) {
            continue;
         }
         int start = m.start();
         int copyTo = start;
         boolean addRank = false;
         Style rankBase = styles.get(start);
         if (entry.rank() != null) {
            // Look just before the name (never back past the previous replacement).
            int from = Math.max(last, start - 24);
            String before = sb.substring(from, start);
            Matcher r = RANK.matcher(before);
            if (r.find()) {
               copyTo = from + r.start();
               rankBase = styles.get(copyTo);
               addRank = true;
            } else if (cfg.prefixWithoutRank && RANK_SLOT.matcher(sb.substring(last, start)).find()) {
               addRank = true;
            }
         }
         if (entry.name() == null && !addRank) {
            continue;
         }
         for (int k = last; k < copyTo; k++) {
            newCps.add(cps.get(k));
            newStyles.add(styles.get(k));
         }
         if (addRank) {
            for (NameFormat.Glyph g : entry.rank()) {
               newCps.add(g.codePoint());
               newStyles.add(g.apply(rankBase));
            }
            newCps.add((int)' ');
            newStyles.add(rankBase);
         }
         Style base = styles.get(start);
         if (entry.name() != null) {
            for (NameFormat.Glyph g : entry.name()) {
               newCps.add(g.codePoint());
               newStyles.add(g.apply(base));
            }
         } else {
            for (int k = start; k < m.end(); k++) {
               newCps.add(cps.get(k));
               newStyles.add(styles.get(k));
            }
         }
         last = m.end();
      } while (m.find());
      if (last == 0) {
         return false;
      }
      for (int k = last; k < cps.size(); k++) {
         newCps.add(cps.get(k));
         newStyles.add(styles.get(k));
      }
      cps.clear();
      cps.addAll(newCps);
      styles.clear();
      styles.addAll(newStyles);
      return true;
   }
}
