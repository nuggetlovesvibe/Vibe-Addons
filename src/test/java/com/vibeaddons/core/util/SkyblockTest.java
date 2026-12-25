package com.vibeaddons.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.vibeaddons.core.ConfigFolder;
import org.junit.jupiter.api.Test;

/** Small shared helpers that every chat, sidebar and config feature relies on. */
class SkyblockTest {
   @Test
   void stripRemovesFormattingCodes() {
      assertEquals("", Skyblock.strip(null));
      assertEquals("", Skyblock.strip(""));
      assertEquals("plain text", Skyblock.strip("plain text"));
      assertEquals("[MVP+] nug", Skyblock.strip("§b[MVP§c+§b] nug"));
      assertEquals("Purse: 1,234", Skyblock.strip("§fPurse: §61,234§r"));
      // A trailing lone § is kept (there is no code character after it), same as replaceAll("§.", "").
      assertEquals("end§", Skyblock.strip("end§"));
      assertEquals("ab", Skyblock.strip("a§§b"));
   }

   @Test
   void configProfileNamesCannotEscapeTheFolder() {
      assertEquals("my-profile_1", ConfigFolder.cleanName("  my-profile_1 "));
      assertEquals("___etc_passwd", ConfigFolder.cleanName("../etc/passwd"));
      assertEquals("a_b", ConfigFolder.cleanName("a b"));
      assertNull(ConfigFolder.cleanName("   "));
      assertNull(ConfigFolder.cleanName("x".repeat(33)));
      assertEquals("x".repeat(32), ConfigFolder.cleanName("x".repeat(32)));
   }

   @Test
   void stripMatchesTheRegex() {
      java.util.regex.Pattern codes = java.util.regex.Pattern.compile("§.");
      String alphabet = "§§§abc \n\r\u0085\u2028\uD83D\uDE00✪";
      java.util.Random r = new java.util.Random(3);
      for (int i = 0; i < 50_000; i++) {
         StringBuilder b = new StringBuilder();
         for (int k = r.nextInt(10); k > 0; k--) {
            b.append(alphabet.charAt(r.nextInt(alphabet.length())));
         }
         String t = b.toString();
         org.junit.jupiter.api.Assertions.assertEquals(codes.matcher(t).replaceAll(""), Skyblock.strip(t));
      }
   }
}
