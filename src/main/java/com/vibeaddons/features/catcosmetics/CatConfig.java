package com.vibeaddons.features.catcosmetics;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Palette;

/** Settings for Cat Ears and Cat Tail (config/vibeaddons/catcosmetics.json). Colours are Palette values. */
public final class CatConfig {
   private static CatConfig instance;

   public int earColor = Palette.custom(0xF4E9F7);
   public int earInnerColor = Palette.custom(0xFFAFCB);
   /** 0.5 - 1.5 */
   public float earSize = 1.0F;
   /** 0 = stiff, 1 = very floppy. */
   public float earBounce = 0.5F;
   public boolean earPhysics = true;
   public boolean earTwitch = true;
   public boolean earShowOthers = true;

   public int tailColor = Palette.custom(0xF4E9F7);
   public boolean tailTip = true;
   public int tailTipColor = Palette.custom(0xFFFFFF);
   /** 0.5 - 1.5 */
   public float tailLength = 1.0F;
   public float tailThickness = 1.0F;
   /** 0 = calm, 1 = very loose and wavy. */
   public float tailFlow = 0.5F;
   public boolean tailPhysics = true;
   public boolean tailShowOthers = true;

   public static CatConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("catcosmetics", CatConfig.class, CatConfig::new);
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("catcosmetics", this);
   }
}
