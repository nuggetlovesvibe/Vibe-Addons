package com.vibeaddons.features.twilightpoison;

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
import java.util.List;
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
import net.minecraft.world.item.ItemStack;

/**
 * Twilight Arrow Poison: counts the Twilight Arrow Poison in your inventory (HUD like Arrows) and pops up
 * "Low on Twilight Arrow Poison" when you start a quest for / spawn one of the selected slayer bosses with
 * fewer than the set amount. The active slayer comes from the sidebar ("Slayer Quest" / "Revenant Horror IV" /
 * "Slay the boss!").
 */
public final class TwilightPoison extends Feature {
   public static final TwilightPoison INSTANCE = new TwilightPoison();
   static final String[] BOSSES = {
      "Revenant Horror", "Tarantula Broodfather", "Sven Packmaster", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend"
   };
   static final String[] WHEN = {"Quest start", "Boss spawn", "Both"};

   /** Poison count in inventory (-1 = not scanned yet). */
   private volatile int count = -1;
   /** Index into BOSSES of the active slayer quest, -1 = none. */
   private int activeBoss = -1;
   private boolean bossSpawned;
   private final Bubble popup = new Bubble("☠", () -> c().popupStyle, () -> c().popupPos);

   private TwilightPoison() {
      super("twilightpoison", "Twilight Arrow Poison", "Counts your Twilight Arrow Poison and reminds you when you're low before slayer bosses", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFFAA55FF;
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
      HudLayout.register(new PosElement("Twilight Arrow Poison", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled() && c().hud));
      HudPos pdef = new HudPos();
      pdef.copy(new Config().popupPos);
      this.popup.register("Low Twilight Poison Popup", "twilight_poison_low", () -> this.isEnabled() && c().popup, () -> c().save(),
         "§5§lLOW ON TWILIGHT ARROW POISON", "12 left", pdef);
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("twilight_poison_hud"), (g, delta) -> {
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
         if (!this.isEnabled() || mc.player == null || mc.player.tickCount % 10 != 0) {
            return;
         }
         this.count = scan(mc.player);
         this.checkSlayer();
      });
   }

   // ---------------------------------------------------------------- detection

   private static int scan(LocalPlayer p) {
      var inv = p.getInventory();
      int n = 0;
      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (!st.isEmpty() && isPoison(st)) {
            n += st.getCount();
         }
      }
      return n;
   }

   private static boolean isPoison(ItemStack st) {
      String id = ItemData.id(st);
      if (id != null && !id.isEmpty()) {
         return id.equals("TWILIGHT_ARROW_POISON");
      }
      return Skyblock.strip(st.getHoverName().getString()).contains("Twilight Arrow Poison");
   }

   /** Reads the sidebar's slayer quest and fires the reminder on quest start / boss spawn. */
   private void checkSlayer() {
      int boss = -1;
      boolean spawned = false;
      boolean inQuest = false;
      List<String> lines = Area.sidebarLines();
      for (String raw : lines) {
         String l = Skyblock.strip(raw).trim();
         if (l.equalsIgnoreCase("Slayer Quest")) {
            inQuest = true;
         } else if (l.contains("Slay the boss")) {
            spawned = true;
         }
         for (int i = 0; i < BOSSES.length; i++) {
            if (l.contains(BOSSES[i])) {
               boss = i;
            }
         }
      }
      if (!inQuest) {
         boss = -1;
         spawned = false;
      }
      Config c = c();
      boolean started = boss >= 0 && boss != this.activeBoss;
      boolean newSpawn = boss >= 0 && spawned && !this.bossSpawned;
      this.activeBoss = boss;
      this.bossSpawned = spawned;
      if (boss < 0 || !c.bosses[boss]) {
         return;
      }
      if ((started && c.when != 1) || (newSpawn && c.when != 0)) {
         if (this.count >= 0 && this.count <= c.threshold) {
            this.warn(this.count);
         }
      }
   }

   private void warn(int n) {
      Config c = c();
      if (c.popup) {
         this.popup.show("§5§lLOW ON TWILIGHT ARROW POISON", n == 0 ? "§cNone left!" : "§f" + fmt(n) + " left");
      }
      if (c.sound) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 0.6F));
      }
   }

   private static String fmt(int n) {
      return String.format(Locale.ROOT, "%,d", n);
   }

   // ---------------------------------------------------------------- drawing

   private boolean shouldShow() {
      Config c = c();
      if (this.count < 0) {
         return false;
      }
      return !c.slayerOnly || this.activeBoss >= 0 && c.bosses[this.activeBoss];
   }

   private String[] parts(boolean preview) {
      String n = preview && this.count < 0 ? "128" : this.count < 0 ? "?" : fmt(this.count);
      return new String[]{c().showLabel ? "Twilight Poison: " : "", n};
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
      public boolean[] bosses = {true, true, true, true, true, true};
      /** 0 = quest start, 1 = boss spawn, 2 = both. */
      public int when = 2;
      public int threshold = 16;
      public boolean popup = true;
      public boolean sound = true;
      public Bubble.Style popupStyle = defaultStyle();
      public boolean hud = true;
      public boolean slayerOnly = false;
      public boolean showLabel = true;
      public int labelColor = 5;
      public int countColor = 15;
      public int lowColor = 12;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.02F, 0.46F);
      public HudPos popupPos = new HudPos(0.40F, 0.34F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.slideFrom = 2;
         s.seconds = 3.0F;
         s.subColor = 15;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("twilightpoison", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.popupPos == null) instance.popupPos = d.popupPos;
            if (instance.popupStyle == null) instance.popupStyle = defaultStyle();
            if (instance.bosses == null || instance.bosses.length != BOSSES.length) instance.bosses = d.bosses;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("twilightpoison", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Twilight Arrow Poison", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Slayer bosses"));
         for (int i = 0; i < BOSSES.length; i++) {
            int idx = i;
            this.rows.add(new Toggle(BOSSES[i], () -> c.bosses[idx], v -> c.bosses[idx] = v));
         }
         this.rows.add(new Header("Low Poison Reminder"));
         this.rows.add(new Toggle("Popup when low", () -> c.popup, v -> c.popup = v));
         this.rows.add(new Dropdown("Remind on", WHEN, () -> c.when, v -> c.when = v));
         this.rows.add(new Slider("Warn at or below", 0.0, 256.0, 1.0, () -> c.threshold, v -> c.threshold = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Link("Move / resize popup", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Test popup", () -> "Test", () -> {
            INSTANCE.warn(INSTANCE.count < 0 ? Math.min(12, c.threshold) : INSTANCE.count);
            return null;
         }));
         Bubble.rows(this, this.rows, c.popupStyle);
         this.rows.add(new Header("Counter HUD"));
         this.rows.add(new Toggle("Show poison counter", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Toggle("Only during selected slayer quests", () -> c.slayerOnly, v -> c.slayerOnly = v));
         this.rows.add(new Toggle("Show label", () -> c.showLabel, v -> c.showLabel = v));
         this.rows.add(new ColorPicker("Label colour", () -> c.labelColor, v -> c.labelColor = v));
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
