package com.vibeaddons.features.petdisplay;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;

public final class PetDisplayConfig {
   private static PetDisplayConfig instance;

   public boolean showLevel = true;
   public boolean outline = true;
   /** No box or outline, just the content. */
   public boolean transparent = false;
   public boolean hideWhenNone = false;
   public boolean onlyInSkyblock = true;
   public int background = 70;
   public HudPos pos = new HudPos(0.80F, 0.02F);

   /** Last known pet, kept across restarts. Name keeps its § rarity colour. */
   public String petName = "";
   public int petLevel = -1;

   public static PetDisplayConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("petdisplay", PetDisplayConfig.class, PetDisplayConfig::new);
         if (instance.pos == null) instance.pos = new PetDisplayConfig().pos;
         if (instance.petName == null) instance.petName = "";
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("petdisplay", this);
   }
}
