package com.vibeaddons.features.mobhighlight;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Mob Highlight: your own slayer boss and any mobs you name, highlighted with a glow and/or box through walls. */
public final class MobHighlight extends Feature {
   public static final MobHighlight INSTANCE = new MobHighlight();
   static final String[] MODES = {"Glow", "Box", "Glow + Box"};
   static final String[] BOX_STYLES = {"Outline", "Filled", "Filled + Outline"};
   private final Map<Integer, Integer> marked = new HashMap<>();
   private int tick;

   private MobHighlight() {
      super("mobhighlight", "Mob Highlight", "Highlights your slayer boss and any mobs you name (Zealot, Voidling...) with a glow or box", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "◎";
   }

   @Override
   public int iconColor() {
      return 0xFFFF8A5B;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   /** RGB glow colour, or -1. Called from the glow mixin. */
   public static int glowColor(Entity e) {
      try {
         if (!INSTANCE.isEnabled() || Config.get().mode == 1) return -1;
         Integer col = INSTANCE.marked.get(e.getId());
         return col == null ? -1 : Palette.rgb(col);
      } catch (Throwable t) {
         return -1;
      }
   }

   @Override
   public void init() {
      Config.get();
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.marked.clear();
   }

   private static String tagText(Entity e) {
      try {
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) {
            return Skyblock.strip(t.textRenderState().text().getString()).trim();
         }
         if (e.hasCustomName()) {
            return Skyblock.strip(e.getCustomName().getString()).trim();
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   private void onTick(Minecraft mc) {
      if (mc.level == null || mc.player == null || !this.isEnabled()) {
         this.marked.clear();
         return;
      }
      if (++this.tick % 5 != 0) return;
      Config c = Config.get();
      List<String> names = new ArrayList<>();
      for (String n : c.mobs.split(",")) {
         if (!n.isBlank()) names.add(n.trim().toLowerCase(Locale.ROOT));
      }
      String me = mc.player.getGameProfile().name().toLowerCase(Locale.ROOT);
      Map<Integer, Integer> next = new HashMap<>();
      double range = c.range * c.range;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand || e instanceof Display.TextDisplay)) continue;
         if (e.distanceToSqr(mc.player) > range) continue;
         String text = tagText(e);
         if (text == null || text.isEmpty()) continue;
         String low = text.toLowerCase(Locale.ROOT);
         int color = -1;
         if (c.ownBoss && (low.equals("spawned by: " + me) || low.startsWith(me + "'s slayer boss"))) {
            color = c.bossColor;
         } else if (!names.isEmpty() && low.contains("❤")) {
            for (String n : names) {
               if (low.contains(n)) {
                  color = c.mobColor;
                  break;
               }
            }
         }
         if (color < 0) continue;
         Entity mob = below(mc, e, color == c.bossColor ? 3.5 : 2.5);
         if (mob != null) next.put(mob.getId(), color);
      }
      for (Integer id : this.marked.keySet()) {
         if (!next.containsKey(id)) {
            Entity e = mc.level.getEntity(id);
            if (e != null) e.setGlowingTag(false);
         }
      }
      this.marked.clear();
      this.marked.putAll(next);
      if (c.mode != 1) {
         for (Integer id : next.keySet()) {
            Entity e = mc.level.getEntity(id);
            if (e != null) e.setGlowingTag(true);
         }
      }
   }

   /** The living mob just under a name tag. */
   private static Entity below(Minecraft mc, Entity tag, double depth) {
      AABB area = new AABB(tag.getX() - 1.0, tag.getY() - depth, tag.getZ() - 1.0, tag.getX() + 1.0, tag.getY() + 0.5, tag.getZ() + 1.0);
      Entity best = null;
      double bestD = Double.MAX_VALUE;
      for (Entity e : mc.level.getEntities(tag, area, x -> x instanceof LivingEntity && !(x instanceof ArmorStand) && !(x instanceof Player) && x.isAlive())) {
         double d = e.distanceToSqr(tag);
         if (d < bestD) {
            bestD = d;
            best = e;
         }
      }
      return best;
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      Config c = Config.get();
      if (!this.isEnabled() || c.mode == 0 || mc.level == null || this.marked.isEmpty()) return;
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      for (Map.Entry<Integer, Integer> m : this.marked.entrySet()) {
         Entity e = mc.level.getEntity(m.getKey());
         if (e == null) continue;
         Vec3 p = e.getPosition(pt);
         AABB box = e.getBoundingBox().move(p.subtract(e.position()));
         int rgb = Palette.rgb(m.getValue());
         if (c.boxStyle != 0) WorldBoxes.filled(ctx, box, Math.round(c.fillOpacity * 2.55F) << 24 | rgb, c.throughWalls);
         if (c.boxStyle != 1) WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
      }
   }

   public static final class Config {
      private static Config instance;
      public int mode = 0;
      public int boxStyle = 0;
      public boolean throughWalls = true;
      public float lineWidth = 2.0F;
      public int fillOpacity = 25;
      public boolean ownBoss = true;
      public int bossColor = 12;
      public String mobs = "";
      public int mobColor = 14;
      public int range = 48;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("mobhighlight", Config.class, Config::new);
            if (instance.mobs == null) instance.mobs = "";
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("mobhighlight", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Mob Highlight", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Mobs"));
         this.rows.add(new Toggle("Your slayer boss", () -> c.ownBoss, v -> c.ownBoss = v));
         this.rows.add(new ColorPicker("Boss color", () -> c.bossColor, v -> c.bossColor = v));
         this.rows.add(new TextInput("Mob names", "Zealot, Voidling, Sven", 300, () -> c.mobs, v -> c.mobs = v));
         this.rows.add(new ColorPicker("Mob color", () -> c.mobColor, v -> c.mobColor = v));
         this.rows.add(new Slider("Range", 8.0, 128.0, 8.0, () -> c.range, v -> c.range = (int) Math.round(v), v -> Math.round(v) + " blocks"));
         this.rows.add(new Header("Style"));
         this.rows.add(new Dropdown("Highlight", MODES, () -> c.mode, v -> c.mode = v));
         this.rows.add(new Dropdown("Box style", BOX_STYLES, () -> c.boxStyle, v -> c.boxStyle = v));
         this.rows.add(new Toggle("Box through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float) v, v -> String.format(Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider("Fill opacity", 5.0, 100.0, 5.0, () -> c.fillOpacity, v -> c.fillOpacity = (int) Math.round(v), v -> Math.round(v) + "%"));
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
