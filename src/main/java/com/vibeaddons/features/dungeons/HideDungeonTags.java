package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.NameMemo;
import com.vibeaddons.core.util.PlainText;
import com.vibeaddons.features.compactdamage.CompactDamage;
import com.vibeaddons.features.dps.DpsMeter;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Hide Dungeon Tags: stops floating damage numbers and mob nametags from being drawn in dungeons. Only the drawing is
 * skipped (shouldShowName); the entities and their names stay untouched, so Star Mob Highlight, DPS Meter, Compact
 * Damage and every other module still read them.
 */
public final class HideDungeonTags extends Feature {
   public static final HideDungeonTags INSTANCE = new HideDungeonTags();

   private HideDungeonTags() {
      super("hidedungeontags", "Hide Dungeon Tags", "Hides damage numbers and mob nametags in dungeons", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⊘";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   @Override
   public void init() {
      Config.get();
   }

   /** Whether a name is a damage number, remembered with the name: this is asked for every tag on every frame. */
   private static boolean isDamage(NameMemo name) {
      if (name.damage == 0) {
         name.damage = (byte)(DpsMeter.parse(name.plain()) > 0.0 ? 1 : 2);
      }
      return name.damage == 1;
   }

   /** True when this entity's nametag should not be drawn. Render-only: never changes the entity. */
   public static boolean hide(Entity e) {
      try {
         if (!(e instanceof ArmorStand) || !INSTANCE.isEnabled() || !e.hasCustomName() || !Dungeon.inDungeon()) {
            return false;
         }
         Config c = Config.get();
         if (c.onlyClear && Dungeon.inBoss()) {
            return false;
         }
         NameMemo name = PlainText.memo(e);
         if (name == null) {
            return false;
         }
         String s = name.plain();
         if (s.indexOf('❤') >= 0) {
            if (!c.hideMobs) {
               return false;
            }
            if (c.keepStarred && s.indexOf('✯') >= 0) {
               return false;
            }
            return !(c.keepBosses && (s.indexOf('﴾') >= 0 || s.indexOf('﴿') >= 0));
         }
         return c.hideDamage && (isDamage(name) || CompactDamage.original(e.getId()) != null);
      } catch (Throwable t) {
         return false;
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean hideDamage = true;
      public boolean hideMobs = true;
      public boolean keepStarred = false;
      public boolean keepBosses = true;
      public boolean onlyClear = false;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("hidedungeontags", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("hidedungeontags", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Hide Dungeon Tags", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Hide damage numbers", () -> c.hideDamage, v -> c.hideDamage = v));
         this.rows.add(new Toggle("Hide mob nametags", () -> c.hideMobs, v -> c.hideMobs = v));
         this.rows.add(new Toggle("Keep starred mob tags", () -> c.keepStarred, v -> c.keepStarred = v));
         this.rows.add(new Toggle("Keep boss tags", () -> c.keepBosses, v -> c.keepBosses = v));
         this.rows.add(new Toggle("Only during clear (not boss)", () -> c.onlyClear, v -> c.onlyClear = v));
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
