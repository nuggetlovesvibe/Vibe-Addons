package com.vibeaddons.features.itemvalue;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TradeHelpersTest {
   @Test
   void parsesCoinAmounts() {
      assertEquals(1_500_000, TradeHelpers.parse("(1,500,000)"), 0.1);
      assertEquals(1_500_000, TradeHelpers.parse("1.5M coins"), 0.1);
      assertEquals(250_000, TradeHelpers.parse("250k coins"), 0.1);
      assertEquals(-1, TradeHelpers.parse("Lump-sum amount"), 0.1);
   }
}
