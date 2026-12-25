package com.vibeaddons.features.customnames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import net.minecraft.util.StringDecomposer;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

class NameScanTest {
   private static final List<String> NAMES = List.of("nug", "some_player1", "a", "x_x");

   private static boolean scan(String text) {
      NameScan s = new NameScan(NameScan.hashes(NAMES));
      StringDecomposer.iterate(text, Style.EMPTY, s);
      return s.found();
   }

   @Test
   void findsWholeNamesOnly() {
      assertTrue(scan("[MVP+] Nug: hi"));
      assertTrue(scan("SOME_PLAYER1"));
      assertEquals(false, scan("nugget"));
      assertEquals(false, scan("_nug"));
      assertEquals(false, scan(""));
   }

   @Test
   void neverMissesWhatThePatternFinds() {
      Pattern p = Pattern.compile("(?<![A-Za-z0-9_])(?:some_player1|nug|x_x|a)(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE);
      String alphabet = "nugNUGax_X1 []:é✪\uD83D\uDE00";
      Random r = new Random(7);
      for (int i = 0; i < 50_000; i++) {
         StringBuilder b = new StringBuilder();
         for (int k = r.nextInt(12); k > 0; k--) {
            b.append(alphabet.charAt(r.nextInt(alphabet.length())));
         }
         String t = b.toString();
         if (p.matcher(t).find()) {
            assertTrue(scan(t), t);
         }
      }
   }

   @Test
   void unusualNamesFallBackToThePattern() {
      assertNull(NameScan.hashes(List.of("nug", "né")));
   }
}
