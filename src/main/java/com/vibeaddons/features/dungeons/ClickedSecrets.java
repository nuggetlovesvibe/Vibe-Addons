package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.SecretEvents;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;

/** Clicked Secrets: a box and a chime on every secret you get, and a red box on chests that are locked. */
public final class ClickedSecrets extends Feature {
   public static final ClickedSecrets INSTANCE = new ClickedSecrets();
   private static final String ID = "clickedsecrets";
   private static final String[] SOUNDS = {"Pling", "Experience orb", "Bell", "Chime", "Blaze hurt"};

   private static final class Mark {
      final BlockPos pos;
      final long at = System.currentTimeMillis();
      boolean locked;

      Mark(BlockPos pos) {
         this.pos = pos;
      }
   }

   private final List<Mark> marks = new ArrayList<>();
   /** Blocks already collected this run: clicking them again isn't a new secret. */
   private final Set<BlockPos> done = new HashSet<>();
   private Object level;
   private long lastChime;

   private ClickedSecrets() {
      super(ID, "Clicked Secrets", "Box and chime on every secret you collect, red box when the chest is locked", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "✧";
   }

   @Override
   public int iconColor() {
      return 0xFFFFD43B;
   }

   @Override
   public void init() {
      SecretEvents.listen((kind, pos) -> {
         if (!this.isEnabled() || kind == SecretEvents.Kind.LEVER && !Opts.b(ID, "levers", true)) {
            return;
         }
         if (kind != SecretEvents.Kind.ITEM && kind != SecretEvents.Kind.BAT && !this.done.add(pos)) {
            return;
         }
         this.marks.add(new Mark(pos));
         this.chime();
      });
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && !this.marks.isEmpty() && Skyblock.strip(msg.getString()).trim().equals("That chest is locked!")) {
            Mark last = this.marks.getLast();
            last.locked = true;
            this.done.remove(last.pos);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (mc.level != this.level) {
            this.level = mc.level;
            this.marks.clear();
            this.done.clear();
         }
         if (!this.marks.isEmpty()) {
            long cut = System.currentTimeMillis() - Math.round(Opts.n(ID, "time", 5.0) * 1000.0);
            this.marks.removeIf(m -> m.at < cut);
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (this.marks.isEmpty() || !this.isEnabled() || !Opts.b(ID, "box", true) || !Dungeon.inDungeon()) {
            return;
         }
         try {
            boolean walls = Opts.b(ID, "walls", false);
            for (Mark m : this.marks) {
               int rgb = (m.locked ? Opts.color(ID, "lockedcolor", 0xFFFF5555) : Opts.color(ID, "color", 0xFFFFAA00)) & 0xFFFFFF;
               AABB box = new AABB(m.pos);
               WorldBoxes.filled(ctx, box, 0x50000000 | rgb, walls);
               WorldBoxes.outline(ctx, box, 0xFF000000 | rgb, 2.0F, walls);
            }
         } catch (Throwable ignored) {
         }
      });
   }

   private void chime() {
      long now = System.currentTimeMillis();
      if (!Opts.b(ID, "sound", true) || now - this.lastChime < 50L) {
         return;
      }
      this.lastChime = now;
      SoundEvent s = switch (Opts.i(ID, "soundtype", 0)) {
         case 1 -> SoundEvents.EXPERIENCE_ORB_PICKUP;
         case 2 -> SoundEvents.NOTE_BLOCK_BELL.value();
         case 3 -> SoundEvents.NOTE_BLOCK_CHIME.value();
         case 4 -> SoundEvents.BLAZE_HURT;
         default -> SoundEvents.NOTE_BLOCK_PLING.value();
      };
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, (float)Opts.n(ID, "pitch", 1.6), (float)Opts.n(ID, "volume", 0.7)));
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Box")
         .toggle("box", "Show box", true)
         .slider("time", "Stay for", 1, 30, 0.5, 5, v -> String.format(Locale.ROOT, "%.1fs", v))
         .toggle("walls", "Through walls", false)
         .toggle("levers", "Count levers", true)
         .color("color", "Color", 0xFFFFAA00)
         .color("lockedcolor", "Locked chest color", 0xFFFF5555)
         .header("Chime")
         .toggle("sound", "Play a chime", true)
         .dropdown("soundtype", "Sound", SOUNDS, 0)
         .slider("volume", "Volume", 0.1, 1, 0.1, 0.7, v -> Math.round(v * 100) + "%")
         .slider("pitch", "Pitch", 0.5, 2, 0.1, 1.6, v -> String.format(Locale.ROOT, "%.1f", v)));
   }
}
