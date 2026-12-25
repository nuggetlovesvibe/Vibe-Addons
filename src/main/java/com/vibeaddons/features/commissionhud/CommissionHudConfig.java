package com.vibeaddons.features.commissionhud;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.ui.Colors;

public final class CommissionHudConfig {
   private static CommissionHudConfig instance;

   /** Index into {@link CommissionHud#STYLES}: Panel, Text, Text + Bars, Compact. */
   public int style = CommissionHud.STYLE_PANEL;
   /** Index into {@link CommissionHud#LAYOUTS}: Grid (two per row) or Column. Panel style only. */
   public int layout = 0;
   public boolean background = true;
   /** Background opacity, 0-100 (all styles). */
   public int opacity = 88;
   public boolean outline = true;
   /** No box or outline, just the content. */
   public boolean transparent = false;
   public boolean textShadow = true;
   /** Keep the HUD drawn on top of the Royal Pigeon Commissions menu, so claims show as they happen. */
   public boolean showOverMenus = true;
   /** Only show in the Glacite areas (Base Camp, Tunnels, Lake, Mineshafts), like MiningQOL. Off = anywhere in SkyBlock. */
   public boolean glaciteOnly = true;

   // Text styles only.
   public boolean showHeader = true;
   /** Colour the percent (and bar) by progress tier instead of the flat percent colour. */
   public boolean progressColors = false;
   public int headerColor = Colors.GOLD;
   public int nameColor = Colors.WHITE;
   public int percentColor = 14; // yellow
   public int doneColor = Colors.GREEN;

   public HudPos pos = new HudPos(0.01F, 0.25F);

   public static CommissionHudConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("commissionhud", CommissionHudConfig.class, CommissionHudConfig::new);
         if (instance.pos == null) instance.pos = new CommissionHudConfig().pos;
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("commissionhud", this);
   }
}
