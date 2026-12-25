package com.vibeaddons.features.perfhud;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ServerStats;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** FPS, Ping and TPS as one combined HUD or three separate ones, each toggleable and movable in Edit GUI. */
public final class PerfHud extends Feature {
   public static final PerfHud INSTANCE = new PerfHud();
   static final String[] LAYOUTS = {"Together", "Separate"};
   static final String[] DIRECTIONS = {"Row", "Column"};

   private PerfHud() {
      super("perfhud", "FPS / Ping / TPS", "Shows your FPS, ping and the server's TPS, together or as separate HUDs", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⏱";
   }

   @Override
   public int iconColor() {
      return 0xFF55FFFF;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   /** One stat: its label, how to read its value and colour it. */
   private enum Stat {
      FPS("FPS", c -> c.showFps, c -> c.fpsPos),
      PING("Ping", c -> c.showPing, c -> c.pingPos),
      TPS("TPS", c -> c.showTps, c -> c.tpsPos);

      final String label;
      final Function<Config, Boolean> shown;
      final Function<Config, HudPos> pos;

      Stat(String label, Function<Config, Boolean> shown, Function<Config, HudPos> pos) {
         this.label = label;
         this.shown = shown;
         this.pos = pos;
      }

      String value() {
         return switch (this) {
            case FPS -> String.valueOf(Minecraft.getInstance().getFps());
            case PING -> ServerStats.ping() + "ms";
            case TPS -> tpsText(ServerStats.tps());
         };
      }

      /** TPS changes about once a second but is drawn every frame (twice: size and draw), so format it only on change. */
      private static float lastTps = Float.NaN;
      private static String lastTpsText = "";

      private static String tpsText(float tps) {
         if (Float.floatToIntBits(tps) != Float.floatToIntBits(lastTps)) {
            lastTpsText = String.format("%.1f", tps);
            lastTps = tps;
         }
         return lastTpsText;
      }

      /** Green / yellow / red by how good the number is. */
      int quality() {
         return switch (this) {
            case FPS -> {
               int f = Minecraft.getInstance().getFps();
               yield f >= 60 ? 0xFF55FF55 : f >= 30 ? 0xFFFFFF55 : 0xFFFF5555;
            }
            case PING -> {
               int p = ServerStats.ping();
               yield p <= 80 ? 0xFF55FF55 : p <= 180 ? 0xFFFFFF55 : 0xFFFF5555;
            }
            case TPS -> {
               float t = ServerStats.tps();
               yield t >= 18.0F ? 0xFF55FF55 : t >= 14.0F ? 0xFFFFFF55 : 0xFFFF5555;
            }
         };
      }
   }

   @Override
   public void init() {
      Config.get();
      Config defaults = new Config();
      HudLayout.register(element("Performance", () -> c().pos, defaults.pos, null, () -> this.isEnabled() && c().layout == 0));
      for (Stat s : Stat.values()) {
         HudLayout.register(element(s.label, () -> s.pos.apply(c()), s.pos.apply(defaults), s,
            () -> this.isEnabled() && c().layout == 1 && s.shown.apply(c())));
      }
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("perf_hud"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         if (c.layout == 0) {
            List<Stat> stats = shown();
            if (!stats.isEmpty()) {
               at(g, c.pos, w, h, () -> draw(g, stats));
            }
         } else {
            for (Stat s : Stat.values()) {
               if (s.shown.apply(c)) {
                  at(g, s.pos.apply(c), w, h, () -> draw(g, List.of(s)));
               }
            }
         }
      });
   }

   private static PosElement element(String name, java.util.function.Supplier<HudPos> pos, HudPos def, Stat only,
                                     java.util.function.BooleanSupplier visible) {
      HudPos d = new HudPos();
      d.copy(def);
      java.util.function.Supplier<List<Stat>> stats = () -> only == null ? previewStats() : List.of(only);
      return new PosElement(name, pos, d, () -> size(stats.get())[0], () -> size(stats.get())[1],
         g -> draw(g, stats.get()), () -> c().save(), visible);
   }

   private static void at(GuiGraphicsExtractor g, HudPos pos, int w, int h, Runnable draw) {
      g.pose().pushMatrix();
      g.pose().translate(pos.x(w), pos.y(h));
      g.pose().scale(pos.scale, pos.scale);
      draw.run();
      g.pose().popMatrix();
   }

   private static List<Stat> shown() {
      List<Stat> out = new ArrayList<>();
      for (Stat s : Stat.values()) {
         if (s.shown.apply(c())) {
            out.add(s);
         }
      }
      return out;
   }

   private static List<Stat> previewStats() {
      List<Stat> s = shown();
      return s.isEmpty() ? List.of(Stat.values()) : s;
   }

   private static String part(Stat s, boolean label) {
      return label ? s.label + ": " : s.value();
   }

   private static int[] size(List<Stat> stats) {
      Config c = c();
      var font = Minecraft.getInstance().font;
      boolean row = c.direction == 0;
      int w = 0;
      int h = 0;
      for (int i = 0; i < stats.size(); i++) {
         Stat s = stats.get(i);
         int sw = (c.showLabels ? Fonts.width(font, part(s, true)) : 0) + Fonts.width(font, part(s, false));
         if (row) {
            w += sw + (i > 0 ? Fonts.width(font, SEP) : 0);
            h = 8;
         } else {
            w = Math.max(w, sw);
            h += (i > 0 ? 11 : 8);
         }
      }
      return new int[]{w + HudStyle.PAD_X * 2, h + HudStyle.PAD_Y * 2};
   }

   private static final String SEP = "  ";

   private static void draw(GuiGraphicsExtractor g, List<Stat> stats) {
      Config c = c();
      var font = Minecraft.getInstance().font;
      int[] sz = size(stats);
      if (c.background) {
         HudStyle.box(g, sz[0], sz[1], c.opacity, c.outline, c.transparent);
      }
      int x = HudStyle.PAD_X;
      int y = HudStyle.PAD_Y;
      int labelCol = Colors.argb(c.labelColor);
      int valueCol = Colors.argb(c.valueColor);
      for (int i = 0; i < stats.size(); i++) {
         Stat s = stats.get(i);
         if (i > 0 && c.direction == 0) {
            x += Fonts.width(font, SEP);
         }
         int cx = x;
         if (c.showLabels) {
            String l = part(s, true);
            Fonts.text(g, font, l, cx, y, labelCol, c.textShadow);
            cx += Fonts.width(font, l);
         }
         String v = part(s, false);
         Fonts.text(g, font, v, cx, y, c.colorByValue ? s.quality() : valueCol, c.textShadow);
         cx += Fonts.width(font, v);
         if (c.direction == 0) {
            x = cx;
         } else {
            y += 11;
         }
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean showFps = true;
      public boolean showPing = true;
      public boolean showTps = true;
      /** 0 = one HUD with all three, 1 = a separate HUD for each. */
      public int layout = 0;
      /** Together layout: 0 = side by side, 1 = stacked. */
      public int direction = 0;
      public boolean showLabels = true;
      public boolean colorByValue = true;
      public int labelColor = 7;
      public int valueColor = Colors.WHITE;
      public boolean background = true;
      public int opacity = 60;
      public boolean outline = true;
      /** No box or outline, just the content. */
      public boolean transparent = false;
      public boolean textShadow = true;
      public HudPos pos = new HudPos(0.01F, 0.01F);
      public HudPos fpsPos = new HudPos(0.01F, 0.01F);
      public HudPos pingPos = new HudPos(0.01F, 0.05F);
      public HudPos tpsPos = new HudPos(0.01F, 0.09F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("perfhud", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.fpsPos == null) instance.fpsPos = d.fpsPos;
            if (instance.pingPos == null) instance.pingPos = d.pingPos;
            if (instance.tpsPos == null) instance.tpsPos = d.tpsPos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("perfhud", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("FPS / Ping / TPS", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Header("Show"));
         this.rows.add(new Toggle("FPS", () -> c.showFps, v -> c.showFps = v));
         this.rows.add(new Toggle("Ping", () -> c.showPing, v -> c.showPing = v));
         this.rows.add(new Toggle("TPS", () -> c.showTps, v -> c.showTps = v));
         this.rows.add(new Dropdown("Layout", LAYOUTS, () -> c.layout, v -> c.layout = v));
         this.rows.add(new Dropdown("Together as", DIRECTIONS, () -> c.direction, v -> c.direction = v));
         this.rows.add(new Header("Look"));
         this.rows.add(new Toggle("Labels", () -> c.showLabels, v -> c.showLabels = v));
         this.rows.add(new Toggle("Colour by value", () -> c.colorByValue, v -> c.colorByValue = v));
         this.rows.add(new ColorPicker("Label colour", () -> c.labelColor, v -> c.labelColor = v));
         this.rows.add(new ColorPicker("Value colour", () -> c.valueColor, v -> c.valueColor = v));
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
