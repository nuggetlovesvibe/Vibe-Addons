package com.vibeaddons.features.partyslayer;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Party Slayer Alert: when a party member (or anyone on your list) spawns a slayer boss near you, pops a bubble
 * notification and draws a tracer and box to the boss, so you can help with the boss you're trading.
 */
public final class PartySlayer extends Feature {
   public static final PartySlayer INSTANCE = new PartySlayer();
   private static final Pattern SPAWNED_BY = Pattern.compile("Spawned by:\\s*(?:\\[[^]]+]\\s*)?(\\w{1,16})");
   /** "Boss ([IVX]+)" per boss name, compiled on first use instead of on every name-tag check. */
   private static final java.util.Map<String, Pattern> TIER = new java.util.concurrent.ConcurrentHashMap<>();
   /** extraNames split once per edit instead of once per tag per scan. */
   private static String extraSplitFor;
   private static String[] extraSplit = new String[0];
   private static final String[] BOSSES = {
      "Revenant Horror", "Atoned Horror", "Tarantula Broodfather", "Conjoined Brood", "Sven Packmaster", "Voidgloom Seraph",
      "Inferno Demonlord", "Riftstalker Bloodfiend", "Bloodfiend"
   };

   static final class Boss {
      final int standId;
      final String owner;
      String name;
      Entity mob;
      Vec3 last;

      Boss(int standId, String owner) {
         this.standId = standId;
         this.owner = owner;
      }
   }

   private final Map<Integer, Boss> bosses = new HashMap<>();
   private final Set<Integer> announced = new HashSet<>();
   private final Set<Integer> debugged = new HashSet<>();
   static final String[] WHOSE = {"Mine + party", "Party only", "Everyone's"};
   static final int WHOSE_ME_AND_PARTY = 0;
   static final int WHOSE_PARTY = 1;
   static final int WHOSE_EVERYONE = 2;
   private final Bubble bubble = new Bubble("☠", () -> c().bubble, () -> c().bubblePos);

   private PartySlayer() {
      super("partyslayer", "Party Slayer Alert", "ESP, tracer and bubble for your and your party's slayer bosses", Category.SLAYERS, false);
   }

   @Override
   public String icon() {
      return "☠";
   }

   @Override
   public int iconColor() {
      return 0xFFFF5555;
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
      HudPos bdef = new HudPos();
      bdef.copy(new Config().bubblePos);
      this.bubble.register("Party Slayer Bubble", "party_slayer_bubble", () -> this.isEnabled() && c().bubbleOn, () -> c().save(),
         "Steve's boss spawned!", "Revenant Horror V", bdef);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         PartyTracker.wanted = this.isEnabled() && c().whose != WHOSE_EVERYONE;
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.bosses.clear();
            return;
         }
         if (mc.player.tickCount % 5 == 0) {
            this.scan(mc);
         }
      });
      LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
         try {
            this.render(ctx);
         } catch (Throwable ignored) {
         }
      });
   }

   private boolean tracked(String name, String self) {
      Config c = c();
      if (c.whose == WHOSE_EVERYONE) {
         return true;
      }
      if (name.equalsIgnoreCase(self)) {
         return c.whose == WHOSE_ME_AND_PARTY;
      }
      for (String m : PartyTracker.MEMBERS) {
         if (m.equalsIgnoreCase(name)) {
            return true;
         }
      }
      if (!c.extraNames.equals(extraSplitFor)) {
         extraSplit = c.extraNames.split("[,\\s]+");
         extraSplitFor = c.extraNames;
      }
      for (String n : extraSplit) {
         if (!n.isEmpty() && n.equalsIgnoreCase(name)) {
            return true;
         }
      }
      return false;
   }

   /** Name-tag text of an entity: armor stand names, or text displays (newer servers use those for tags). */
   private static String tagText(Entity e) {
      try {
         if (e instanceof ArmorStand s && s.hasCustomName()) {
            return Skyblock.strip(s.getName().getString());
         }
         if (e instanceof Display.TextDisplay t && t.textRenderState() != null) {
            return Skyblock.strip(t.textRenderState().text().getString());
         }
         if (e.hasCustomName() && e.isCustomNameVisible()) {
            return Skyblock.strip(e.getCustomName().getString());
         }
      } catch (Throwable ignored) {
      }
      return null;
   }

   private void scan(Minecraft mc) {
      String self = mc.player.getName().getString();
      Set<Integer> alive = new HashSet<>();
      List<Entity> tags = new ArrayList<>();
      List<String> texts = new ArrayList<>();
      for (Entity e : mc.level.entitiesForRendering()) {
         String t = tagText(e);
         if (t != null && !t.isEmpty()) {
            tags.add(e);
            texts.add(t);
         }
      }
      for (int i = 0; i < tags.size(); i++) {
         Matcher m = SPAWNED_BY.matcher(texts.get(i));
         if (!m.find()) {
            continue;
         }
         Entity s = tags.get(i);
         String owner = m.group(1);
         boolean track = this.tracked(owner, self);
         if (c().debug && this.debugged.add(s.getId())) {
            mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§d[Party Slayer] §7found boss of §f" + owner
               + (track ? " §a(tracked)" : " §c(not tracked, party: " + (PartyTracker.MEMBERS.isEmpty() ? "empty, type /p list" : String.join(", ", PartyTracker.MEMBERS)) + ")")));
         }
         if (!track) {
            continue;
         }
         alive.add(s.getId());
         Boss b = this.bosses.computeIfAbsent(s.getId(), id -> new Boss(id, owner));
         if (b.name == null) {
            b.name = bossName(tags, texts, s);
         }
         if (b.mob == null || b.mob.isRemoved()) {
            b.mob = findMob(mc, s);
         }
         b.last = s.position();
         if (this.announced.add(s.getId())) {
            this.announce(b);
         }
      }
      this.bosses.keySet().retainAll(alive);
      if (this.announced.size() > 256) {
         this.announced.retainAll(alive);
      }
      if (this.debugged.size() > 256) {
         this.debugged.clear();
      }
   }

   /** The boss name tag sits just above the "Spawned by" tag. */
   private static String bossName(List<Entity> tags, List<String> texts, Entity spawnedBy) {
      String best = null;
      for (int i = 0; i < tags.size(); i++) {
         Entity o = tags.get(i);
         if (o == spawnedBy) {
            continue;
         }
         double dx = o.getX() - spawnedBy.getX();
         double dz = o.getZ() - spawnedBy.getZ();
         double dy = o.getY() - spawnedBy.getY();
         if (dx * dx + dz * dz < 2.0 && dy > -0.5 && dy < 2.0) {
            String n = texts.get(i);
            for (String b : BOSSES) {
               if (n.contains(b)) {
                  Matcher tier = TIER.computeIfAbsent(b, k -> Pattern.compile(Pattern.quote(k) + " ([IVX]+)")).matcher(n);
                  return tier.find() ? b + " " + tier.group(1) : b;
               }
            }
         }
      }
      return best;
   }

   /** The boss mob itself: the nearest non-armor-stand creature just below the name tags. */
   private static Entity findMob(Minecraft mc, Entity tag) {
      Entity best = null;
      double bestD = 9.0;
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof LivingEntity) || e instanceof ArmorStand || e instanceof net.minecraft.world.entity.player.Player || e.isRemoved()) {
            continue;
         }
         double dx = e.getX() - tag.getX();
         double dz = e.getZ() - tag.getZ();
         double dy = tag.getY() - e.getY();
         if (dy < -1.0 || dy > 4.0) {
            continue;
         }
         double d = dx * dx + dz * dz;
         if (d < bestD) {
            bestD = d;
            best = e;
         }
      }
      return best;
   }

   private void announce(Boss b) {
      Config c = c();
      String boss = b.name == null ? "Slayer boss" : b.name;
      if (c.bubbleOn) {
         this.bubble.show(b.owner + "'s boss spawned!", boss);
      }
      if (c.sound) {
         Minecraft mc = Minecraft.getInstance();
         mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.8F));
      }
   }

   private void render(LevelRenderContext ctx) {
      Minecraft mc = Minecraft.getInstance();
      Config c = c();
      if (!this.isEnabled() || (!c.tracer && !c.box) || mc.player == null || this.bosses.isEmpty()) {
         return;
      }
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      int argb = 0xFF000000 | Colors.argb(c.color) & 0xFFFFFF;
      Vec3 eye = mc.player.getEyePosition(pt);
      Vec3 start = eye.add(mc.player.getViewVector(pt).scale(0.6));
      for (Boss b : this.bosses.values()) {
         AABB box;
         Vec3 target;
         if (b.mob != null && !b.mob.isRemoved()) {
            Vec3 p = b.mob.getPosition(pt);
            box = b.mob.getBoundingBox().move(p.subtract(b.mob.position()));
            target = box.getCenter();
         } else if (b.last != null) {
            target = b.last.add(0.0, -1.5, 0.0);
            box = new AABB(target.add(-0.4, -0.9, -0.4), target.add(0.4, 0.9, 0.4));
         } else {
            continue;
         }
         if (c.tracer) {
            WorldBoxes.line(ctx, start, target, argb, c.lineWidth, true);
         }
         if (c.box) {
            WorldBoxes.outline(ctx, box, argb, c.lineWidth, true);
         }
      }
   }

   static void test() {
      INSTANCE.bubble.show("Steve's boss spawned!", "Revenant Horror V");
      if (c().sound) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.8F));
      }
   }

   public static final class Config {
      private static Config instance;
      /** 0 = mine + party, 1 = party only, 2 = everyone's. */
      public int whose = 0;
      public String extraNames = "";
      public boolean debug = false;
      public boolean bubbleOn = true;
      public boolean sound = true;
      public boolean tracer = true;
      public boolean box = true;
      public int color = 12;
      public float lineWidth = 2.0F;
      public Bubble.Style bubble = defaultStyle();
      public HudPos bubblePos = new HudPos(0.42F, 0.12F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.titleColor = 12;
         s.subColor = 15;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("partyslayer", Config.class, Config::new);
            if (instance.bubble == null) instance.bubble = defaultStyle();
            if (instance.bubblePos == null) instance.bubblePos = new Config().bubblePos;
            if (instance.extraNames == null) instance.extraNames = "";
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("partyslayer", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Party Slayer Alert", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("Whose bosses"));
         this.rows.add(new Dropdown("Whose bosses", WHOSE, () -> c.whose, v -> c.whose = v));
         this.rows.add(new TextInput("Extra names", "Name1, Name2", 200, () -> c.extraNames, v -> c.extraNames = v));
         this.rows.add(new Link("Party right now", () -> PartyTracker.MEMBERS.isEmpty() ? "none (type /p list)" : String.join(", ", PartyTracker.MEMBERS), () -> null));
         this.rows.add(new Header("Tracer"));
         this.rows.add(new Toggle("Tracer line", () -> c.tracer, v -> c.tracer = v));
         this.rows.add(new Toggle("Box around boss", () -> c.box, v -> c.box = v));
         this.rows.add(new ColorPicker("Colour", () -> c.color, v -> c.color = v));
         this.rows.add(new Slider("Line width", 0.5, 6.0, 0.5, () -> c.lineWidth, v -> c.lineWidth = (float)v, v -> String.format("%.1f", v)));
         this.rows.add(new Header("Notification"));
         this.rows.add(new Toggle("Bubble notification", () -> c.bubbleOn, v -> c.bubbleOn = v));
         this.rows.add(new Toggle("Sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new com.vibeaddons.core.hud.HudEditorScreen(this)));
         this.rows.add(new Link("Test notification", () -> "Test", () -> {
            PartySlayer.test();
            return null;
         }));
         Bubble.rows(this, this.rows, c.bubble);
         this.rows.add(new Header("Troubleshooting"));
         this.rows.add(new Toggle("Say in chat when a boss tag is found", () -> c.debug, v -> c.debug = v));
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
