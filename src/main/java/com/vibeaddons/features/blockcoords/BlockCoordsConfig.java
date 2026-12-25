package com.vibeaddons.features.blockcoords;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;

public final class BlockCoordsConfig {
   private static BlockCoordsConfig instance;

   public boolean showName = true;
   public boolean hideWhenNone = true;
   public boolean onlyInSkyblock = false;
   public boolean outline = true;
   /** No box or outline, just the content. */
   public boolean transparent = false;
   public int background = 70;
   public double range = 20.0;
   public HudPos pos = new HudPos(0.5F, 0.55F);

   public static BlockCoordsConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("blockcoords", BlockCoordsConfig.class, BlockCoordsConfig::new);
         if (instance.pos == null) instance.pos = new BlockCoordsConfig().pos;
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("blockcoords", this);
   }
}
