package com.vibeaddons.features.hats;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.CosmeticFlags;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.PlayerPreview;
import com.vibeaddons.core.ui.VibeScreen;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

/**
 * Hats: twenty small 3D hats and head pets. Other Vibe Addons users see yours through the shared cosmetic flags:
 * bits 1-5 = hat (0 none), bits 6-9 = colour. Size and height stay local.
 */
public final class Hats extends Feature {
   public static final Hats INSTANCE = new Hats();
   static final String[] COLORS = {"Its own", "White", "Grey", "Black", "Brown", "Red", "Orange", "Yellow", "Lime", "Green", "Cyan", "Blue", "Navy", "Purple", "Pink", "Rose"};
   private static final int[] RGB = {
      -1, 0xF4F4F6, 0x8C919B, 0x26262E, 0x7A5233, 0xD62F2F, 0xF76707, 0xFFD43B, 0x94D82D, 0x2F9E44, 0x22B8CF, 0x3B82F6, 0x27408B, 0x8E4EC6, 0xF783AC, 0xC2255C
   };

   private Hats() {
      super("hats", "Hats", "20 hats and head pets like a crown, propeller cap, duck and frog. Other Vibe Addons users see yours", Category.COSMETICS, false);
   }

   @Override
   public String icon() {
      return "♛";
   }

   @Override
   public int iconColor() {
      return 0xFFF5C542;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      CosmeticFlags.init();
      LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
         if (renderer instanceof AvatarRenderer avatar) {
            helper.register(new HatLayer(avatar));
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      CosmeticFlags.share();
   }

   static boolean self(int entityId) {
      Minecraft mc = Minecraft.getInstance();
      return mc.player != null && mc.player.getId() == entityId;
   }

   /** Your bits for the shared flags. */
   public static int flags() {
      Config c = Config.get();
      return INSTANCE.isEnabled() ? pack(c.hat, c.color) : 0;
   }

   static int pack(int hat, int color) {
      return hat + 1 << 1 | color << 6;
   }

   /** Hat number in the top byte and its colour below, from shared flags; -1 for no hat (or one from a newer version). */
   static int unpack(int flags) {
      int hat = (flags >> 1 & 31) - 1;
      if (hat < 0 || hat >= HatModels.NAMES.length) {
         return -1;
      }
      return hat << 24 | rgb(hat, flags >> 6 & 15);
   }

   /** A hat's main colour with this colour setting. */
   static int rgb(int hat, int color) {
      return RGB[color] < 0 ? HatModels.defaultColor(hat) : RGB[color];
   }

   static int look(int entityId) {
      if (self(entityId)) {
         return unpack(flags());
      }
      return Config.get().showOthers ? unpack(CosmeticFlags.of(entityId)) : -1;
   }

   public static final class Config {
      private static Config instance;
      public int hat = 0;
      public int color = 0;
      public float size = 1.0F;
      public float height = 0.0F;
      public boolean showOthers = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("hats", Config.class, Config::new);
            instance.hat = Math.max(0, Math.min(HatModels.NAMES.length - 1, instance.hat));
            instance.color = Math.max(0, Math.min(COLORS.length - 1, instance.color));
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("hats", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Hats", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new PictureGrid("Hat", HatModels.NAMES, () -> c.hat, v -> c.hat = v, HatIcons::draw));
         this.rows.add(new Dropdown("Colour", COLORS, () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Size", 0.6, 1.5, 0.05, () -> c.size, v -> c.size = (float)v, v -> Math.round(v * 100.0) + "%"));
         this.rows.add(new Slider("Height", -2.0, 4.0, 0.25, () -> c.height, v -> c.height = (float)v, v -> String.format(Locale.ROOT, "%.2f", v)));
         this.rows.add(new Toggle("Show other players' hats", () -> c.showOthers, v -> c.showOthers = v));
      }

      @Override
      protected int cardWidth() {
         return 120;
      }

      @Override
      protected void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
         // Turns slowly from side to side, facing you.
         float spin = 180.0F + 40.0F * (float)Math.sin(System.currentTimeMillis() % 100000L / 1000.0);
         g.enableScissor(x + 2, y + 4, x + w - 2, y + h - 18);
         PlayerPreview.draw(g, x + 4, y + 26, x + w - 4, y + h - 18, spin);
         g.disableScissor();
         String t = INSTANCE.isEnabled() ? HatModels.NAMES[Config.get().hat] : "Hats are off";
         Fonts.text(g, this.font, t, x + (w - Fonts.width(this.font, t)) / 2, y + h - 13, TEXT_DIM, false);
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
         CosmeticFlags.share();
      }
   }
}
