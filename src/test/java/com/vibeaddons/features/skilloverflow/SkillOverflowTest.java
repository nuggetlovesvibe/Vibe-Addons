package com.vibeaddons.features.skilloverflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SkillOverflowTest {
   @Test
   void maxedSkillReadsTotalXp() {
      SkillOverflow.Info i = SkillOverflow.parse("Mining LX", List.of("§7Some text", "§6Max Skill level reached!", "§3§l§m          §r §e155,000,000"));
      assertTrue(i.maxed());
      assertEquals(60, i.level());
      assertEquals(155_000_000, i.totalXp(), 0.1);
   }

   @Test
   void unmaxedSkillAddsLevelXp() {
      SkillOverflow.Info i = SkillOverflow.parse("Farming XV", List.of("§7Progress to Level XVI: §e50%", "§2§l§m     §f§l§m     §r §e10,000§6/§e20k"));
      assertFalse(i.maxed());
      assertEquals(15, i.level());
      // levels 1-15 cost 50+125+200+300+500+750+1000+1500+2000+3500+5000+7500+10000+15000+20000 = 67425
      assertEquals(67_425 + 10_000, i.totalXp(), 0.1);
   }

   @Test
   void ignoresOtherItems() {
      assertNull(SkillOverflow.parse("Go Back", List.of()));
   }

   @Test
   void romanNumerals() {
      assertEquals(54, SkillOverflow.number("LIV"));
      assertEquals(49, SkillOverflow.number("XLIX"));
      assertEquals(60, SkillOverflow.number("60"));
      assertEquals(-1, SkillOverflow.number("abc"));
   }
}
