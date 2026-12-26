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
import net.minecraft.network.chat.Component;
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
         boolean showClass = Opts.b(ID, "class", true);
         boolean health = Opts.b(ID, "health", true);
         // Teammate Highlight writes the class right above the head (unless the big one replaces it): sit on top of it.
         double gap = PickedHelpers.Teammates.INSTANCE.isEnabled() && !showClass ? 1.0 : 0.4;
         for (Player p : mc.level.players()) {
            Dungeon.Teammate t = teammate(p);
            if (t == null) {
               continue;
            }
            Vec3 at = p.getPosition(pt).add(0.0, p.getBbHeight() + gap, 0.0);
            double dist = at.distanceTo(cam);
            float scale = scale(size, dist);
            int cls = classRgb(t.clazz());
            int rgb = classColor ? cls : 0xFFFFFF;
            String text = distance ? t.name() + " §7" + Math.round(dist) + "m" : t.name();
            // Lines stack up from the head. Text hangs down from its anchor, so each is raised by its own height.
            double line = 10 * 0.025 * scale;
            Component hp = health ? p.belowNameDisplay() : null;
            if (hp != null) {
               at = at.add(0.0, line, 0.0);
               WorldBoxes.text(ctx, at, hp, 0xFFFFFF, scale, true);
            }
            at = at.add(0.0, line, 0.0);
            WorldBoxes.text(ctx, at, text, rgb, scale, true);
            if (showClass && !t.clazz().isEmpty()) {
               WorldBoxes.text(ctx, at.add(0.0, line, 0.0), t.clazz(), cls, scale, true);
            }
         }
      });
   }

   /** World scale that keeps the name as large on screen as a nametag of this size seen from 10 blocks. */
   static float scale(double size, double distance) {
      return (float)(size * Math.max(distance, NEAR) / 10.0);
   }

   /** Name colours: Archer and Berserk are both red, light and deep. */
   static int classRgb(String clazz) {
      return switch (clazz == null ? "" : clazz) {
         case "Archer" -> 0xFF5555;
         case "Berserk" -> 0xD81010;
         case "Healer" -> 0xFF69C8;
         case "Mage" -> 0x4D9BFF;
         case "Tank" -> 0x55FF55;
         default -> 0xAAAAAA;
      };
   }

   /** True when the class name is drawn big, so Teammate Highlight leaves its own class text out. */
   static boolean showsClass() {
      return active() && Opts.b(ID, "class", true);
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
         .toggle("class", "Class above the name", true)
         .toggle("health", "Health under the name", true)
         .toggle("classcolor", "Class colours", true)
         .toggle("distance", "Show distance", false)
         .toggle("hidenormal", "Hide their normal nametag", true));
   }
}
