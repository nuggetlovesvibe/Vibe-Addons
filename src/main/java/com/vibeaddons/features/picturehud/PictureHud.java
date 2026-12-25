package com.vibeaddons.features.picturehud;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.SafeEvents;
import com.vibeaddons.features.cape.CapeImage;
import com.vibeaddons.features.cape.CapeLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Picture HUD: up to four of your own pictures or GIFs on screen, from a link or a file on this PC. */
public final class PictureHud extends Feature {
   public static final PictureHud INSTANCE = new PictureHud();
   static final int SLOTS = 4;
   /** Width of a picture at 100% size; the height follows its shape. */
   private static final int BASE_W = 100;
   private static final CapeImage[] IMAGES = new CapeImage[SLOTS];
   private static final String[] LOADED = new String[SLOTS];
   /** Last change in the settings: half-typed links must not be fetched. */
   private static long editedAt;

   private PictureHud() {
      super("picturehud", "Picture HUD", "Puts your own pictures or GIFs on screen, from a link or a file. Move them in Edit GUI", Category.VISUAL, false);
   }

   @Override
   public String icon() {
      return "▣";
   }

   @Override
   public int iconColor() {
      return 0xFFF783AC;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
      for (int i = 0; i < SLOTS; i++) {
         int n = i;
         HudLayout.register(new PosElement("Picture " + (i + 1), () -> pic(n).pos, start(i), () -> BASE_W, () -> height(n),
            g -> draw(g, n, true), () -> Config.get().save(), () -> this.isEnabled() && !pic(n).source.isBlank()));
      }
      SafeEvents.attachElementBefore(VanillaHudElements.CHAT, VibeAddons.id("picture_hud"), (g, delta) -> {
         if (!this.isEnabled()) {
            return;
         }
         Minecraft mc = Minecraft.getInstance();
         if (mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         for (int i = 0; i < SLOTS; i++) {
            Pic p = pic(i);
            if (p.source.isBlank()) {
               continue;
            }
            g.pose().pushMatrix();
            g.pose().translate(p.pos.x(g.guiWidth()), p.pos.y(g.guiHeight()));
            g.pose().scale(p.pos.scale, p.pos.scale);
            draw(g, i, false);
            g.pose().popMatrix();
         }
      });
   }

   private static HudPos start(int slot) {
      return new HudPos(0.02F + 0.22F * slot, 0.25F);
   }

   private static Pic pic(int slot) {
      return Config.get().pics.get(slot);
   }

   /** The picture for a slot, starting its download the first time and again when its source changes. */
   private static CapeImage image(int slot) {
      String source = pic(slot).source.strip();
      // Paths copied from Explorer come in quotes.
      if (source.length() > 1 && source.startsWith("\"") && source.endsWith("\"")) {
         source = source.substring(1, source.length() - 1);
      }
      if (!source.equals(LOADED[slot]) && System.currentTimeMillis() - editedAt > 1200L) {
         if (IMAGES[slot] != null) {
            CapeLoader.release(IMAGES[slot]);
         }
         LOADED[slot] = source;
         IMAGES[slot] = null;
         if (!source.isEmpty()) {
            IMAGES[slot] = new CapeImage();
            CapeLoader.loadPicture(source, IMAGES[slot]);
         }
      }
      return IMAGES[slot];
   }

   private static int height(int slot) {
      CapeImage img = IMAGES[slot];
      return img == null || img.state != CapeImage.State.READY ? BASE_W * 9 / 16 : Math.max(8, Math.round(BASE_W * (float)img.height / img.width));
   }

   private static void draw(GuiGraphicsExtractor g, int slot, boolean preview) {
      CapeImage img = image(slot);
      Pic p = pic(slot);
      Identifier tex = img == null ? null : img.frame(p.animate, p.speed);
      int h = height(slot);
      if (tex != null) {
         g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0.0F, 0.0F, BASE_W, h, img.width, img.height, img.width, img.height, Math.round(p.opacity * 2.55F) << 24 | 0xFFFFFF);
      } else if (preview) {
         Draw.roundFill(g, 0, 0, BASE_W, h, 4, 0x80202028);
         Fonts.text(g, Minecraft.getInstance().font, "Picture " + (slot + 1), 6, h / 2 - 4, 0xFFB8B8C4, false);
      }
   }

   static String status(int slot) {
      if (pic(slot).source.isBlank()) {
         return "Empty";
      }
      CapeImage img = image(slot);
      return img == null || !pic(slot).source.strip().equals(LOADED[slot]) && System.currentTimeMillis() - editedAt <= 1200L ? "Loading..." : img.describe();
   }

   public static final class Pic {
      public String source = "";
      public int opacity = 100;
      public boolean animate = true;
      public float speed = 1.0F;
      public HudPos pos = new HudPos();
   }

   public static final class Config {
      private static Config instance;
      public List<Pic> pics = new ArrayList<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("picturehud", Config.class, Config::new);
            instance.fill();
         }
         return instance;
      }

      private void fill() {
         if (this.pics == null) {
            this.pics = new ArrayList<>();
         }
         this.pics.replaceAll(p -> p == null ? new Pic() : p);
         while (this.pics.size() < SLOTS) {
            Pic p = new Pic();
            p.pos = start(this.pics.size());
            this.pics.add(p);
         }
         for (int i = 0; i < SLOTS; i++) {
            Pic p = this.pics.get(i);
            if (p.source == null) p.source = "";
            if (p.pos == null) p.pos = start(i);
         }
      }

      public void save() {
         JsonConfig.save("picturehud", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Picture HUD", parent);
      }

      private void source(Pic p, String v) {
         boolean was = p.source.isBlank();
         p.source = v;
         editedAt = System.currentTimeMillis();
         if (was != v.isBlank()) {
            // The size and opacity rows come and go; they're below this box, so its place in the list stays.
            int at = this.rows.indexOf(this.typing);
            this.rebuild();
            this.typing = at >= 0 && this.rows.get(at) instanceof TextInput t ? t : null;
         }
      }

      @Override
      protected void buildRows() {
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Positions", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         for (int i = 0; i < SLOTS; i++) {
            int n = i;
            Pic p = pic(i);
            this.rows.add(new Header("Picture " + (i + 1)));
            this.rows.add(new TextInput("Link or file", "https://... or C:\\pictures\\cat.gif", 500, () -> p.source, v -> this.source(p, v)));
            this.rows.add(new Link("Status", () -> status(n), () -> null));
            if (!p.source.isBlank()) {
               this.rows.add(new Slider("Size", 0.2, 5.0, 0.05, () -> p.pos.scale, v -> p.pos.scale = (float)v, v -> Math.round(v * 100.0) + "%"));
               this.rows.add(new Slider("Opacity", 5.0, 100.0, 5.0, () -> p.opacity, v -> p.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
               this.rows.add(new Toggle("Play GIFs", () -> p.animate, v -> p.animate = v));
               this.rows.add(new Slider("GIF speed", 0.25, 3.0, 0.05, () -> p.speed, v -> p.speed = (float)v, v -> String.format(Locale.ROOT, "%.2fx", v)));
            }
         }
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         Config.get().pics.clear();
         Config.get().fill();
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
