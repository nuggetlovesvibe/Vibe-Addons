package com.vibeaddons.features.mininghelpers;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;
import com.vibeaddons.core.hud.TextHud;
import com.vibeaddons.core.render.WorldBoxes;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.TabLines;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Fossil Excavator solver, Ghost + Creeper highlight, Mining Event display. */
public final class MiningHelpers {
   private MiningHelpers() {
   }

   /** Saved HUD position. */
   public static final class Cfg {
      private static Cfg instance;
      public HudPos events = new HudPos(0.01F, 0.55F);
      public HudPos calendar = new HudPos(0.01F, 0.65F);

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("miningHelpers", Cfg.class, Cfg::new);
            if (instance.calendar == null) instance.calendar = new HudPos(0.01F, 0.65F);
         }
         return instance;
      }

      void save() {
         JsonConfig.save("miningHelpers", this);
      }
   }

   /** Ghost + Creeper Highlight in the Dwarven Mines. */
   public static final class Ghosts extends Feature {
      public static final Ghosts INSTANCE = new Ghosts();

      private Ghosts() {
         super("ghosthighlight", "Ghost & Creeper Highlight", "Dwarven Mines: outlines Ghosts (invisible, in the Mist) in blue and Creepers in green, through walls", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "👻";
      }

      @Override
      public void init() {
         LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            if (!this.isEnabled() || !Skyblock.inSkyblock()) return;
            if (!Skyblock.inArea("Dwarven Mines", "Mist", "Gunpowder")) return;
            try {
               Minecraft mc = Minecraft.getInstance();
               if (mc.level == null || mc.player == null) return;
               float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
               for (Creeper c : mc.level.getEntitiesOfClass(Creeper.class, mc.player.getBoundingBox().inflate(48.0), Creeper::isAlive)) {
                  boolean ghost = c.isInvisible() || c.isPowered();
                  int col = ghost ? 0xFF55AAFF : 0xFF55FF55;
                  AABB box = c.getBoundingBox().move(c.getPosition(pt).subtract(c.position()));
                  WorldBoxes.outline(ctx, box, col, 2.0F, true);
                  if (ghost) WorldBoxes.text(ctx, c.getPosition(pt).add(0, c.getBbHeight() + 0.5, 0), "Ghost", col & 0xFFFFFF, 1.0F, true);
               }
            } catch (Throwable ignored) {
            }
         });
      }
   }

   /** Mining Event Display: the active and next mining events from the tab list. */
   public static final class Events extends Feature {
      public static final Events INSTANCE = new Events();

      private Events() {
         super("miningevents", "Mining Event Display", "Shows the live Dwarven Mines / Crystal Hollows event (2x Powder, Gone with the Wind, Goblin Raid...) from the sidebar, with its time left, kills and zone", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "★";
      }

      @Override
      public void init() {
         TextHud.register("Mining Events", "miningevents", () -> Cfg.get().events, new HudPos(0.01F, 0.55F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, preview -> {
            List<String> out = sidebarEvent();
            if (out.isEmpty()) out.addAll(TabLines.widget("Event:"));
            if (out.isEmpty()) out.addAll(TabLines.widget("Events:"));
            if (out.isEmpty()) {
               for (String l : TabLines.lines()) {
                  String p = Skyblock.strip(l);
                  if (p.contains("Event:") || p.contains("Ends In:") || p.contains("Starts In:")) out.add(l.trim());
               }
            }
            if (out.isEmpty() && preview) return List.of("§6Event: §b2x Powder", "§7Ends In: §e12m 30s");
            return out;
         });
      }

      private static final java.util.regex.Pattern NON_ASCII = java.util.regex.Pattern.compile("[^\\x21-\\x7E]");

      /** Event block of the sidebar: the "Event:" line plus the info lines Hypixel puts under it (time left, zone, kills...). */
      private static List<String> sidebarEvent() {
         List<String> out = new ArrayList<>();
         try {
            List<String> lines = com.vibeaddons.features.tunnelmaps.Area.sidebarLines();
            for (int i = 0; i < lines.size(); i++) {
               if (!squash(lines.get(i)).startsWith("event:")) continue;
               out.add(lines.get(i).trim());
               for (int j = i + 1; j < lines.size() && out.size() < 6; j++) {
                  String sq = squash(lines.get(j));
                  if (sq.isEmpty() || !isEventInfo(sq)) break;
                  out.add(lines.get(j).trim());
               }
               break;
            }
         } catch (Throwable ignored) {
         }
         return out;
      }

      private static boolean isEventInfo(String sq) {
         return sq.startsWith("remaining") || sq.startsWith("endsin") || sq.startsWith("startsin") || sq.startsWith("zone")
               || sq.startsWith("your") || sq.startsWith("kills") || sq.startsWith("goblins") || sq.startsWith("progress")
               || sq.startsWith("rank") || sq.startsWith("participants") || sq.startsWith("time") || Character.isDigit(sq.charAt(0));
      }

      /** Lowercase, colour codes and every non-ASCII filler glyph / space removed (Hypixel splits sidebar words with hidden glyphs). */
      private static String squash(String line) {
         return NON_ASCII.matcher(Skyblock.strip(line)).replaceAll("").toLowerCase(java.util.Locale.ROOT);
      }
   }

   /**
    * Mining Calendar: the running and next mining event for the Dwarven Mines and Crystal Hollows, from the shared
    * community schedule (Soopy's mining event API, fed by players' mods across lobbies). Refreshes when the API says to,
    * at most once a minute.
    */
   public static final class Calendar extends Feature {
      public static final Calendar INSTANCE = new Calendar();
      private static final String URL = "https://api.soopy.dev/skyblock/chevents/get";
      private static final String[][] ISLANDS = {{"DWARVEN_MINES", "Dwarven Mines", "§2"}, {"CRYSTAL_HOLLOWS", "Crystal Hollows", "§d"}};

      /** One scheduled event: when it ends and how long it lasts. */
      record Ev(String id, long endsAt, boolean doubled) {
         long startsAt() {
            return this.endsAt - length(this.id);
         }
      }

      private volatile java.util.Map<String, List<Ev>> events = java.util.Map.of();
      private volatile long offset;
      private volatile long nextFetch;
      private volatile boolean busy;
      private volatile boolean failed;

      private Calendar() {
         super("miningcalendar", "Mining Calendar", "Shows the running mining event and the ones coming after it (2x Powder, Gone with the Wind, Raffle...) in the Dwarven Mines and Crystal Hollows from the shared community schedule, with time left or time until it starts", Category.MINING, false);
      }

      @Override
      public String icon() {
         return "▦";
      }

      @Override
      public net.minecraft.client.gui.screens.Screen createSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
         return new com.vibeaddons.core.opts.OptsScreen(parent, this, s -> s
            .toggle("anywhere", "Show anywhere in SkyBlock (off = mining islands only)", true)
            .toggle("next", "Show upcoming events after the running one", true)
            .slider("count", "Upcoming events shown", 1, 8, 1, 4, v -> String.valueOf((int) v))
            .toggle("last", "Show the event that just ended", false));
      }

      static long length(String id) {
         return switch (id) {
            case "GONE_WITH_THE_WIND", "BETTER_TOGETHER" -> 18 * 60_000L;
            case "DOUBLE_POWDER" -> 15 * 60_000L;
            case "GOBLIN_RAID" -> 5 * 60_000L;
            case "RAFFLE" -> 160_000L;
            case "MITHRIL_GOURMAND" -> 10 * 60_000L;
            default -> 10 * 60_000L;
         };
      }

      static String pretty(String id) {
         return switch (id) {
            case "GONE_WITH_THE_WIND" -> "§9Gone with the Wind";
            case "DOUBLE_POWDER" -> "§b2x Powder";
            case "GOBLIN_RAID" -> "§cGoblin Raid";
            case "BETTER_TOGETHER" -> "§dBetter Together";
            case "RAFFLE" -> "§6Raffle";
            case "MITHRIL_GOURMAND" -> "§3Mithril Gourmand";
            default -> "§f" + id.replace('_', ' ');
         };
      }

      private static String dur(long ms) {
         long s = Math.max(0, ms / 1000);
         return s >= 3600 ? s / 3600 + "h " + s % 3600 / 60 + "m" : s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
      }

      private void fetch() {
         long now = System.currentTimeMillis();
         if (this.busy || now < this.nextFetch) return;
         this.busy = true;
         this.nextFetch = now + 60_000L;
         java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(URL))
            .timeout(java.time.Duration.ofSeconds(15)).header("User-Agent", "VibeAddons").GET().build();
         com.vibeaddons.core.util.Http.CLIENT.sendAsync(req, java.net.http.HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
            try {
               if (err != null || res.statusCode() != 200) throw new IllegalStateException();
               com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(res.body()).getAsJsonObject();
               if (!o.has("success") || !o.get("success").getAsBoolean()) throw new IllegalStateException();
               com.google.gson.JsonObject d = o.getAsJsonObject("data");
               java.util.Map<String, List<Ev>> map = new java.util.HashMap<>();
               com.google.gson.JsonObject running = d.getAsJsonObject("running_events");
               for (String island : running.keySet()) {
                  List<Ev> list = new ArrayList<>();
                  for (com.google.gson.JsonElement e : running.getAsJsonArray(island)) {
                     com.google.gson.JsonObject eo = e.getAsJsonObject();
                     list.add(new Ev(eo.get("event").getAsString(), eo.get("ends_at").getAsLong(),
                        eo.has("is_double") && eo.get("is_double").getAsBoolean()));
                  }
                  list.sort(java.util.Comparator.comparingLong(Ev::startsAt));
                  map.put(island, list);
               }
               if (d.has("curr_time")) this.offset = d.get("curr_time").getAsLong() - System.currentTimeMillis();
               if (d.has("update_in")) this.nextFetch = System.currentTimeMillis() + Math.max(60_000L, Math.min(600_000L, d.get("update_in").getAsLong()));
               this.events = map;
               this.failed = false;
            } catch (Throwable t) {
               this.failed = true;
               this.nextFetch = System.currentTimeMillis() + 300_000L;
            } finally {
               this.busy = false;
            }
         });
      }

      /** Raffle, Goblin Raid and Mithril Gourmand only happen in the Dwarven Mines (SkyHanni filters them from the Hollows too). */
      static boolean dwarvenOnly(String id) {
         return id.equals("GOBLIN_RAID") || id.equals("RAFFLE") || id.equals("MITHRIL_GOURMAND");
      }

      private static String label(Ev e) {
         return pretty(e.id) + (e.doubled ? " §7x2" : "");
      }

      /** Last event seen ending, per island (the API drops ended events). */
      private final java.util.Map<String, Ev> lastEnded = new java.util.concurrent.ConcurrentHashMap<>();

      List<String> lines(boolean preview) {
         List<String> out = new ArrayList<>();
         if (preview) {
            out.add("§6§lMining Calendar");
            out.add("§2Dwarven Mines§7: §b2x Powder §7(§a4m 12s left§7)");
            out.add("§8  → §6Raffle §7(§e6m 30s§7) §8→ §cGoblin Raid §7(§e9m 10s§7) §8→ §9Gone with the Wind");
            out.add("§dCrystal Hollows§7: §9Gone with the Wind §7in §e2m 5s");
            out.add("§8  → §b2x Powder §7(§e20m 5s§7)");
            return out;
         }
         if (!Skyblock.inSkyblock()) return out;
         if (!com.vibeaddons.core.opts.Opts.b(this.id, "anywhere", true)
            && !Skyblock.inIsland("Dwarven Mines", "Crystal Hollows", "Mineshaft")) return out;
         this.fetch();
         long now = System.currentTimeMillis() + this.offset;
         boolean showNext = com.vibeaddons.core.opts.Opts.b(this.id, "next", true);
         boolean showLast = com.vibeaddons.core.opts.Opts.b(this.id, "last", false);
         int max = Math.max(1, com.vibeaddons.core.opts.Opts.i(this.id, "count", 4));
         out.add("§6§lMining Calendar");
         for (String[] isl : ISLANDS) {
            boolean hollows = isl[0].equals("CRYSTAL_HOLLOWS");
            List<Ev> list = this.events.getOrDefault(isl[0], List.of());
            Ev run = null;
            List<Ev> upcoming = new ArrayList<>();
            for (Ev e : list) {
               if (hollows && dwarvenOnly(e.id)) continue;
               if (e.endsAt <= now) {
                  Ev prev = this.lastEnded.get(isl[0]);
                  if (prev == null || prev.endsAt < e.endsAt) this.lastEnded.put(isl[0], e);
                  continue;
               }
               if (e.startsAt() <= now && run == null) run = e;
               else upcoming.add(e);
            }
            String head = isl[2] + isl[1] + "§7: ";
            Ev last = this.lastEnded.get(isl[0]);
            if (showLast && last != null && now - last.endsAt < 3_600_000L) out.add("§8  was: §7" + Skyblock.strip(pretty(last.id)) + " §8(" + dur(now - last.endsAt) + " ago)");
            if (run != null) {
               out.add(head + label(run) + " §7(§a" + dur(run.endsAt - now) + " left§7)");
            } else if (!upcoming.isEmpty()) {
               Ev n = upcoming.remove(0);
               out.add(head + label(n) + " §7in §e" + dur(n.startsAt() - now));
            } else {
               out.add(head + "§8unknown");
            }
            if (showNext && !upcoming.isEmpty()) {
               StringBuilder sb = new StringBuilder("§8  ");
               for (int i = 0; i < Math.min(max, upcoming.size()); i++) {
                  Ev n = upcoming.get(i);
                  sb.append("→ ").append(label(n));
                  long in = n.startsAt() - now;
                  if (in > 0) sb.append(" §7(§e").append(dur(in)).append("§7)");
                  sb.append(" §8");
               }
               if (upcoming.size() > max) sb.append("→ §7+").append(upcoming.size() - max);
               out.add(sb.toString().stripTrailing());
            }
         }
         if (this.failed && this.events.isEmpty()) out.add("§cSchedule unavailable, retrying...");
         return out;
      }

      @Override
      public void init() {
         TextHud.register("Mining Calendar", "miningcalendar", () -> Cfg.get().calendar, new HudPos(0.01F, 0.65F), this::isEnabled, () -> Cfg.get().save(), () -> true, () -> 140, this::lines);
      }
   }
}
