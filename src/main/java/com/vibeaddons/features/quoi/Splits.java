package com.vibeaddons.features.quoi;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.F7;
import com.vibeaddons.core.util.Skyblock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Dungeon run splits (blood, portal, each boss phase), ported from quoi! by jcnlk (https://github.com/jcnlk/quoi,
 * GPL-3.0, see LICENSE-GPL-3.0.txt here). Each split is timed from the message that starts it to the next one.
 */
public final class Splits extends Feature {
   public static final Splits INSTANCE = new Splits();
   private static final Pattern MORT = Pattern.compile("^\\[NPC] Mort: (Here, I found this map when I first entered the dungeon\\.|Right-click the Orb for spells, and Left-click \\(or Drop\\) to use your Ultimate!)$");
   private static final Pattern BLOOD = Pattern.compile("^\\[BOSS] The Watcher: (Congratulations, you made it through the Entrance\\.|Ah, you've finally arrived\\.|Ah, we meet again\\.\\.\\.|So you made it this far\\.\\.\\. interesting\\.|You've managed to scratch and claw your way here, eh\\?|I'm starting to get tired of seeing you around here\\.\\.\\.|Oh\\.\\. hello\\?|Things feel a little more roomy now, eh\\?)$|^The BLOOD DOOR has been opened!$");
   private static final Pattern PORTAL = Pattern.compile("^\\[BOSS] The Watcher: You have proven yourself\\. You may pass\\.$");
   private static final Pattern TOTAL = Pattern.compile("^\\s*☠ Defeated .+ in 0?[\\dhms ]+?\\s*(\\(NEW RECORD!\\))?$");

   private record Def(Pattern trigger, String name, String color) {
   }

   private static final class Split {
      final Def def;
      long ms;
      long ticks;

      Split(Def def) {
         this.def = def;
      }
   }

   private static Def d(String regex, String name, String color) {
      return new Def(Pattern.compile(regex), name, color);
   }

   private static final List<List<Def>> FLOORS = List.of(
      List.of(),
      List.of(d("^\\[BOSS] Bonzo: Gratz for making it this far, but I'm basically unbeatable\\.$", "Bonzo's Sike", "§a"), d("^\\[BOSS] Bonzo: Oh I'm dead!$", "Bonzo's Last Act", "§c")),
      List.of(d("^\\[BOSS] Scarf: This is where the journey ends for you, Adventurers\\.$", "Scarf's Minions", "§a"), d("^\\[BOSS] Scarf: Did you forget\\? I was taught by the best! Let's dance\\.$", "Scarf", "§c")),
      List.of(d("^\\[BOSS] The Professor: I was burdened with terrible news recently\\.\\.\\.$", "Guardians", "§a"), d("^\\[BOSS] The Professor: Oh\\? You found my Guardians' one weakness\\?$", "The Professor", "§c"), d("^\\[BOSS] The Professor: What\\?! My Guardian power is unbeatable!$", "Cleared", "§2")),
      List.of(d("^\\[BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!$", "Cleared", "§2")),
      List.of(d("^\\[BOSS] Livid: Welcome, you've arrived right on time\\. I am Livid, the Master of Shadows\\.$", "Cleared", "§2")),
      List.of(d("^\\[BOSS] Sadan: So you made it all the way here\\.\\.\\. Now you wish to defy me\\? Sadan\\?!$", "Terracottas", "§d"), d("^\\[BOSS] Sadan: ENOUGH!$", "Giants", "§a"), d("^\\[BOSS] Sadan: You did it\\. I understand now, you have earned my respect\\.$", "Sadan", "§c")),
      List.of(d("^\\[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!$", "Maxor", "§b"), d("^\\[BOSS] Storm: Pathetic Maxor, just like expected\\.$", "Storm", "§c"), d("^\\[BOSS] Goldor: Who dares trespass into my domain\\?$", "Terminals", "§e"), d("^The Core entrance is opening!$", "Goldor", "§6"), d("^\\[BOSS] Necron: You went further than any human before, congratulations\\.$", "Necron", "§4"), d("^\\[BOSS] Necron: All this, for nothing\\.\\.\\.$", "Cleared", "§2")));

   private final Bubble bubble = new Bubble("⌚", () -> c().bubble, () -> c().bubblePos);
   private List<Split> splits = List.of();
   private boolean was;
   private Object level;
   /** Chat lines that arrived before the floor was known, replayed once it is. */
   private final List<Line> pending = new ArrayList<>();

   private record Line(String text, long ms, long ticks) {
   }

   private Splits() {
      super("splits", "Splits", "Dungeon run splits: blood, portal and every boss phase, with real and server tick times", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "⌚";
   }

   @Override
   public int iconColor() {
      return 0xFF4C6EF5;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new SettingsScreen(parent);
   }

   static Config c() {
      return Config.get();
   }

   private static String time(long ms) {
      int dec = Math.max(0, Math.min(3, c().decimals));
      double s = ms / 1000.0;
      if (s >= 60) {
         int m = (int)(s / 60);
         return m + "m " + String.format(Locale.ROOT, "%." + dec + "f", s - m * 60) + "s";
      }
      return String.format(Locale.ROOT, "%." + dec + "f", s) + "s";
   }

   private void build() {
      int f = Dungeon.floor();
      if (f < 0) {
         return;
      }
      List<Split> l = new ArrayList<>();
      l.add(new Split(new Def(MORT, "Blood Open", "§4")));
      l.add(new Split(new Def(BLOOD, "Watcher Clear", "§c")));
      l.add(new Split(new Def(PORTAL, "Portal", "§d")));
      List<Def> boss = new ArrayList<>(FLOORS.get(Math.min(7, f)));
      if (f == 7 && Dungeon.master() && !boss.isEmpty()) {
         boss.set(boss.size() - 1, d("^\\[BOSS] Necron: All this, for nothing\\.\\.\\.$", "Wither King", "§5"));
      }
      for (Def b : boss) {
         l.add(new Split(b));
      }
      l.add(new Split(new Def(TOTAL, "Total", "§a")));
      this.splits = l;
      List<Line> early = new ArrayList<>(this.pending);
      this.pending.clear();
      early.forEach(this::apply);
   }

   private void chat(String s) {
      Line l = new Line(s, System.currentTimeMillis(), F7.serverTicks());
      if (this.splits.isEmpty()) {
         this.build();
      }
      if (this.splits.isEmpty()) {
         if (s.startsWith("[") || s.startsWith("The ")) {
            this.pending.add(l);
         }
         return;
      }
      this.apply(l);
   }

   private void apply(Line l) {
      String s = l.text();
      for (Split sp : this.splits) {
         if (sp.ms == 0 && sp.def.trigger.matcher(s).find()) {
            sp.ms = l.ms();
            sp.ticks = l.ticks();
            if (sp == this.splits.getLast() && c().endBubble && this.start() > 0) {
               this.bubble.show("§a§lRun done in " + time(sp.ms - this.start()), "§fBoss: " + time(sp.ms - this.bossStart()));
            }
            return;
         }
      }
   }

   /** When the run began: Mort's line, else (joined or rejoined mid-run) the sidebar's "Time Elapsed". */
   private long start() {
      if (this.splits.isEmpty()) {
         return 0L;
      }
      long mort = this.splits.getFirst().ms;
      return mort > 0 ? mort : Dungeon.runStart();
   }

   private long bossStart() {
      return this.splits.size() > 2 && this.splits.get(2).ms > 0 ? this.splits.get(2).ms : this.start();
   }

   /** The first split after i that has started, or null: one in between can be missing after a rejoin. */
   private Split after(int i) {
      for (int k = i + 1; k < this.splits.size(); k++) {
         if (this.splits.get(k).ms != 0) {
            return this.splits.get(k);
         }
      }
      return null;
   }

   private List<String> lines(boolean preview) {
      List<String> out = new ArrayList<>();
      if (preview) {
         out.add("§4Blood Open: §f32.10s");
         out.add("§cWatcher Clear: §f1m 4.50s");
         out.add("§dPortal: §f5.20s");
         out.add("§bMaxor: §f38.75s");
         out.add("§aTotal: §f2m 20.55s");
         return out;
      }
      long start = this.start();
      if (start <= 0) {
         return out;
      }
      long now = System.currentTimeMillis();
      long tickNow = F7.serverTicks();
      Split last = this.splits.getLast();
      for (int i = 0; i < this.splits.size() - 1; i++) {
         Split cur = this.splits.get(i);
         if (cur.ms == 0) {
            if (!c().hideNotStarted) {
               out.add(cur.def.color + cur.def.name + ": §7—");
            }
            continue;
         }
         Split next = this.after(i);
         long ms = (next != null ? next.ms : now) - cur.ms;
         long tk = (next != null ? next.ticks : tickNow) - cur.ticks;
         out.add(cur.def.color + cur.def.name + ": §f" + time(ms) + (c().tickTime ? " §7(§a" + String.format(Locale.ROOT, "%.2f", tk / 20.0) + "§7)" : ""));
         if (i == 2 && c().bossEntry) {
            out.add("§9Boss Entry: §f" + time((this.splits.get(3).ms != 0 ? this.splits.get(3).ms : now) - start));
         }
      }
      long total = (last.ms != 0 ? last.ms : now) - start;
      out.add("§aTotal: §f" + time(total));
      return out;
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Splits", "splits_bubble", this::isEnabled, () -> c().save(), "§a§lRun done in 4m 12.30s", "§fBoss: 1m 40.20s", new HudPos(0.40F, 0.20F));
      TextHud.register("Splits", "splits_hud", () -> c().pos, new HudPos(0.01F, 0.45F), () -> this.isEnabled() && c().hud, () -> c().save(),
         () -> c().box, () -> c().opacity, this::lines);
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         boolean in = Dungeon.inDungeon();
         // A requeue goes from one dungeon straight into the next, so a new world resets too.
         if (mc.level != this.level || !in && this.was) {
            this.splits = List.of();
            this.pending.clear();
         }
         this.level = mc.level;
         this.was = in;
         if (in && this.splits.isEmpty() && Dungeon.floor() >= 0) {
            this.build();
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (!overlay && this.isEnabled() && Dungeon.inDungeon() && Minecraft.getInstance().level == this.level) {
            this.chat(Skyblock.strip(msg.getString()).trim());
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean bossEntry = true;
      public boolean hideNotStarted = true;
      public boolean tickTime = false;
      public int decimals = 2;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.45F);
      public boolean endBubble = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.20F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("splits", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("splits", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Splits", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Show splits HUD", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Boss entry split", () -> c.bossEntry, v -> c.bossEntry = v));
         this.rows.add(new Toggle("Hide splits not started", () -> c.hideNotStarted, v -> c.hideNotStarted = v));
         this.rows.add(new Toggle("Show server tick time", () -> c.tickTime, v -> c.tickTime = v));
         this.rows.add(new Slider("Decimals", 0, 3, 1, () -> c.decimals, v -> c.decimals = (int)Math.round(v), v -> String.valueOf(Math.round(v))));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Toggle("Run done bubble", () -> c.endBubble, v -> c.endBubble = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
