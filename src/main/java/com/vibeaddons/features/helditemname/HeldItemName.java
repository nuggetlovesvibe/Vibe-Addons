package com.vibeaddons.features.helditemname;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Held Item Name: move, resize or hide the item name Minecraft shows above the hotbar when you switch items. */
public final class HeldItemName extends Feature {
   public static final HeldItemName INSTANCE = new HeldItemName();
   /** The name is centred in a box this wide, so long and short names stay in the same place. */
   private static final int BOX_W = 120;
   private static final int BOX_H = 9;
   private static final String SAMPLE = "§6Heroic Hyperion";

   private HeldItemName() {
      super("helditemname", "Held Item Name", "Move, resize or hide the item name above the hotbar (drag it in Edit GUI)", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFFC078;
   }

   @Override
   public void init() {
      Config.get();
      HudLayout.register(new PosElement("Held Item Name", () -> Config.get().pos, vanillaPos(), () -> BOX_W, () -> BOX_H,
         g -> g.centeredText(Minecraft.getInstance().font, SAMPLE, BOX_W / 2, 0, -1), () -> Config.get().save(), () -> this.isEnabled() && !Config.get().hide));
   }

   /** Where Minecraft puts it: centred, 59 pixels above the bottom. */
   private static HudPos vanillaPos() {
      HudPos p = new HudPos();
      p.ax = 1;
      p.ay = 2;
      p.ox = -BOX_W / 2.0F;
      p.ew = BOX_W;
      p.eh = BOX_H;
      p.oy = 59 - BOX_H;
      return p;
   }

   public static boolean hidden() {
      return INSTANCE.isEnabled() && (Config.get().hide || Minecraft.getInstance().gui.screen() instanceof HudEditorScreen);
   }

   /** Moves drawing from Minecraft's spot to ours. The caller pushed the pose. */
   public static void transform(GuiGraphicsExtractor g) {
      HudPos p = Config.get().pos;
      int w = g.guiWidth();
      int h = g.guiHeight();
      Minecraft mc = Minecraft.getInstance();
      int vanillaY = h - 59 + (mc.gameMode != null && !mc.gameMode.canHurtPlayer() ? 14 : 0);
      g.pose().translate(p.x(w) + BOX_W / 2.0F * p.scale, p.y(h));
      g.pose().scale(p.scale, p.scale);
      g.pose().translate(-w / 2.0F, -vanillaY);
   }

   public static final class Config {
      private static Config instance;
      public HudPos pos = vanillaPos();
      public boolean hide = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("helditemname", Config.class, Config::new);
            if (instance.pos == null) instance.pos = vanillaPos();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("helditemname", this);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Held Item Name", parent) {
         @Override
         protected void buildRows() {
            Config c = Config.get();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Toggle("Hide it", () -> c.hide, v -> c.hide = v));
            this.rows.add(new Slider("Size", 0.5, 4.0, 0.1, () -> c.pos.scale, v -> c.pos.scale = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
            this.rows.add(new Link("Position", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         }

         @Override
         protected boolean canReset() {
            return true;
         }

         @Override
         protected boolean reset() {
            JsonConfig.assign(Config.get(), new Config());
            this.rebuild();
            return true;
         }

         @Override
         protected void save() {
            Config.get().save();
         }
      };
   }
}
