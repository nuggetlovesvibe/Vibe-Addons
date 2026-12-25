// Quiver lore/chat patterns follow SkyHanni's QuiverApi (https://github.com/hannibal002/SkyHanni), LGPL-2.1.
package com.vibeaddons.features.arrows;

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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

/**
 * Arrows: HUD with the selected arrow type and how many are left in your Skyblock quiver, and a centre-screen
 * popup when the count drops below a threshold. Data comes from the quiver item in your inventory
 * ("Active Arrow: Flint Arrow (2,880)" / "Arrows Remaining: 2,880") plus quiver chat messages.
 */
public final class Arrows extends Feature {
   public static final Arrows INSTANCE = new Arrows();
   private static final Pattern ACTIVE = Pattern.compile("Active Arrow: (.+?) \\(([\\d,]+)\\)");
   private static final Pattern REMAINING = Pattern.compile("Arrows Remaining: ([\\d,]+)");
   private static final Pattern SELECT = Pattern.compile("You set your selected arrow type to (.+?)!");
   private static final Pattern RAN_OUT = Pattern.compile("QUIVER! You have run out of (.+?)s!");
   private static final Pattern CLEARED = Pattern.compile("Cleared your quiver!|Your quiver is now completely empty!");

   /** Selected arrow type ("" = unknown) and count (-1 = unknown). */
   private volatile String type = "";
   private volatile int count = -1;
   private boolean holdingBow;
   /** True once the low warning fired; re-armed when the count goes back above the threshold. */
   private boolean warned;
   private final Bubble popup = new Bubble("➶", () -> c().popupStyle, () -> c().popupPos);

   private Arrows() {
      super("arrows", "Arrows", "HUD with your quiver's arrow count and type, and a popup when you're running low", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "➶";
   }

   @Override
   public int iconColor() {
      return 0xFFFFAA00;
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
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("Arrows", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      HudPos pdef = new HudPos();
      pdef.copy(new Config().popupPos);
      this.popup.register("Low Arrows Popup", "arrows_low", () -> this.isEnabled() && c().popup, () -> c().save(),
         "§c§lLOW ARROWS", "Flint Arrow: 64 left", pdef);
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("arrows_hud"), (g, delta) -> {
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
         this.draw(g, false);
         g.pose().popMatrix();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null) {
            return;
         }
         this.holdingBow = mc.player.getMainHandItem().getItem() instanceof BowItem;
         if (mc.player.tickCount % 10 == 0) {
            this.scan(mc.player);
            this.checkLow();
         }
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (!overlay && this.isEnabled()) {
            this.onChat(message);
         }
      });
   }

   // ---------------------------------------------------------------- detection

   private void scan(LocalPlayer p) {
      var inv = p.getInventory();
      for (int i = 0; i < inv.getContainerSize(); i++) {
         if (this.read(inv.getItem(i))) {
            return;
         }
      }
   }

   private boolean read(ItemStack st) {
      if (st.isEmpty()) {
         return false;
      }
      var lore = ItemData.lore(st);
      if (lore.isEmpty()) {
         return false;
      }
      for (String line : lore) {
         Matcher m = ACTIVE.matcher(Skyblock.strip(line));
         if (m.find()) {
            this.type = m.group(1).trim();
            this.count = parse(m.group(2));
            return true;
         }
      }
      if (!ItemData.tag(st).keySet().contains("quiver_arrow")) {
         return false;
      }
      for (String line : lore) {
         Matcher m = REMAINING.matcher(Skyblock.strip(line));
         if (m.find()) {
            this.type = Skyblock.strip(st.getHoverName().getString()).trim();
            this.count = parse(m.group(1));
            return true;
         }
      }
      return false;
   }

   private void onChat(Component message) {
      String plain = Skyblock.strip(message.getString());
      Matcher m = SELECT.matcher(plain);
      if (m.find()) {
         this.type = m.group(1).trim();
         this.warned = false;
         return;
      }
      if (RAN_OUT.matcher(plain).find() || CLEARED.matcher(plain).find()) {
         this.count = 0;
      }
   }

   private void checkLow() {
      Config c = c();
      int n = this.count;
      if (n < 0) {
         return;
      }
      if (n > c.threshold) {
         this.warned = false;
         return;
      }
      if (this.warned || (c.bowOnly && !this.holdingBow)) {
         return;
      }
      this.warned = true;
      this.warn(this.type.isEmpty() ? "Arrows" : this.type, n);
   }

   private void warn(String name, int n) {
      Config c = c();
      String sub = n == 0 ? name + ": none left!" : name + ": " + fmt(n) + " left";
      if (c.popup) {
         this.popup.show(n == 0 ? "§c§lOUT OF ARROWS" : "§c§lLOW ARROWS", sub);
      }
      if (c.sound) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 0.6F));
      }
   }

   private static int parse(String s) {
      try {
         return Integer.parseInt(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   private static String fmt(int n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   // ---------------------------------------------------------------- drawing

   private boolean shouldShow() {
      Config c = c();
      if (this.count < 0 && this.type.isEmpty()) {
         return false;
      }
      return !c.bowOnly || this.holdingBow;
   }

   /** {type label, count}. */
   private String[] parts(boolean preview) {
      boolean sample = preview && this.count < 0;
      String t = sample ? "Flint Arrow" : this.type.isEmpty() ? "Arrows" : this.type;
      String n = sample ? "2,880" : this.count < 0 ? "?" : fmt(this.count);
      return new String[]{c().showType ? t + ": " : "", n};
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
         text(g, f, p[0], x, y, Colors.argb(c.typeColor), c.textShadow);
         x += Fonts.width(f, p[0]);
      }
      boolean low = !preview && this.count >= 0 && this.count <= c.threshold;
      text(g, f, p[1], x, y, Colors.argb(low ? c.lowColor : c.countColor), c.textShadow);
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
      public boolean hud = true;
      public boolean showType = true;
      public boolean bowOnly = false;
      public int threshold = 128;
      public boolean popup = true;
      public boolean sound = true;
      public Bubble.Style popupStyle = defaultStyle();
      public int typeColor = 6;
      public int countColor = 15;
      public int lowColor = 12;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.02F, 0.42F);
      public HudPos popupPos = new HudPos(0.44F, 0.40F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.slideFrom = 2;
         s.seconds = 3.0F;
         s.subColor = 12;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("arrows", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.popupPos == null) instance.popupPos = new Config().popupPos;
            if (instance.popupStyle == null) instance.popupStyle = defaultStyle();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("arrows", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Arrows", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Low Arrows Popup"));
         this.rows.add(new Toggle("Popup when low", () -> c.popup, v -> c.popup = v));
         this.rows.add(new Slider("Warn below", 0.0, 2048.0, 16.0, () -> c.threshold, v -> c.threshold = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Link("Move / resize popup", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Test popup", () -> "Test", () -> {
            INSTANCE.warn(INSTANCE.type.isEmpty() ? "Flint Arrow" : INSTANCE.type, Math.min(64, c.threshold));
            return null;
         }));
         Bubble.rows(this, this.rows, c.popupStyle);
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Show arrows HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Show arrow type", () -> c.showType, v -> c.showType = v));
         this.rows.add(new Toggle("Only while holding a bow", () -> c.bowOnly, v -> c.bowOnly = v));
         this.rows.add(new ColorPicker("Type colour", () -> c.typeColor, v -> c.typeColor = v));
         this.rows.add(new ColorPicker("Count colour", () -> c.countColor, v -> c.countColor = v));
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
