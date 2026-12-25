package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Dungeon;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Spirit Bow Highlight (F4/M4) and Hide Witherborn. */
public final class BossDrops {
   private BossDrops() {
   }

   /** Spirit Bow Highlight: box, tracer and alert for the Spirit Bow lying in Thorn's arena. */
   public static final class SpiritBow extends Feature {
      public static final SpiritBow INSTANCE = new SpiritBow();
      private static final String ID = "spiritbow";
      private final List<Entity> bows = new ArrayList<>();

      private SpiritBow() {
         super(ID, "Spirit Bow Highlight", "F4/M4: box, tracer and alert when the Spirit Bow drops", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "➶";
      }

      @Override
      public int iconColor() {
         return 0xFF66D9E8;
      }

      @Override
      public void init() {
         ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || !this.isEnabled() || Dungeon.floor() != 4 || !Dungeon.inBoss()) {
               this.bows.clear();
               return;
            }
            if (mc.player.tickCount % 4 != 0) {
               return;
            }
            boolean none = this.bows.isEmpty();
            this.bows.clear();
            // The dropped bow is an armor stand holding a bow.
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof ArmorStand a && a.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.BOW)) {
                  this.bows.add(a);
               }
            }
            if (none && !this.bows.isEmpty() && Opts.b(ID, "alert", true)) {
               HudMessage.show("§b§lSPIRIT BOW DROPPED!", 2500L);
               F7Helpers.ping();
            }
         });
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            if (this.bows.isEmpty()) {
               return;
            }
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player == null) {
                  return;
               }
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               int color = 0xFF000000 | Opts.color(ID, "color", 0xFF55FFFF);
               for (Entity e : this.bows) {
                  if (e.isRemoved()) {
                     continue;
                  }
                  Vec3 p = e.getPosition(pt);
                  AABB box = new AABB(p.x - 0.5, p.y + 0.2, p.z - 0.5, p.x + 0.5, p.y + 1.8, p.z + 0.5);
                  WorldBoxes.filled(ctx, box, 0x40000000 | color & 0xFFFFFF, true);
                  WorldBoxes.outline(ctx, box, color, 2.5F, true);
                  if (Opts.b(ID, "tracer", true)) {
                     Vec3 from = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.6));
                     WorldBoxes.line(ctx, from, box.getCenter(), color, 2.0F, true);
                  }
               }
            } catch (Throwable ignored) {
            }
         });
      }

      @Override
      public Screen createSettingsScreen(Screen parent) {
         return new OptsScreen(parent, this, s -> s.toggle("alert", "Alert when it drops", true).toggle("tracer", "Tracer", true).color("color", "Color", 0xFF55FFFF));
      }
   }

   /** Hide Witherborn: hides the small wither from the wither armor set bonus (render only). */
   public static final class HideWitherborn extends Feature {
      public static final HideWitherborn INSTANCE = new HideWitherborn();
      /** Hypixel freezes the armor's wither in its spawn animation at this value; real bosses never have it. */
      private static final int SMALL = 800;

      private HideWitherborn() {
         super("hidewitherborn", "Hide Witherborn", "Hides the small wither from Necron, Storm, Goldor and Maxor armor", Category.DUNGEONS, false);
      }

      @Override
      public String icon() {
         return "☠";
      }

      @Override
      public int iconColor() {
         return 0xFFADB5BD;
      }

      @Override
      public void init() {
      }

      public static boolean hide(Entity e) {
         return e instanceof WitherBoss w && w.getInvulnerableTicks() == SMALL && INSTANCE.isEnabled();
      }
   }
}
