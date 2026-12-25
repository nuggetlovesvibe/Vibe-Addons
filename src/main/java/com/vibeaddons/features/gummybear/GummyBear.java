package com.vibeaddons.features.gummybear;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ItemData;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Reheated Gummy Polar Bear timer: eating one ("You ate a Re-heated Gummy Polar Bear!") adds 60 minutes of Smoldering
 * Polarization. Counts down while you're in SkyBlock (effects only tick while online), syncs from the /effects menu, and
 * reminds you before it runs out, when it expires, and when you start a Blaze slayer quest without one.
 */
public final class GummyBear extends Feature {
   public static final GummyBear INSTANCE = new GummyBear();
   private static final long HOUR = 60L * 60L * 1000L;
   private static final Pattern TIME = Pattern.compile("(?:(\\d+):)?(\\d{1,2}):(\\d{2})");

   private long lastTickAt;
   private int tick;
   private boolean warnedSoon;
   private boolean blazeQuest;
   private final Bubble bubble = new Bubble("✿", () -> c().bubble, () -> c().bubblePos);

   private GummyBear() {
      super("gummybear", "Gummy Bear Timer", "Reheated Gummy Polar Bear time left, with expiring, expired and renew reminders", Category.SLAYERS, true);
   }

   @Override
   public String icon() {
      return "✿";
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

   /** Milliseconds of Smoldering Polarization left (0 = none). */
   public long remainingMs() {
      return Math.max(0L, c().remaining);
   }

   public static String fmt(long ms) {
      long s = ms / 1000L;
      long h = s / 3600L;
      long m = s / 60L % 60L;
      return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s % 60L) : String.format(Locale.ROOT, "%d:%02d", m, s % 60L);
   }

   @Override
   public void init() {
      Config.get();
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Gummy Bear Timer", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      HudPos bdef = new HudPos();
      bdef.copy(new Config().bubblePos);
      this.bubble.register("Gummy Bear Reminder", "gummy_bear_bubble", this::isEnabled, () -> c().save(), "§c§lGUMMY BEAR EXPIRED", "§fEat another Reheated Gummy Polar Bear", bdef);
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("gummy_bear_hud"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || !c().hud || mc.player == null || mc.gui.screen() instanceof HudEditorScreen || !this.shouldShow()) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         try {
            this.draw(g, false);
         } catch (Throwable ignored) {
            // A bug here skips the HUD this frame instead of crashing the game.
         } finally {
            g.pose().popMatrix();
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return;
         }
         String plain = Skyblock.strip(message.getString());
         if (plain.contains("You ate a Re-heated Gummy Polar Bear") || plain.contains("You ate a Reheated Gummy Polar Bear")) {
            Config c = c();
            c.remaining = Math.max(0L, c.remaining) + HOUR;
            this.warnedSoon = false;
            c.save();
         } else if (plain.contains("You cleared all of your active effects")) {
            c().remaining = 0L;
            c().save();
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            long now = System.currentTimeMillis();
            long dt = this.lastTickAt == 0L ? 0L : Math.min(5000L, now - this.lastTickAt);
            this.lastTickAt = now;
            if (!this.isEnabled() || mc.player == null) {
               return;
            }
            Config c = c();
            boolean sb = Skyblock.inSkyblock();
            if (sb && c.remaining > 0L) {
               long before = c.remaining;
               c.remaining = Math.max(0L, c.remaining - dt);
               long soon = c.warnMinutes * 60_000L;
               if (c.warnMinutes > 0 && !this.warnedSoon && before > soon && c.remaining <= soon) {
                  this.warnedSoon = true;
                  this.remind("§6§lGUMMY BEAR EXPIRING", "§f" + fmt(c.remaining) + " left - renew soon");
               }
               if (before > 0L && c.remaining == 0L && c.expireAlert) {
                  this.remind("§c§lGUMMY BEAR EXPIRED", "§fEat another Reheated Gummy Polar Bear");
               }
            }
            if (++this.tick % 20 != 0) {
               return;
            }
            if (this.tick % 600 == 0) {
               c.save();
            }
            if (mc.gui.screen() instanceof AbstractContainerScreen<?> s) {
               this.syncFromMenu(s);
            }
            if (sb) {
               this.checkQuest();
            }
         } catch (Throwable ignored) {
            // A bug here skips this tick/frame instead of crashing the game.
         }
      });
   }

   /** The /effects menu lists Smoldering Polarization with its time left. */
   private void syncFromMenu(AbstractContainerScreen<?> s) {
      if (!Skyblock.strip(s.getTitle().getString()).contains("Effects")) {
         return;
      }
      for (Slot slot : s.getMenu().slots) {
         ItemStack st = slot.getItem();
         if (st.isEmpty() || !Skyblock.strip(st.getHoverName().getString()).contains("Smoldering Polarization")) {
            continue;
         }
         for (String raw : ItemData.lore(st)) {
            String l = Skyblock.strip(raw);
            if (!l.contains("Remaining") && !l.contains("Duration")) {
               continue;
            }
            Matcher m = TIME.matcher(l);
            if (m.find()) {
               long h = m.group(1) == null ? 0L : Long.parseLong(m.group(1));
               long ms = ((h * 60L + Long.parseLong(m.group(2))) * 60L + Long.parseLong(m.group(3))) * 1000L;
               c().remaining = ms;
               this.warnedSoon = ms <= c().warnMinutes * 60_000L;
               return;
            }
         }
      }
   }

   /** Renew reminder when a Blaze slayer quest starts with no Gummy Bear active. */
   private void checkQuest() {
      boolean quest = false;
      boolean blaze = false;
      for (String raw : Area.sidebarLines()) {
         String l = Skyblock.strip(raw).trim();
         if (l.equalsIgnoreCase("Slayer Quest")) {
            quest = true;
         } else if (l.contains("Inferno Demonlord")) {
            blaze = true;
         }
      }
      boolean now = quest && blaze;
      if (now && !this.blazeQuest && c().questReminder && c().remaining <= 0L) {
         this.remind("§c§lNO GUMMY BEAR ACTIVE", "§fEat a Reheated Gummy Polar Bear");
      }
      this.blazeQuest = now;
   }

   private void remind(String top, String sub) {
      Config c = c();
      this.bubble.show(top, sub);
      if (c.sound) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.8F));
      }
   }

   // ---------------------------------------------------------------- HUD

   private boolean shouldShow() {
      Config c = c();
      return c.remaining > 0L || !c.onlyActive;
   }

   private String[] parts(boolean preview) {
      long ms = preview && c().remaining <= 0L ? 42 * 60_000L + 10_000L : c().remaining;
      return new String[]{c().showLabel ? "Gummy Bear: " : "", ms > 0L ? fmt(ms) : "None"};
   }

   private int[] size(boolean preview) {
      Font f = Minecraft.getInstance().font;
      String[] p = this.parts(preview);
      return new int[]{Fonts.width(f, p[0] + p[1]) + HudStyle.padX() * 2, HudStyle.lineBoxH()};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      Font f = Minecraft.getInstance().font;
      String[] p = this.parts(preview);
      int[] sz = this.size(preview);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.opacity : 0, c.outline, c.transparent);
      }
      int x = HudStyle.padX();
      int y = HudStyle.textY(sz[1]);
      if (!p[0].isEmpty()) {
         text(g, f, p[0], x, y, Colors.argb(c.labelColor), c.textShadow);
         x += Fonts.width(f, p[0]);
      }
      boolean low = !preview && c.remaining < c.warnMinutes * 60_000L;
      text(g, f, p[1], x, y, Colors.argb(low ? c.lowColor : c.timeColor), c.textShadow);
   }

   private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   public static final class Config {
      private static Config instance;
      /** Smoldering Polarization left in ms (only ticks down in SkyBlock). */
      public long remaining = 0L;
      public boolean hud = true;
      public boolean onlyActive = false;
      public boolean showLabel = true;
      public int warnMinutes = 5;
      public boolean expireAlert = true;
      public boolean questReminder = true;
      public boolean sound = true;
      public int labelColor = 12;
      public int timeColor = 10;
      public int lowColor = 6;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.02F, 0.52F);
      public Bubble.Style bubble = defaultStyle();
      public HudPos bubblePos = new HudPos(0.40F, 0.20F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.slideFrom = 2;
         s.seconds = 4.0F;
         s.titleColor = 12;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("gummybear", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
            if (instance.bubble == null) instance.bubble = defaultStyle();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("gummybear", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Gummy Bear Timer", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Reminders"));
         this.rows.add(new Slider("Expiring reminder", 0.0, 30.0, 1.0, () -> c.warnMinutes, v -> c.warnMinutes = (int)Math.round(v),
            v -> Math.round(v) == 0 ? "Off" : Math.round(v) + "m left"));
         this.rows.add(new Toggle("Expired reminder", () -> c.expireAlert, v -> c.expireAlert = v));
         this.rows.add(new Toggle("Remind on Blaze quest with none active", () -> c.questReminder, v -> c.questReminder = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Link("Move / resize reminder", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Test reminder", () -> "Test", () -> {
            INSTANCE.remind("§6§lGUMMY BEAR EXPIRING", "§f" + fmt(Math.max(1, c.warnMinutes) * 60_000L) + " left - renew soon");
            return null;
         }));
         this.rows.add(new Link("Reset timer", () -> "Reset", () -> {
            c.remaining = 0L;
            c.save();
            return null;
         }));
         Bubble.rows(this, this.rows, c.bubble);
         this.rows.add(new Header("Timer HUD"));
         this.rows.add(new Toggle("Show timer", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Only while active", () -> c.onlyActive, v -> c.onlyActive = v));
         this.rows.add(new Toggle("Show label", () -> c.showLabel, v -> c.showLabel = v));
         this.rows.add(new ColorPicker("Label colour", () -> c.labelColor, v -> c.labelColor = v));
         this.rows.add(new ColorPicker("Time colour", () -> c.timeColor, v -> c.timeColor = v));
         this.rows.add(new ColorPicker("Low colour", () -> c.lowColor, v -> c.lowColor = v));
         this.rows.add(new Toggle("Transparent", () -> c.transparent, v -> c.transparent = v));
         this.rows.add(new Toggle("Background", () -> c.background, v -> c.background = v));
         this.rows.add(new Slider("Background opacity", 0.0, 100.0, 5.0, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.outline, v -> c.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.textShadow, v -> c.textShadow = v));
      }

      @Override
      protected boolean canReset() {
         return true;
      }

      @Override
      protected boolean reset() {
         long keep = Config.get().remaining;
         JsonConfig.assign(Config.get(), new Config());
         Config.get().remaining = keep;
         this.rebuild();
         return true;
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
