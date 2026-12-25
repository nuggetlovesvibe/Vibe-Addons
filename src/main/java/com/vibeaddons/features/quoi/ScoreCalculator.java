package com.vibeaddons.features.quoi;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.Bubble;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.core.util.Dungeon;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.tunnelmaps.Area;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/**
 * Live dungeon score (secrets, rooms, skill, speed, bonus), ported from quoi! by jcnlk
 * (https://github.com/jcnlk/quoi, GPL-3.0, see LICENSE-GPL-3.0.txt here). Room total comes from the sidebar's
 * "Cleared" percentage instead of a map scan.
 */
public final class ScoreCalculator extends Feature {
   public static final ScoreCalculator INSTANCE = new ScoreCalculator();
   private static final double[] SECRET_RATIO = {0.3, 0.3, 0.4, 0.5, 0.6, 0.7, 0.85, 1.0};
   private static final Pattern SECRETS = Pattern.compile("^Secrets Found: ([\\d.]+)%$");
   private static final Pattern SECRET_COUNT = Pattern.compile("^Secrets Found: (\\d+)$");
   private static final Pattern ROOMS = Pattern.compile("^Completed Rooms: (\\d+)$");
   private static final Pattern PUZZLES = Pattern.compile("^Puzzles: \\((\\d+)\\)$");
   private static final Pattern PUZZLE = Pattern.compile("^(\\w+(?: \\w+)*|\\?\\?\\?): \\[([✖✔✦])]");
   private static final Pattern DEATHS = Pattern.compile("^Team Deaths: (\\d+)$");
   private static final Pattern CRYPTS = Pattern.compile("^Crypts: (\\d+)$");
   private static final Pattern CLEARED = Pattern.compile("Cleared: (\\d+)%");
   private static final Pattern TIME = Pattern.compile("(?:Time(?: Elapsed)?|Elapsed): (?:(\\d+)h ?)?(?:(\\d+)m ?)?(?:(\\d+)s)?");
   private final Bubble bubble = new Bubble("★", () -> c().bubble, () -> c().bubblePos);
   private float secretsPct;
   private int secretsFound;
   private int rooms;
   private int cleared;
   private int puzzles;
   private int puzzlesDone;
   private int deaths;
   private int crypts;
   private int seconds;
   private boolean mimic;
   private boolean prince;
   private boolean bat;
   private boolean bloodDone;
   private boolean said270;
   private boolean said300;
   private boolean was;

   private ScoreCalculator() {
      super("scorecalculator", "Score Calculator", "Live dungeon score with 270 / 300 alerts and secrets needed for S+", Category.DUNGEONS, false);
   }

   @Override
   public String icon() {
      return "★";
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

   public record Score(int secrets, int rooms, int skill, int speed, int bonus) {
      public int total() {
         return this.secrets + this.rooms + this.skill + this.speed + this.bonus;
      }
   }

   private static String strip(Component c) {
      return Skyblock.strip(c.getString()).trim();
   }

   private Object level;

   private void reset() {
      this.secretsPct = 0;
      this.secretsFound = 0;
      this.rooms = 0;
      this.cleared = 0;
      this.puzzles = 0;
      this.puzzlesDone = 0;
      this.deaths = 0;
      this.crypts = 0;
      this.seconds = 0;
      this.mimic = false;
      this.prince = false;
      this.bat = false;
      this.bloodDone = false;
      this.said270 = false;
      this.said300 = false;
   }

   private void read(Minecraft mc) {
      if (mc.getConnection() != null) {
         int done = 0;
         for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
            Component n = p.getTabListDisplayName();
            if (n == null) {
               continue;
            }
            String s = strip(n);
            Matcher m;
            if ((m = SECRETS.matcher(s)).find()) {
               this.secretsPct = Float.parseFloat(m.group(1));
            } else if ((m = SECRET_COUNT.matcher(s)).find()) {
               this.secretsFound = Integer.parseInt(m.group(1));
            } else if ((m = ROOMS.matcher(s)).find()) {
               this.rooms = Integer.parseInt(m.group(1));
            } else if ((m = PUZZLES.matcher(s)).find()) {
               this.puzzles = Integer.parseInt(m.group(1));
            } else if ((m = DEATHS.matcher(s)).find()) {
               this.deaths = Integer.parseInt(m.group(1));
            } else if ((m = CRYPTS.matcher(s)).find()) {
               this.crypts = Integer.parseInt(m.group(1));
            } else if ((m = PUZZLE.matcher(s)).find() && m.group(2).equals("✔")) {
               done++;
            }
         }
         this.puzzlesDone = done;
      }
      for (String raw : Area.sidebarLines()) {
         String s = Skyblock.strip(raw).trim();
         Matcher m;
         if ((m = CLEARED.matcher(s)).find()) {
            this.cleared = Integer.parseInt(m.group(1));
         } else if ((m = TIME.matcher(s)).find() && s.contains(":")) {
            int h = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
            int mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            int se = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
            if (h + mi + se > 0) {
               this.seconds = h * 3600 + mi * 60 + se;
            }
         }
      }
   }

   private static int speed(int floor, boolean master, int secs) {
      int limit = master ? (floor == 6 ? 600 : floor == 7 ? 840 : 480) : (floor == 4 || floor == 6 ? 720 : floor == 7 ? 840 : 600);
      if (secs <= limit) {
         return 100;
      }
      double pct = (secs - limit) * 100.0 / limit;
      double cut = 0;
      double[][] steps = {{20, 2.0}, {20, 3.5}, {10, 4.0}, {10, 5.0}};
      for (double[] st : steps) {
         double part = Math.max(0, Math.min(st[0], pct));
         cut += part / st[1];
         pct -= part;
      }
      cut += Math.max(0, pct) / 6.0;
      return Math.max(0, (int)(100 - cut));
   }

   public Score score() {
      int floor = Math.max(0, Dungeon.floor());
      boolean master = Dungeon.master();
      double ratioNeed = master ? 1.0 : SECRET_RATIO[Math.min(7, floor)];
      int total = this.cleared > 0 ? Math.max(this.rooms, Math.round(this.rooms * 100.0F / this.cleared)) : 36;
      int completed = this.rooms + (this.bloodDone ? 0 : 1) + (Dungeon.inBoss() ? 0 : 1);
      double ratio = total > 0 ? Math.max(0, Math.min(1, completed / (double)total)) : 0;
      int secrets = (int)Math.max(0, Math.min(40, Math.floor(this.secretsPct / 100.0 / ratioNeed * 40.0)));
      int puzzlePenalty = Math.max(0, this.puzzles - this.puzzlesDone) * 10;
      int deathPenalty = Math.max(0, this.deaths * 2 - (c().spiritPet ? 1 : 0));
      int skill = Math.max(20, Math.min(100, 20 + (int)Math.floor(ratio * 80) - puzzlePenalty - deathPenalty));
      int bonus = Math.min(5, this.crypts) + (this.mimic && floor >= 6 ? 2 : 0) + (this.prince ? 1 : 0) + (this.bat ? 1 : 0) + (c().paul ? 10 : 0);
      return new Score(secrets, (int)Math.floor(ratio * 60), skill, speed(floor, master, this.seconds), bonus);
   }

   /** Rough secrets still needed for 300, from the found count and percentage. */
   private int secretsFor300(Score s) {
      if (s.total() >= 300 || this.secretsPct <= 0) {
         return 0;
      }
      int totalSecrets = Math.round(this.secretsFound * 100.0F / this.secretsPct);
      boolean master = Dungeon.master();
      double need = master ? 1.0 : SECRET_RATIO[Math.min(7, Math.max(0, Dungeon.floor()))];
      int points = 300 - (s.total() - s.secrets());
      if (points > 40) {
         return -1;
      }
      return Math.max(0, (int)Math.ceil(points / 40.0 * Math.ceil(totalSecrets * need)) - this.secretsFound);
   }

   private void alert(String title, String sub, String party) {
      this.bubble.show(title, sub);
      if (c().sound) {
         Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.0F, 0.8F));
      }
      if (c().partyChat && party != null && !party.isBlank()) {
         Chat.command("pc " + party.trim());
      }
   }

   private static String col(int score) {
      return score >= 300 ? "§a" : score >= 270 ? "§e" : "§c";
   }

   @Override
   public void init() {
      Config.get();
      this.bubble.register("Score Alerts", "scorecalc_bubble", this::isEnabled, () -> c().save(), "§a§l300 Score!", "§fS+ reached", new HudPos(0.40F, 0.18F));
      TextHud.register("Dungeon Score", "scorecalc_hud", () -> c().pos, new HudPos(0.01F, 0.30F), () -> this.isEnabled() && c().hud, () -> c().save(),
         () -> c().box, () -> c().opacity, preview -> {
            if (!preview && (!Dungeon.inDungeon() || this.seconds <= 0)) {
               return List.of();
            }
            Score s = preview ? new Score(40, 60, 100, 100, 5) : this.score();
            List<String> out = new ArrayList<>();
            out.add("§eScore: " + col(s.total()) + s.total() + (s.total() >= 300 ? " §a(S+)" : s.total() >= 270 ? " §e(S)" : ""));
            if (c().breakdown) {
               out.add("§7Secrets §f" + s.secrets() + " §7Rooms §f" + s.rooms());
               out.add("§7Skill §f" + s.skill() + " §7Speed §f" + s.speed() + " §7Bonus §f" + s.bonus());
            }
            if (c().secretsNeeded && !preview) {
               int need = this.secretsFor300(s);
               if (need > 0) {
                  out.add("§7Secrets for 300: §b" + need);
               }
            }
            return out;
         });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         boolean in = Dungeon.inDungeon();
         if (in != this.was || mc.level != this.level) {
            this.level = mc.level;
            this.was = in;
            this.reset();
         }
         if (!this.isEnabled() || !in || mc.level == null || mc.level.getGameTime() % 10 != 0) {
            return;
         }
         this.read(mc);
         this.mimic |= com.vibeaddons.features.dungeons.MoreHelpers.Mimic.killedThisRun();
         if (this.seconds <= 0) {
            return;
         }
         int t = this.score().total();
         Config c = c();
         if (t >= 270 && !this.said270) {
            this.said270 = true;
            if (c.alert270) {
               this.alert("§e§l270 Score!", "§fS rank reached", c.text270);
            }
         }
         if (t >= 300 && !this.said300) {
            this.said300 = true;
            if (c.alert300) {
               this.alert("§a§l300 Score!", "§fS+ reached", c.text300);
            }
         }
      });
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !Dungeon.inDungeon()) {
            return;
         }
         String s = strip(msg);
         String low = s.toLowerCase(Locale.ROOT);
         if (s.startsWith("Party > ") && (low.contains("mimic dead") || low.contains("mimic killed") || low.contains("mimic slain") || low.contains("$skytils-dungeon-score-mimic$"))) {
            this.mimic = true;
         } else if (com.vibeaddons.features.dungeons.MoreHelpers.Mimic.isCharm(s)) {
            this.mimic = true;
         } else if (low.startsWith("a bat has been slain. +1 bonus score") || s.startsWith("Party > ") && (low.contains(": bat dead") || low.contains(": bat killed") || low.contains(": bat slain"))) {
            this.bat = true;
         } else if (s.startsWith("Party > ") && (low.contains(": prince dead") || low.contains(": prince killed") || low.contains(": prince slain"))) {
            this.prince = true;
         } else if (s.startsWith("A Prince falls. +1 Bonus Score")) {
            this.prince = true;
         } else if (s.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) {
            this.bloodDone = true;
         }
      });
   }

   public static final class Config {
      private static Config instance;
      public boolean hud = true;
      public boolean breakdown = false;
      public boolean secretsNeeded = true;
      public boolean box = true;
      public int opacity = 60;
      public HudPos pos = new HudPos(0.01F, 0.30F);
      public boolean alert270 = true;
      public boolean alert300 = true;
      public boolean partyChat = false;
      public boolean sound = true;
      public String text270 = "270 score reached!";
      public String text300 = "300 score reached!";
      public boolean paul = false;
      public boolean spiritPet = true;
      public Bubble.Style bubble = new Bubble.Style();
      public HudPos bubblePos = new HudPos(0.40F, 0.18F);

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("scorecalculator", Config.class, Config::new);
            Config d = new Config();
            if (instance.pos == null) instance.pos = d.pos;
            if (instance.bubble == null) instance.bubble = d.bubble;
            if (instance.bubblePos == null) instance.bubblePos = d.bubblePos;
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("scorecalculator", this);
      }
   }

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Score Calculator", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Header("HUD"));
         this.rows.add(new Toggle("Show score", () -> c.hud, v -> c.hud = v));
         this.rows.add(new Toggle("Score breakdown", () -> c.breakdown, v -> c.breakdown = v));
         this.rows.add(new Toggle("Secrets needed for 300", () -> c.secretsNeeded, v -> c.secretsNeeded = v));
         this.rows.add(new Toggle("Background box", () -> c.box, v -> c.box = v));
         this.rows.add(new Slider("Box opacity", 0, 100, 1, () -> c.opacity, v -> c.opacity = (int)Math.round(v), v -> Math.round(v) + "%"));
         this.rows.add(new Header("Score rules"));
         this.rows.add(new Toggle("Paul's EZPZ (+10 bonus)", () -> c.paul, v -> c.paul = v));
         this.rows.add(new Toggle("First death has a Spirit pet", () -> c.spiritPet, v -> c.spiritPet = v));
         this.rows.add(new Header("Alerts"));
         this.rows.add(new Toggle("270 alert", () -> c.alert270, v -> c.alert270 = v));
         this.rows.add(new Toggle("300 alert", () -> c.alert300, v -> c.alert300 = v));
         this.rows.add(new Toggle("Alert sound", () -> c.sound, v -> c.sound = v));
         this.rows.add(new Toggle("Also say it in party chat", () -> c.partyChat, v -> c.partyChat = v));
         this.rows.add(new TextInput("270 party message", "270 score reached!", 80, () -> c.text270 == null ? "" : c.text270, v -> c.text270 = v));
         this.rows.add(new TextInput("300 party message", "300 score reached!", 80, () -> c.text300 == null ? "" : c.text300, v -> c.text300 = v));
         Bubble.rows(this, this.rows, c.bubble);
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
