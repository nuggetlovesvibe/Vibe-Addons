package com.vibeaddons.features.chatsearch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChatSearchTest {
   private static final String[] ANY = {};

   @Test
   void channels() {
      assertTrue(ChatSearch.matches(1, ANY, "Party > [MVP+] Bob: hello"));
      assertTrue(ChatSearch.matches(1, ANY, "[12:30] Party > [MVP+] Bob: hello"));
      assertTrue(ChatSearch.matches(2, ANY, "Guild > [VIP] Bob [Mod]: hi"));
      assertTrue(ChatSearch.matches(2, ANY, "Officer > Bob: hi"));
      assertTrue(ChatSearch.matches(3, ANY, "Co-op > Bob: hi"));
      assertTrue(ChatSearch.matches(4, ANY, "From [MVP+] Bob: hi"));
      assertTrue(ChatSearch.matches(4, ANY, "To Bob: hi"));
      assertFalse(ChatSearch.matches(1, ANY, "[MVP+] Bob: Party > x"));
      assertFalse(ChatSearch.matches(1, ANY, "Party Finder > Bob joined"));
      assertFalse(ChatSearch.matches(4, ANY, "From the depths something stirs"));
   }

   @Test
   void everyWordMustMatch() {
      assertTrue(ChatSearch.matches(0, new String[]{"drop", "heart"}, "RARE DROP! Beating Heart"));
      assertFalse(ChatSearch.matches(0, new String[]{"drop", "viscera"}, "RARE DROP! Beating Heart"));
      assertFalse(ChatSearch.matches(2, new String[]{"hi"}, "Party > Bob: hi"));
   }
}
