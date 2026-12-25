package com.vibeaddons.features.dps;

import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudEditorScreen;
import com.vibeaddons.core.hud.HudLayout;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.HudStyle;
import com.vibeaddons.core.hud.PosElement;
import com.vibeaddons.core.ui.Colors;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.PacketHooks;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.compactdamage.CompactDamage;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * DPS Meter: adds up your damage numbers (SkyBlock shows each hit as a floating armor stand) and shows damage per second
 * over a rolling window, your highest single hit, plus peak and total for the current fight.
 *
 * <p>With "Only my damage" on, a damage number counts only if it pops up close to, and right after, something you did:
 * a mob you hit, where one of your arrows landed, a Ferocity proc on a mob you hit, or around you right after you used an
 * ability. Other players' numbers outside those moments are ignored (one hitting your exact mob at the same instant can
 * still slip through).
 */
public final class DpsMeter extends Feature {
   public static final DpsMeter INSTANCE = new DpsMeter();
   /** A damage tag once symbols are removed: "1,234", "12.5k", "1.2M". */
   private static final Pattern NUMBER = Pattern.compile("^([\\d,]+(?:\\.\\d+)?)([kKmMbBtT]?)$");
   static final String[] STYLES = {"Bubble", "Simple"};

   private record Hit(long at, double dmg) {
   }

   /** Something you did that a damage number may come from: a spot (or a mob), a time and how far numbers can pop. */
   private record Anchor(Entity mob, Vec3 pos, long at, double radius) {
      Vec3 where() {
         return this.mob != null && !this.mob.isRemoved() ? this.mob.position() : this.pos;
      }
   }

   private final ArrayDeque<Anchor> anchors = new ArrayDeque<>();
   /** Mobs you hit recently, by entity id → last hit time (for Ferocity procs). */
   private final Map<Integer, Long> targets = new HashMap<>();
   /** Your arrows in flight: entity → last position. */
   private final Map<Entity, Vec3> arrows = new HashMap<>();
   private long lastShot;
   private boolean prevAttackDown;
   private double lastSingle;

   private final ArrayDeque<Hit> hits = new ArrayDeque<>();
   private final Set<Integer> seen = new HashSet<>();
   private long fightStart = -1L;
   private long lastHit;
   private double total;
   private double peak;

   private DpsMeter() {
      super("dps", "DPS Meter", "Shows your damage per second from the damage numbers around you", Category.COMBAT, false);
   }

   @Override
   public String icon() {
      return "⚔";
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
      HudPos def = new HudPos();
      def.copy(new Config().pos);
      HudLayout.register(new PosElement("DPS Meter", () -> c().pos, def, () -> this.size(true)[0], () -> this.size(true)[1],
         g -> this.draw(g, true), () -> c().save(), () -> this.isEnabled()));
      HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, VibeAddons.id("dps_meter"), (g, delta) -> {
         Minecraft mc = Minecraft.getInstance();
         if (!this.isEnabled() || mc.player == null || mc.gui.screen() instanceof HudEditorScreen) {
            return;
         }
         if (c().hideOutOfCombat && (this.fightStart < 0L || System.currentTimeMillis() - this.lastHit > 5000L)) {
            return;
         }
         Config c = c();
         int w = mc.getWindow().getGuiScaledWidth();
         int h = mc.getWindow().getGuiScaledHeight();
         g.pose().pushMatrix();
         g.pose().translate(c.pos.x(w), c.pos.y(h));
         g.pose().scale(c.pos.scale, c.pos.scale);
         this.draw(g, false);
         g.pose().popMatrix();
      });
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.isEnabled() && player == mc.player) {
            long now = System.currentTimeMillis();
            this.anchors.addLast(new Anchor(entity, entity.position(), now, 4.0));
            this.targets.put(entity.getId(), now);
         }
         return InteractionResult.PASS;
      });
      UseItemCallback.EVENT.register((player, level, hand) -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.isEnabled() && player == mc.player) {
            long now = System.currentTimeMillis();
            ItemStack s = player.getItemInHand(hand);
            if (s.getItem() instanceof BowItem) {
               this.lastShot = now;
            } else if (c().countAbilities && !s.isEmpty()) {
               this.anchors.addLast(new Anchor(null, player.position(), now, c().abilityRadius));
            }
         }
         return InteractionResult.PASS;
      });
      PacketHooks.register(packet -> {
         if (this.isEnabled() && packet instanceof ClientboundSoundPacket p && p.getSound().value() == SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR) {
            Vec3 at = new Vec3(p.getX(), p.getY(), p.getZ());
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> this.onFerocity(mc, at));
         }
         return false;
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         if (!this.isEnabled() || mc.player == null || mc.level == null) {
            this.prevAttackDown = false;
            return;
         }
         // Shortbows (Terminator etc.) shoot on left click, which isn't an entity attack.
         boolean down = mc.options.keyAttack.isDown();
         if (down && !this.prevAttackDown && mc.gui.screen() == null && mc.player.getMainHandItem().getItem() instanceof BowItem) {
            this.lastShot = System.currentTimeMillis();
         }
         this.prevAttackDown = down;
         this.trackArrows(mc);
         this.scan(mc);
         long now = System.currentTimeMillis();
         if (this.fightStart >= 0L && now - this.lastHit > c().resetAfter * 1000L) {
            this.reset();
         }
         double d = this.dps();
         if (d > this.peak) {
            this.peak = d;
         }
      });
   }

   void reset() {
      this.hits.clear();
      this.lastSingle = 0.0;
      this.fightStart = -1L;
      this.total = 0.0;
      this.peak = 0.0;
   }

   private void onFerocity(Minecraft mc, Vec3 at) {
      if (mc.level == null) {
         return;
      }
      long now = System.currentTimeMillis();
      for (Entity e : mc.level.entitiesForRendering()) {
         Long t = this.targets.get(e.getId());
         if (t != null && now - t < 3000L && e.position().distanceToSqr(at) < 16.0) {
            this.anchors.addLast(new Anchor(e, at, now, 4.0));
            return;
         }
      }
   }

   /** Follows your arrows; where one stops or vanishes (hit something) becomes an anchor. */
   private void trackArrows(Minecraft mc) {
      long now = System.currentTimeMillis();
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof Projectile a) || !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().endsWith("arrow") || a.tickCount > 3 || this.arrows.containsKey(e)) {
            continue;
         }
         boolean mine = a.getOwner() == mc.player
            || (a.getOwner() == null && now - this.lastShot < 600L && a.distanceToSqr(mc.player) < 16.0);
         if (mine) {
            this.arrows.put(e, a.position());
         }
      }
      Iterator<Map.Entry<Entity, Vec3>> it = this.arrows.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<Entity, Vec3> en = it.next();
         Entity a = en.getKey();
         Vec3 last = en.getValue();
         if (a.isRemoved() || a.tickCount > 200) {
            this.anchors.addLast(new Anchor(null, last, now, 4.0));
            it.remove();
         } else if (a.position().distanceToSqr(last) < 0.0025) {
            it.remove(); // stuck in a block
         } else {
            en.setValue(a.position());
         }
      }
   }

   /** Whether a damage number that just popped up at this spot is plausibly yours. */
   private boolean mine(Vec3 at, long now) {
      long window = c().hitWindow;
      for (Anchor a : this.anchors) {
         if (now - a.at <= window && a.where().distanceToSqr(at) <= a.radius * a.radius) {
            return true;
         }
      }
      return false;
   }

   private void scan(Minecraft mc) {
      Config c = c();
      double r2 = c.radius * c.radius;
      long now = System.currentTimeMillis();
      while (!this.anchors.isEmpty() && now - this.anchors.peekFirst().at > Math.max(c.hitWindow, 100)) {
         this.anchors.pollFirst();
      }
      if (this.anchors.size() > 512) {
         this.anchors.pollFirst();
      }
      this.targets.values().removeIf(t -> now - t > 5000L);
      for (Entity e : mc.level.entitiesForRendering()) {
         if (!(e instanceof ArmorStand stand) || stand.tickCount > 10 || !stand.hasCustomName() || this.seen.contains(stand.getId())) {
            continue;
         }
         if (stand.distanceToSqr(mc.player) > r2) {
            continue;
         }
         Double exact = CompactDamage.original(stand.getId());
         double dmg = exact != null ? exact : parse(stand.getName().getString());
         if (dmg <= 0.0) {
            continue;
         }
         this.seen.add(stand.getId());
         if (c.onlyMine && !this.mine(stand.position(), now)) {
            continue;
         }
         if (dmg > this.lastSingle) this.lastSingle = dmg;
         this.hits.addLast(new Hit(now, dmg));
         this.total += dmg;
         if (this.fightStart < 0L) {
            this.fightStart = now;
         }
         this.lastHit = now;
      }
      long cutoff = now - c.window * 1000L;
      while (!this.hits.isEmpty() && this.hits.peekFirst().at < cutoff) {
         this.hits.pollFirst();
      }
      if (this.seen.size() > 4096) {
         this.seen.clear();
      }
   }

   /** Damage from a damage-tag name, or 0 if the name isn't one. */
   public static double parse(String raw) {
      String s = Skyblock.strip(raw);
      if (s.indexOf('❤') >= 0 || s.indexOf('/') >= 0 || s.indexOf(':') >= 0) {
         return 0.0;
      }
      StringBuilder b = new StringBuilder();
      for (int i = 0; i < s.length(); i++) {
         char ch = s.charAt(i);
         if (Character.isDigit(ch) || ch == ',' || ch == '.' || "kKmMbBtT".indexOf(ch) >= 0) {
            b.append(ch);
         } else if (Character.isLetter(ch)) {
            return 0.0; // a mob name, not a damage number
         }
      }
      Matcher m = NUMBER.matcher(b);
      if (!m.find()) {
         return 0.0;
      }
      try {
         double v = Double.parseDouble(m.group(1).replace(",", ""));
         return switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "k" -> v * 1e3;
            case "m" -> v * 1e6;
            case "b" -> v * 1e9;
            case "t" -> v * 1e12;
            default -> v;
         };
      } catch (NumberFormatException e) {
         return 0.0;
      }
   }

   private double dps() {
      if (this.hits.isEmpty() || this.fightStart < 0L) {
         return 0.0;
      }
      double sum = 0.0;
      for (Hit h : this.hits) {
         sum += h.dmg;
      }
      long now = System.currentTimeMillis();
      double secs = Math.max(1.0, Math.min(c().window, (now - this.fightStart) / 1000.0));
      return sum / secs;
   }

   static String num(double v) {
      if (v >= 1e9) return String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return String.format(Locale.ROOT, "%.2fM", v / 1e6);
      if (v >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
      return String.format(Locale.ROOT, "%.0f", v);
   }

   private String[] text(boolean preview) {
      Config c = c();
      boolean sample = preview && this.fightStart < 0L;
      double dps = sample ? 1_234_567 : this.dps();
      double peak = sample ? 2_050_000 : this.peak;
      double total = sample ? 18_400_000 : this.total;
      double single = sample ? 3_865_659 : this.lastSingle;
      long time = sample ? 9 : this.fightStart < 0L ? 0 : (System.currentTimeMillis() - this.fightStart) / 1000L;
      String top = "DPS: " + num(dps);
      StringBuilder sub = new StringBuilder();
      if (c.showHit) {
         sub.append("Top Hit ").append(num(single));
      }
      if (c.showPeak) {
         sub.append(sub.isEmpty() ? "" : "  ");
         sub.append("Peak ").append(num(peak));
      }
      if (c.showTotal) {
         sub.append(sub.isEmpty() ? "" : "  ").append("Total ").append(num(total));
      }
      if (c.showTime) {
         sub.append(sub.isEmpty() ? "" : "  ").append(time).append("s");
      }
      return new String[]{top, sub.toString()};
   }

   private int[] size(boolean preview) {
      return size(this.text(preview));
   }

   private static int[] size(String[] t) {
      Config c = c();
      if (c.style == 0) {
         return Bubble.size(c.bubble, t[0], t[1]);
      }
      Font f = Minecraft.getInstance().font;
      int lines = t[1].isEmpty() ? 1 : 2;
      int w = Math.max(Fonts.width(f, t[0]), Fonts.width(f, t[1]));
      return new int[]{w + HudStyle.padX() * 2, HudStyle.lineBoxH() + (lines - 1) * 10};
   }

   private void draw(GuiGraphicsExtractor g, boolean preview) {
      Config c = c();
      String[] t = this.text(preview);
      if (c.style == 0) {
         Bubble.draw(g, c.bubble, "⚔", t[0], t[1], 1.0F);
         return;
      }
      Font f = Minecraft.getInstance().font;
      int[] sz = size(t);
      if (c.background || HudStyle.themed()) {
         HudStyle.box(g, sz[0], sz[1], c.background ? c.bubble.opacity : 0, c.bubble.outline, c.bubble.transparent);
      }
      int y = HudStyle.textY(HudStyle.lineBoxH());
      line(g, f, t[0], HudStyle.padX(), y, Colors.argb(c.bubble.titleColor), c.bubble.textShadow);
      if (!t[1].isEmpty()) {
         line(g, f, t[1], HudStyle.padX(), y + 10, Colors.argb(c.bubble.subColor), c.bubble.textShadow);
      }
   }

   private static void line(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color, boolean shadow) {
      if (HudStyle.themed()) {
         HudStyle.text(g, f, s, x, y, color);
      } else {
         Fonts.text(g, f, s, x, y, color, shadow);
      }
   }

   public static final class Config {
      private static Config instance;
      public int style = 0;
      public int window = 5;
      public int radius = 16;
      public int resetAfter = 5;
      public boolean hideOutOfCombat = true;
      public boolean onlyMine = true;
      public int hitWindow = 700;
      public boolean countAbilities = true;
      public int abilityRadius = 10;
      public boolean showHit = true;
      public boolean showPeak = true;
      public boolean showTotal = true;
      public boolean showTime = false;
      public boolean background = true;
      public Bubble.Style bubble = defaultStyle();
      public HudPos pos = new HudPos(0.02F, 0.45F);

      private static Bubble.Style defaultStyle() {
         Bubble.Style s = new Bubble.Style();
         s.titleColor = 12;
         s.subColor = 7;
         return s;
      }

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("dps", Config.class, Config::new);
            if (instance.pos == null) instance.pos = new Config().pos;
            if (instance.bubble == null) instance.bubble = defaultStyle();
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("dps", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("DPS Meter", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Link("Move / resize", () -> "Edit GUI", () -> new HudEditorScreen(this)));
         this.rows.add(new Link("Reset fight", () -> "Reset", () -> {
            INSTANCE.reset();
            return null;
         }));
         this.rows.add(new Header("Counting"));
         this.rows.add(new Toggle("Only my damage", () -> c.onlyMine, v -> c.onlyMine = v));
         this.rows.add(new Slider("Hit window", 200.0, 2000.0, 50.0, () -> c.hitWindow, v -> c.hitWindow = (int)Math.round(v), v -> Math.round(v) + "ms"));
         this.rows.add(new Toggle("Count ability damage", () -> c.countAbilities, v -> c.countAbilities = v));
         this.rows.add(new Slider("Ability radius", 3.0, 20.0, 1.0, () -> c.abilityRadius, v -> c.abilityRadius = (int)Math.round(v), v -> Math.round(v) + " blocks"));
         this.rows.add(new Slider("DPS window", 1.0, 30.0, 1.0, () -> c.window, v -> c.window = (int)Math.round(v), v -> Math.round(v) + "s"));
         this.rows.add(new Slider("Damage radius", 4.0, 40.0, 1.0, () -> c.radius, v -> c.radius = (int)Math.round(v), v -> Math.round(v) + " blocks"));
         this.rows.add(new Slider("End fight after", 2.0, 30.0, 1.0, () -> c.resetAfter, v -> c.resetAfter = (int)Math.round(v), v -> Math.round(v) + "s idle"));
         this.rows.add(new Header("Look"));
         this.rows.add(new Dropdown("Style", STYLES, () -> c.style, v -> c.style = v));
         this.rows.add(new Toggle("Hide out of combat", () -> c.hideOutOfCombat, v -> c.hideOutOfCombat = v));
         this.rows.add(new Toggle("Show highest hit", () -> c.showHit, v -> c.showHit = v));
         this.rows.add(new Toggle("Show peak", () -> c.showPeak, v -> c.showPeak = v));
         this.rows.add(new Toggle("Show total", () -> c.showTotal, v -> c.showTotal = v));
         this.rows.add(new Toggle("Show fight time", () -> c.showTime, v -> c.showTime = v));
         this.rows.add(new Toggle("Transparent", () -> c.bubble.transparent, v -> c.bubble.transparent = v));
         this.rows.add(new Toggle("Background (Simple style)", () -> c.background, v -> c.background = v));
         this.rows.add(new ColorPicker("DPS colour", () -> c.bubble.titleColor, v -> c.bubble.titleColor = v));
         this.rows.add(new ColorPicker("Details colour", () -> c.bubble.subColor, v -> c.bubble.subColor = v));
         this.rows.add(new Toggle("Icon", () -> c.bubble.icon, v -> c.bubble.icon = v));
         this.rows.add(new Toggle("Accent bar", () -> c.bubble.accent, v -> c.bubble.accent = v));
         this.rows.add(new Slider("Opacity", 0.0, 100.0, 5.0, () -> c.bubble.opacity, v -> c.bubble.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Outline", () -> c.bubble.outline, v -> c.bubble.outline = v));
         this.rows.add(new Toggle("Text shadow", () -> c.bubble.textShadow, v -> c.bubble.textShadow = v));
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
