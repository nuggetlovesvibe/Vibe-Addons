package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Palette;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.Skyblock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Star Mob Highlight: starred (✯) dungeon mobs, Fels, minibosses and secret bats, highlighted with a glow and/or box.
 * Detection based on NoammAddons' StarMobESP (https://github.com/Noamm9/NoammAddons, CC0).
 */
public final class StarMobHighlight extends Feature {
   public static final StarMobHighlight INSTANCE = new StarMobHighlight();
   private static final Set<String> MINIBOSSES = Set.of("Shadow Assassin", "Lost Adventurer", "Diamond Guy", "King Midas");
   private static final Set<Float> BAT_HEALTH = Set.of(100.0F, 200.0F, 400.0F, 800.0F);
   static final String[] MODES = {"Glow", "Box", "Glow + Box"};
   static final String[] BOX_STYLES = {"Outline", "Filled", "Filled + Outline"};

   /** Highlighted entity id -> palette colour value. */
   private final Map<Integer, Integer> marked = new HashMap<>();
   /** Tags already resolved to a mob (or known to be non-starred), by id -> the text they had then. */
   private final Map<Integer, String> checkedTags = new HashMap<>();
   private int tick;
   /** Ticks spent outside dungeon clear; highlights are only dropped after a real exit, not a scoreboard blink. */
   private int outside;

   private StarMobHighlight() {
      super("starmobs", "Star Mob Highlight", "Highlights starred dungeon mobs, Fels, minibosses and secret bats", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✯";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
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
      ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /** RGB glow colour, or -1. Called from the glow mixin. */
   public static int glowColor(Entity e) {
      try {
         if (!INSTANCE.isEnabled() || c().mode == 1) {
            return -1;
         }
         Integer col = INSTANCE.marked.get(e.getId());
         return col == null ? -1 : Palette.rgb(col);
      } catch (Throwable t) {
         return -1;
      }
   }

   private void onTick(Minecraft mc) {
      if (mc.level == null || mc.player == null) {
         this.marked.clear();
         this.checkedTags.clear();
         return;
      }
      if (!this.isEnabled()) {
         return;
      }
      if (!Dungeon.inDungeon() || Dungeon.inBoss()) {
         if (++this.outside > 60 && (!this.marked.isEmpty() || !this.checkedTags.isEmpty())) {
            this.clearAll();
         }
         return;
      }
      this.outside = 0;
      if (++this.tick % 2 != 0) {
         return;
      }
      Config c = c();
      this.marked.keySet().removeIf(id -> {
         Entity e = mc.level.getEntity(id);
         return e == null || !e.isAlive();
      });
      if (this.tick % 200 == 0) {
         this.checkedTags.keySet().removeIf(id -> mc.level.getEntity(id) == null);
      }
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof ArmorStand || e instanceof Display.TextDisplay) {
            this.checkTag(mc, e, c);
         } else if (c.bats && e instanceof Bat bat && BAT_HEALTH.contains(bat.getMaxHealth()) && !bat.isInvisible()) {
            this.mark(e, c.batColor);
         } else if (c.minibosses && e instanceof Player p && p != mc.player && MINIBOSSES.contains(p.getName().getString())) {
            this.mark(e, c.minibossColor);
         }
      }
   }

   /** Name-tag text of an armor stand or text display, or null. */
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

   private void checkTag(Minecraft mc, Entity stand, Config c) {
      String name = tagText(stand);
      if (name == null || !name.contains("❤")) {
         return;
      }
      // Re-check whenever the tag text changes: Hypixel often fills in the ✯ after the tag first appears.
      if (name.equals(this.checkedTags.get(stand.getId()))) {
         return;
      }
      if (!name.contains("✯")) {
         this.checkedTags.put(stand.getId(), name);
         return;
      }
      // Withermancers' real entity is 3 ids below the tag (the two in between are their skulls); everything else is 1.
      int id = stand.getId() - (name.toUpperCase().contains("WITHERMANCER") ? 3 : 1);
      Entity mob = mc.level.getEntity(id);
      if (mob == null || mob instanceof ArmorStand || mob instanceof Display || !(mob instanceof LivingEntity)) {
         mob = null;
         AABB below = stand.getBoundingBox().move(0.0, -1.0, 0.0).inflate(0.3, 1.0, 0.3);
         List<Entity> near = mc.level.getEntities(stand, below, e -> !(e instanceof ArmorStand) && !(e instanceof Display) && !(e instanceof ExperienceOrb));
         for (Entity e : near) {
            if (!this.marked.containsKey(e.getId()) && !(e instanceof WitherBoss) && e instanceof LivingEntity && e != mc.player) {
               mob = e;
               break;
            }
         }
      }
      if (mob != null) {
         this.checkedTags.put(stand.getId(), name);
         this.mark(mob, mob instanceof EnderMan ? c.felColor : c.starColor);
      }
   }

   private void mark(Entity e, int color) {
      this.marked.put(e.getId(), color);
      if (c().mode != 1) {
         e.setGlowingTag(true);
      }
   }

   private void clearAll() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         for (Integer id : this.marked.keySet()) {
            Entity e = mc.level.getEntity(id);
            if (e != null) {
               e.setGlowingTag(false);
            }
         }
      }
      this.marked.clear();
      this.checkedTags.clear();
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      Config c = c();
      if (!this.isEnabled() || c.mode == 0 || mc.level == null || this.marked.isEmpty()) {
         return;
      }
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      for (Map.Entry<Integer, Integer> m : this.marked.entrySet()) {
         Entity e = mc.level.getEntity(m.getKey());
         if (e == null) {
            continue;
         }
         Vec3 p = e.getPosition(pt);
         AABB box = e.getBoundingBox().move(p.subtract(e.position()));
         int rgb = Palette.rgb(m.getValue());
         if (c.boxStyle != 0) {
            WorldBoxes.filled(ctx, box, Math.round(c.fillOpacity * 2.55F) << 24 | rgb, c.throughWalls);
         }
         if (c.boxStyle != 1) {
            WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, c.lineWidth, c.throughWalls);
         }
      }
   }

   @Override
   protected void onToggle(boolean enabled) {
      this.clearAll();
   }

   public static final class Config {
      private static Config instance;
      public int mode = 0;
      public int boxStyle = 0;
      public boolean throughWalls = true;
      public float lineWidth = 2.0F;
      public int fillOpacity = 25;
      public int starColor = 14;
      public int felColor = 13;
      public boolean minibosses = true;
      public int minibossColor = 16;
      public boolean bats = true;
      public int batColor = 10;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("starmobs", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("starmobs", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Star Mob Highlight", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Style"));
         this.rows.add(new Dropdown("Highlight", MODES, () -> c.mode, v -> c.mode = v));
         this.rows.add(new Dropdown("Box style", BOX_STYLES, () -> c.boxStyle, v -> c.boxStyle = v));
         this.rows.add(new Toggle("Box through walls", () -> c.throughWalls, v -> c.throughWalls = v));
         this.rows.add(new Slider("Line width", 1.0, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format(java.util.Locale.ROOT, "%.1f", v)));
         this.rows.add(new Slider("Fill opacity", 5.0, 100.0, 5.0, () -> c.fillOpacity, v -> c.fillOpacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Mobs"));
         this.rows.add(new ColorPicker("Starred mob color", () -> c.starColor, v -> c.starColor = v));
         this.rows.add(new ColorPicker("Fel color", () -> c.felColor, v -> c.felColor = v));
         this.rows.add(new Toggle("Minibosses (Shadow Assassin, etc.)", () -> c.minibosses, v -> c.minibosses = v));
         this.rows.add(new ColorPicker("Miniboss color", () -> c.minibossColor, v -> c.minibossColor = v));
         this.rows.add(new Toggle("Secret bats", () -> c.bats, v -> c.bats = v));
         this.rows.add(new ColorPicker("Bat color", () -> c.batColor, v -> c.batColor = v));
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
