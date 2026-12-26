package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.SafeEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Big Party Names: dungeon teammates' names, large, through walls and the same size on screen at any distance. */
public final class BigNames extends Feature {
   public static final BigNames INSTANCE = new BigNames();
   private static final String ID = "bigpartynames";
   private static final double DEFAULT_SIZE = 2.5;
   /** Closer than this the name stops shrinking in the world, so it doesn't sink into the player's head. */
   private static final double NEAR = 5.0;

   private BigNames() {
      super(ID, "Big Party Names", "Shows your dungeon party's names big and through walls, the same size however far away they are", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "A";
   }

   @Override
   public void init() {
      SafeEvents.COLLECT_SUBMITS.register(ctx -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null || mc.player == null || !active()) {
            return;
         }
         Vec3 cam = ctx.levelState().cameraRenderState.pos;
         float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double size = Opts.n(ID, "size", DEFAULT_SIZE);
         boolean classColor = Opts.b(ID, "classcolor", true);
         boolean distance = Opts.b(ID, "distance", false);
         // Teammate Highlight writes the class right above the head: sit on top of it.
         double gap = PickedHelpers.Teammates.INSTANCE.isEnabled() ? 1.0 : 0.4;
         for (Player p : mc.level.players()) {
            Dungeon.Teammate t = teammate(p);
            if (t == null) {
               continue;
            }
            Vec3 head = p.getPosition(pt).add(0.0, p.getBbHeight() + gap, 0.0);
            double dist = head.distanceTo(cam);
            float scale = scale(size, dist);
            int rgb = classColor ? Dungeon.classColor(t.clazz()) & 0xFFFFFF : 0xFFFFFF;
            String text = distance ? t.name() + " §7" + Math.round(dist) + "m" : t.name();
            // Text hangs down from its anchor, so raise it by its own height.
            WorldBoxes.text(ctx, head.add(0.0, 9 * 0.025 * scale, 0.0), text, rgb, scale, true);
         }
      });
   }

   /** World scale that keeps the name as large on screen as a nametag of this size seen from 10 blocks. */
   static float scale(double size, double distance) {
      return (float)(size * Math.max(distance, NEAR) / 10.0);
   }

   private static boolean active() {
      return INSTANCE.isEnabled() && Dungeon.inDungeon() && (!Opts.b(ID, "boss", false) || Dungeon.inBoss());
   }

   /** The living teammate this player is, or null (yourself, NPCs, ghosts). */
   private static Dungeon.Teammate teammate(Player p) {
      if (p == Minecraft.getInstance().player) {
         return null;
      }
      Dungeon.Teammate t = Dungeon.teammate(p.getGameProfile().name());
      return t == null || t.dead() ? null : t;
   }

   /** True when the big name replaces this entity's normal nametag. Render-only. */
   public static boolean hidesTag(Entity e) {
      try {
         return e instanceof Player p && active() && Opts.b(ID, "hidenormal", true) && teammate(p) != null;
      } catch (Throwable t) {
         return false;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .slider("size", "Name size", 1.0, 6.0, 0.25, DEFAULT_SIZE, v -> String.format(java.util.Locale.ROOT, "%.2fx", v))
         .toggle("boss", "Only in boss fights", false)
         .toggle("classcolor", "Class colours", true)
         .toggle("distance", "Show distance", false)
         .toggle("hidenormal", "Hide their normal nametag", true));
   }
}
