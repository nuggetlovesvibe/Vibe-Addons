package com.vibeaddons.features.npcchat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HideNpcChatTest {
   @Test
   void onlyNpcLinesMatch() {
      assertTrue(HideNpcChat.isNpc("[NPC] Fred: These forges have been running at an endermite's pace!"));
      assertTrue(HideNpcChat.isNpc("[NPC] Mort: Talk to me to change your class and ready up."));
      assertFalse(HideNpcChat.isNpc("[MVP+] Someone: [NPC] Fred: hi"));
      assertFalse(HideNpcChat.isNpc("[BOSS] The Watcher: hello"));
   }
}
