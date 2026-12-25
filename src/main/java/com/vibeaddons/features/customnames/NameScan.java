package com.vibeaddons.features.customnames;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;

/**
 * Quick check whether a text could hold one of the known usernames: hashes each word as it goes by and looks it up.
 * The cost doesn't grow with the number of names and nothing is copied. A hit may (very rarely) be a false alarm; a
 * miss is always right.
 */
final class NameScan implements FormattedCharSink {
   private final IntSet names;
   private int hash;
   private boolean inWord;
   private boolean hit;

   NameScan(IntSet names) {
      this.names = names;
   }

   /** Hashes of lowercase usernames, or null if one isn't a plain [a-z0-9_] name (then every text must be searched). */
   static IntSet hashes(Iterable<String> names) {
      IntSet out = new IntOpenHashSet();
      for (String n : names) {
         int h = 0;
         for (int i = 0; i < n.length(); i++) {
            int c = fold(n.charAt(i));
            if (c < 0) {
               return null;
            }
            h = h * 31 + c;
         }
         if (n.isEmpty()) {
            return null;
         }
         out.add(h);
      }
      return out;
   }

   /** Lowercase [a-z0-9_], or -1 for anything that ends a word. */
   private static int fold(int cp) {
      if (cp >= 'a' && cp <= 'z' || cp >= '0' && cp <= '9' || cp == '_') {
         return cp;
      }
      return cp >= 'A' && cp <= 'Z' ? cp + 32 : -1;
   }

   @Override
   public boolean accept(int index, Style style, int cp) {
      int c = fold(cp);
      if (c >= 0) {
         this.hash = this.inWord ? this.hash * 31 + c : c;
         this.inWord = true;
         return true;
      }
      return !this.endWord();
   }

   private boolean endWord() {
      if (this.inWord) {
         this.inWord = false;
         this.hit |= this.names.contains(this.hash);
      }
      return this.hit;
   }

   /** Call after the whole text went through. */
   boolean found() {
      return this.endWord();
   }
}
