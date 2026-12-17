package com.vibeaddons.features.lowhealth;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.playerdisplay.ActionBar;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Low Health Alert: a big red "LOW HEALTH" in the middle of the screen (with an optional red edge glow and a warning
 * sound) while your health is at or below a chosen % of your max health. Uses the vanilla health ratio, which Hypixel
 * keeps in step with SkyBlock health, so it works on and off SkyBlock.
 */
public final class LowHealthAlert extends Feature {
   public static final LowHealthAlert INSTANCE = new LowHealthAlert();

   /** Currently at or below the threshold. */
   private boolean low;
   /** nanoTime the alert started; drives the pop-in and pulse. */
   private long lowSince;
   private long lastSoundAt;
   /** Preview from the settings screen until this nanoTime. */
   private long previewUntil;

   private LowHealthAlert() {
      super("lowhealth", "Low Health Alert", "Big red LOW HEALTH warning in the middle of the screen when your health drops below a % of your max", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "❤";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("low_health_alert"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         boolean preview = System.nanoTime() < this.previewUntil;
         if (mc.player == null || !(preview || this.isEnabled() && this.low) || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         this.draw(g, mc, preview);
      });
   }

   /** Health as a fraction of max, 0..1; -1 when unknown. */
   private static float fraction(LocalPlayer p) {
      float max = p.getMaxHealth();
      if (max <= 0.0F) {
         return -1.0F;
      }
      return Math.max(0.0F, Math.min(1.0F, p.getHealth() / max));
   }

   private void tick(Minecraft mc) {
      LocalPlayer p = mc.player;
      Config c = c();
      if (!this.isEnabled() || p == null || p.isDeadOrDying() || p.isCreative() || p.isSpectator() || c.skyblockOnly && !Skyblock.inSkyblock()) {
         this.low = false;
         return;
      }
      float f = fraction(p);
      if (f < 0.0F) {
         this.low = false;
         return;
      }
      float pct = f * 100.0F;
      // Small gap before clearing, so health bouncing right on the line doesn't flicker the alert.
      boolean nowLow = this.low ? pct <= c.threshold + 2.0F : pct <= c.threshold;
      if (nowLow && !this.low) {
         this.lowSince = System.nanoTime();
         this.lastSoundAt = 0L;
      }
      this.low = nowLow;
      if (this.low && c.sound) {
         long now = System.currentTimeMillis();
         long every = Math.round(c.soundEvery * 1000.0F);
         if (this.lastSoundAt == 0L || c.repeatSound && now - this.lastSoundAt >= every) {
            this.lastSoundAt = now;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.6F, 0.9F));
         }
      }
   }

   private void draw(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
      Config c = c();
      int sw = mc.getWindow().getGuiScaledWidth();
      int sh = mc.getWindow().getGuiScaledHeight();
      float age = (System.nanoTime() - (preview ? this.previewUntil - 3_000_000_000L : this.lowSince)) / 1.0E9F;
      // Pulse 0..1, about once a second.
      float pulse = c.pulse ? 0.5F + 0.5F * (float)Math.sin(age * Math.PI * 2.0) : 1.0F;
      int color = Colors.argb(c.color) & 0xFFFFFF;
      if (c.edgeGlow) {
         int a = Math.round((0.25F + 0.35F * pulse) * 255.0F * c.glowStrength / 100.0F);
         int depth = Math.max(12, sh / 6);
         int solid = (a << 24) | color;
         g.fillGradient(0, 0, sw, depth, solid, color);
         g.fillGradient(0, sh - depth, sw, sh, color, solid);
         int steps = 16;
         for (int i = 0; i < steps; i++) {
            int x0 = depth * i / steps;
            int x1 = depth * (i + 1) / steps;
            int ca = (a * (steps - i) / steps << 24) | color;
            g.fill(x0, 0, x1, sh, ca);
            g.fill(sw - x1, 0, sw - x0, sh, ca);
         }
      }
      Font font = mc.font;
      String text = c.text == null || c.text.isBlank() ? "LOW HEALTH" : c.text;
      // Pop in: grows from 1.6x to 1x over the first 0.2s.
      float pop = age < 0.2F ? 1.0F + 0.6F * (1.0F - age / 0.2F) : 1.0F;
      float scale = c.size * pop * (c.pulse ? 1.0F + 0.04F * pulse : 1.0F);
      int alpha = c.pulse ? Math.round((0.75F + 0.25F * pulse) * 255.0F) : 255;
      int tw = Fonts.width(font, text);
      float cx = sw / 2.0F;
      float cy = sh * c.height / 100.0F;
      g.pose().pushMatrix();
      g.pose().translate(cx, cy);
      g.pose().scale(scale, scale);
      Fonts.text(g, font, text, -tw / 2, -4, (alpha << 24) | color, true);
      g.pose().popMatrix();
      if (c.showHealth) {
         String sub = this.healthLine(mc.player, preview);
         if (!sub.isEmpty()) {
            float ss = Math.max(1.0F, c.size / 3.0F);
            int w = Fonts.width(font, sub);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy + 6.0F * c.size + 4.0F);
            g.pose().scale(ss, ss);
            Fonts.text(g, font, sub, -w / 2, 0, (alpha << 24) | 0xFFFFFF, true);
            g.pose().popMatrix();
         }
      }
   }

   private String healthLine(LocalPlayer p, boolean preview) {
      float f = fraction(p);
      if (preview && (f < 0.0F || f * 100.0F > c().threshold)) {
         f = c().threshold / 100.0F;
      }
      if (f < 0.0F) {
         return "";
      }
      int pct = Math.round(f * 100.0F);
      if (Skyblock.inSkyblock() && ActionBar.maxHealth > 0) {
         int hp = Math.round(ActionBar.maxHealth * f);
         return String.format(Locale.ROOT, "%,d / %,d ❤  (%d%%)", hp, ActionBar.maxHealth, pct);
      }
      return pct + "% health";
   }

   public static final class Config {
      private static Config instance;
      /** Alert at or below this % of max health. */
      public int threshold = 30;
      public String text = "LOW HEALTH";
      /** Palette index; 12 = Red. */
      public int color = 12;
      public float size = 4.0F;
      /** Vertical position of the text, % from the top. */
      public int height = 40;
      public boolean pulse = true;
      public boolean showHealth = true;
      public boolean edgeGlow = true;
      public int glowStrength = 60;
      public boolean sound = true;
      public boolean repeatSound = true;
      public float soundEvery = 1.5F;
      public boolean skyblockOnly = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("lowhealth", Config.class, Config::new);
            if (instance.text == null) instance.text = "LOW HEALTH";
         }
         return instance;
      }

      public void save() {
         this.threshold = Math.max(1, Math.min(99, this.threshold));
         JsonConfig.save("lowhealth", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Low Health Alert", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Slider("Alert below", 5.0, 95.0, 5.0, () -> c.threshold, v -> c.threshold = (int)Math.round(v), v -> Math.round(v) + "% of max health"));
         this.rows.add(new Toggle("Only on SkyBlock", () -> c.skyblockOnly, v -> c.skyblockOnly = v));
         this.rows.add(new Header("Text"));
         this.rows.add(new TextInput("Text", "LOW HEALTH", 24, () -> c.text, v -> c.text = v));
         this.rows.add(new ColorPicker("Colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Size", 1.0, 8.0, 0.5, () -> c.size, v -> c.size = (float)v, v -> String.format(Locale.ROOT, "%.1fx", v)));
         this.rows.add(new Slider("Height", 10.0, 90.0, 5.0, () -> c.height, v -> c.height = (int)Math.round(v), v -> Math.round(v) + "% from top"));
         this.rows.add(new Toggle("Pulse", () -> c.pulse, v -> c.pulse = v));
         this.rows.add(new Toggle("Show health under it", () -> c.showHealth, v -> c.showHealth = v));
         this.rows.add(new Header("Screen glow"));
         this.rows.add(new Toggle("Red screen edges", () -> c.edgeGlow, v -> c.edgeGlow = v));
         this.rows.add(new Slider("Glow strength", 10.0, 100.0, 5.0, () -> c.glowStrength, v -> c.glowStrength = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Sound"));
         this.rows.add(new Toggle("Warning sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Toggle("Repeat while low", () -> c.repeatSound, v -> c.repeatSound = v));
         this.rows.add(new Slider("Repeat every", 0.5, 5.0, 0.5, () -> c.soundEvery, v -> c.soundEvery = (float)v, v -> String.format(Locale.ROOT, "%.1fs", v)));
         this.rows.add(new Link("Preview", () -> "Close menu & show", () -> {
            Config.get().save();
            INSTANCE.previewUntil = System.nanoTime() + 3_000_000_000L;
            Minecraft.getInstance().gui.setScreen(null);
            return null;
         }));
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
   }
}
