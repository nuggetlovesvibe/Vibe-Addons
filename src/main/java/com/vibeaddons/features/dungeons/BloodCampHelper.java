package com.vibeaddons.features.dungeons;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.DungeonScan;
import com.vibeaddons.features.dungeons.map.RoomDb;
import com.mojang.authlib.properties.Property;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Blood Camp Helper: where and when each blood mob lands, a countdown to the Watcher's first move with a "Kill Mobs"
 * title, and a highlight on the mobs that are already down.
 *
 * <p>The Watcher sends each mob out as a floating head that flies in a straight line for a fixed distance and time, so
 * its first steps give away the landing spot. Flight distances, times, move times per floor and head textures are the
 * values used by NoammAddons (https://github.com/Noamm9/NoammAddons, GPL-3.0) and Odin (BSD-3-Clause).
 */
public final class BloodCampHelper extends Feature {
   public static final BloodCampHelper INSTANCE = new BloodCampHelper();
   private static final String ID = "bloodcamp";
   private static final String WATCHER = "[BOSS] The Watcher: ";
   private static final String FIRST_WAVE_OVER = WATCHER + "Let's see how you can handle this.";
   private static final String ALL_DEAD = WATCHER + "You have proven yourself. You may pass.";
   /** Everything the Watcher can say when the blood room opens. */
   private static final Set<String> OPEN = Set.of("Congratulations, you made it through the Entrance.", "Ah, you've finally arrived.", "Ah, we meet again...",
      "So you made it this far... interesting.", "You've managed to scratch and claw your way here, eh?", "I'm starting to get tired of seeing you around here...",
      "Oh.. hello?", "Things feel a little more roomy now, eh?");
   /** Server ticks from opening blood to the Watcher moving, by floor. */
   private static final int[] MOVE_TICKS = {480, 580, 500, 500, 500, 470, 470, 420};
   private static final int FLIGHT_TICKS = 38;
   /** The first wave hangs in the air this much longer. */
   private static final int FIRST_WAVE_EXTRA = 40;
   private static final double FLIGHT = 11.9;
   private static final double FIRST_WAVE_FLIGHT = 16.1;
   private static final Pattern TEXTURE = Pattern.compile("texture/([0-9a-f]+)");
   private static final Set<String> HEADS = Set.of("5a79860aca799407c0faa10b1bbcf42998fad4ebcf31d7a214180826b4ac94e1",
      "4774871190c878c9a2c4496c1e10257c6c4ea13807d72c15d7ac6ab3a7a9a8dc", "f4624a9a8c69ca204504abb043d47456cd9b09749a36357462303f276a229d4",
      "c919e5b8d56f062a21d224de14af771e2f55d09b59e7b099d09daa57540b79cf", "a89f6303af85877610912dc04b8b1e89724752f0a7eea05ab6547e228179c06f",
      "67237eddaebdbbdaacfa912885560ccdc65da93b4c3d513532868ec23bb5b448", "ff184c19e725623d32828a0a4e741e86f135ac63dbc828ff3c8468338f3683b",
      "5cccd53f5191c29a9dc8f0170fbdc4e59e66476aae33de27b468f1de1b7cf3b2", "b5ba76e02cab72fa7d8ac54ceec849976ab0b00a01068d68c266766bf70c3997",
      "aa23c8cde2943c84249de8351bc3540be5f8afaaba8b2cb032fc5acad78a269b", "9171f35b8f508142bd8c65417d0f324153ab9147739ee4d10dea733cc80eaa20",
      "7d12b2ade413a6cd7cca3c95e961ba9f0ae7165fa41fc7b5d5f094a01240c609", "96c3e31cfc66733275c42fcfb5d9a44342d643b55cd14c9c77d273a2352",
      "8421ba5b8e3573ef97beb5b40e15d15b20f30631c4c5330c3deda3047df0e92", "ad22772f769045fdc5be819ad68b01a97ac04c60886d2ca7afee39b282f7a383",
      "ad67f97d7f821729beb34a82c3f13592b40439fe5248e72576fde7aa180bf77", "fb3973a752b24a2f3abb003427f6dbe6ca3a61db0a1bcf351c6eab27ec27e50",
      "12716ecbf5b8da00b05f316ec6af61e8bd02805b21eb8e440151468dc656549c", "3260325171a7ba8460830c0eea515c757a665e5b16a14207ba1a3182752bee87",
      "62d8fd3aa5617b1dac0aae9c81f6dd70ad93a59942f460d27e4d55a5cb8918e8", "56fc854bb84cf4b7697297973e02b79bc10698460b51a639c60e5e417734e11",
      "7de7bbbdf22bfe17980d4e20687e386f11d59ee1db6f8b4762391b79a5ac532d", "c1007c5b7114abec734206d4fc613da4f3a0e99f71ff949cedadc99079135a0b");

   private static final class Flying {
      final Entity entity;
      Vec3 from;
      /** Server tick the head started moving, -1 while it still hangs at the Watcher. */
      long started = -1L;
      boolean firstWave;
      Vec3 landing;

      Flying(Entity entity, Vec3 from) {
         this.entity = entity;
         this.from = from;
      }

      long ticksLeft() {
         return FLIGHT_TICKS + (this.firstWave ? FIRST_WAVE_EXTRA : 0) - (F7.serverTicks() - this.started);
      }
   }

   private final List<Entity> mobs = new ArrayList<>();
   private final Map<Integer, Flying> flying = new HashMap<>();
   /** Armor stands already checked and not a blood mob's head. */
   private final Set<Integer> other = new HashSet<>();
   private Object level;
   private boolean open;
   private boolean done;
   private boolean firstWave = true;
   private long moveAt = -1L;

   private BloodCampHelper() {
      super(ID, "Blood Camp Helper", "Shows where and when blood mobs land, a kill timer and a Kill Mobs title, and highlights the mobs", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "♨";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
   }

   /** Landing spot of a head that started at from and is now at now. */
   static Vec3 landing(Vec3 from, Vec3 now, boolean firstWave) {
      Vec3 d = now.subtract(from);
      return d.lengthSqr() < 1.0E-6 ? null : from.add(d.normalize().scale(firstWave ? FIRST_WAVE_FLIGHT : FLIGHT));
   }

   /** Hash in the texture URL of a base64 skin value, or "". */
   static String textureHash(String base64) {
      try {
         Matcher m = TEXTURE.matcher(new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8));
         return m.find() ? m.group(1) : "";
      } catch (IllegalArgumentException e) {
         return "";
      }
   }

   private static boolean isBloodHead(ItemStack head) {
      ResolvableProfile profile = head.get(DataComponents.PROFILE);
      if (profile == null) {
         return false;
      }
      Collection<Property> props = profile.partialProfile().properties().get("textures");
      return !props.isEmpty() && HEADS.contains(textureHash(props.iterator().next().value()));
   }

   private void reset() {
      this.mobs.clear();
      this.flying.clear();
      this.other.clear();
      this.open = false;
      this.done = false;
      this.firstWave = true;
      this.moveAt = -1L;
   }

   @Override
   public void init() {
      Cfg.get();
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !Dungeon.inDungeon()) {
            return;
         }
         String s = Skyblock.strip(msg.getString()).trim();
         if (!s.startsWith(WATCHER)) {
            return;
         }
         if (s.equals(FIRST_WAVE_OVER)) {
            this.firstWave = false;
         } else if (s.equals(ALL_DEAD)) {
            this.done = true;
            this.moveAt = -1L;
         } else if (!this.open && OPEN.contains(s.substring(WATCHER.length()))) {
            this.open = true;
            this.moveAt = F7.serverTicks() + MOVE_TICKS[Math.clamp(Dungeon.floor(), 0, 7)];
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         try {
            this.tick(mc);
         } catch (Throwable ignored) {
         }
      });
      TextHud.register("Blood Kill Timer", "bloodcamp_timer", () -> Cfg.get().timer, new HudPos(0.46F, 0.42F), () -> this.isEnabled() && Opts.b(ID, "timer", true),
         () -> Cfg.get().save(), () -> true, () -> 60, preview -> {
            long left = preview ? 84L : this.moveAt - F7.serverTicks();
            if (!preview && (this.moveAt < 0L || left <= 0L || !Dungeon.inClear() || !atBlood())) {
               return List.of();
            }
            return List.of("§cKill mobs in §f" + seconds(left));
         });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         if (!this.isEnabled() || this.mobs.isEmpty() && this.flying.isEmpty()) {
            return;
         }
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   /** Whether you're camping: near the blood room, or anywhere while the scan hasn't found it or the option is off. */
   private static boolean atBlood() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || !Opts.b(ID, "near", true)) {
         return true;
      }
      for (DungeonScan.Unique u : DungeonScan.uniques()) {
         if (u.data != null && u.data.type() == RoomDb.Type.BLOOD && u.main != null) {
            return Math.abs(mc.player.getX() - u.main.x) < 40 && Math.abs(mc.player.getZ() - u.main.z) < 40;
         }
      }
      return true;
   }

   private static String seconds(long ticks) {
      return String.format(Locale.ROOT, "%.1fs", Math.max(0L, ticks) / 20.0);
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.reset();
      }
      if (mc.level == null || mc.player == null || !this.isEnabled() || this.done || !Dungeon.inClear()) {
         this.mobs.clear();
         this.flying.clear();
         return;
      }
      if (this.moveAt > 0L && F7.serverTicks() >= this.moveAt) {
         this.moveAt = -1L;
         if (Opts.b(ID, "title", true) && atBlood()) {
            HudMessage.show("§c§lKILL MOBS!", 2000L);
            F7Helpers.ping();
         }
      }
      if (Opts.b(ID, "predict", true)) {
         this.trackHeads(mc);
      } else {
         this.flying.clear();
      }
      if (mc.player.tickCount % 3 == 0) {
         this.findMobs(mc);
      }
   }

   private void trackHeads(Minecraft mc) {
      DungeonScan.Unique here = DungeonScan.currentRoom;
      if (!this.open && (here == null || here.data == null || here.data.type() != RoomDb.Type.BLOOD)) {
         return;
      }
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand a) || this.flying.containsKey(e.getId()) || this.other.contains(e.getId())) {
            continue;
         }
         ItemStack head = a.getItemBySlot(EquipmentSlot.HEAD);
         if (head.isEmpty()) {
            continue; // its equipment may still be on the way
         }
         if (head.is(Items.PLAYER_HEAD) && isBloodHead(head)) {
            this.flying.put(e.getId(), new Flying(e, e.getPositionCodec().getBase()));
         } else {
            this.other.add(e.getId());
         }
      }
      this.flying.values().removeIf(f -> f.entity.isRemoved());
      for (Flying f : this.flying.values()) {
         // The position the server last sent, not the smoothed one on screen.
         Vec3 now = f.entity.getPositionCodec().getBase();
         if (f.started < 0L) {
            double dx = now.x - f.from.x;
            double dz = now.z - f.from.z;
            if (dx * dx + dz * dz < 1.0E-6) {
               f.from = now;
               continue;
            }
            f.started = F7.serverTicks();
            f.firstWave = this.firstWave;
         }
         f.landing = landing(f.from, now, f.firstWave);
      }
   }

   private void findMobs(Minecraft mc) {
      this.mobs.clear();
      for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(40), x -> x instanceof Zombie && x.isAlive())) {
         DungeonScan.Unique room = DungeonScan.roomAt(e.getX(), e.getZ());
         // Until the room scan knows better, any zombie near you may be a blood mob.
         if (room == null || room.data == null || room.data.type() == RoomDb.Type.BLOOD) {
            this.mobs.add(e);
         }
      }
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         return;
      }
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      int landColor = 0xFF000000 | Opts.color(ID, "landcolor", 0xFFFF55FF);
      for (Flying f : this.flying.values()) {
         if (f.landing == null || f.entity.isRemoved()) {
            continue;
         }
         long left = f.ticksLeft();
         Vec3 at = f.landing.add(0, 2, 0);
         WorldBoxes.outline(ctx, new AABB(at.x - 0.5, at.y - 0.5, at.z - 0.5, at.x + 0.5, at.y + 0.5, at.z + 0.5), landColor, 2.5F, true);
         WorldBoxes.line(ctx, f.entity.getPosition(pt).add(0, 2, 0), at, landColor, 1.5F, true);
         WorldBoxes.text(ctx, at.add(0, 0.9, 0), (left <= 10 ? "§c" : left <= 30 ? "§6" : "§a") + seconds(left), 1.6F, true);
      }
      int color = Opts.color(ID, "color", 0xFFFF5555);
      Entity nearest = null;
      double best = Double.MAX_VALUE;
      for (Entity e : this.mobs) {
         if (e.isRemoved()) {
            continue;
         }
         WorldBoxes.outline(ctx, e.getBoundingBox().move(e.getPosition(pt).subtract(e.position())), color, 2.0F, true);
         double d = e.distanceToSqr(mc.player);
         if (d < best) {
            best = d;
            nearest = e;
         }
      }
      if (nearest != null && Opts.b(ID, "tracer", true)) {
         WorldBoxes.line(ctx, mc.player.getEyePosition(pt), nearest.getPosition(pt).add(0, nearest.getBbHeight() / 2, 0), color, 1.5F, true);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .header("Spawns")
         .toggle("predict", "Show where and when mobs land", true)
         .color("landcolor", "Landing color", 0xFFFF55FF)
         .toggle("timer", "Kill timer", true)
         .toggle("title", "Kill Mobs title", true)
         .toggle("near", "Timer and title only near blood", true)
         .header("Mobs")
         .toggle("tracer", "Tracer to nearest", true)
         .color("color", "Color", 0xFFFF5555));
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos timer = new HudPos(0.46F, 0.42F);

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("bloodcamp", Cfg.class, Cfg::new);
            if (instance.timer == null) {
               instance.timer = new Cfg().timer;
            }
         }
         return instance;
      }

      void save() {
         JsonConfig.save("bloodcamp", this);
      }
   }
}
