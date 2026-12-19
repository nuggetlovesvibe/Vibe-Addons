package com.vibeaddons.features.chatcommands;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.HudMessage;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.PartyTracker;
import com.vibeaddons.core.util.ServerStats;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.core.util.Ticks;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Chat Commands: answers !commands in party, guild, private and co-op chat, and swaps emotes in what you send.
 * Ported from Odin 0.4.2 by odtheking (https://github.com/odtheking/Odin), BSD-3-Clause; see LICENSE-BSD-3-Clause.txt.
 */
public final class ChatCommands extends Feature {
   public static final ChatCommands INSTANCE = new ChatCommands();

   private enum Channel { PARTY, GUILD, PRIVATE, COOP }

   private static final Pattern MESSAGE = Pattern.compile(
      "^(?:Party > (\\[[^]]*?])? ?(\\w{1,16})(?: [ቾ⚒])?: ?(.+)$|Guild > (\\[[^]]*?])? ?(\\w{1,16})(?: \\[([^]]*?)])?: ?(.+)$|From (\\[[^]]*?])? ?(\\w{1,16}): ?(.+)$|Co-op > (\\[[^]]*?])? ?(\\w{1,16})(?: [ቾ⚒])?: ?(.+)$)"
   );
   private static final Pattern END_RUN = Pattern.compile(
      " {29}> EXTRA STATS <|^\\[NPC] Elle: Good job everyone. A hard fought battle come to an end. Let's get out of here before we run into any more trouble!$"
   );
   private static final String[] FLOORS = {"ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN"};
   private static final String[] KUUDRA = {"NORMAL", "HOT", "BURNING", "FIERY", "INFERNAL"};
   private static final String[] RESPONSES = {
      "It is certain", "It is decidedly so", "Without a doubt", "Yes definitely", "You may rely on it", "As I see it, yes",
      "Most likely", "Outlook good", "Yes", "Signs point to yes", "Reply hazy try again", "Ask again later", "Better not tell you now",
      "Cannot predict now", "Concentrate and ask again", "Don't count on it", "My reply is no", "My sources say no", "Outlook not so good", "Very doubtful"
   };
   private static final Map<String, String> EMOTES = new LinkedHashMap<>();
   private static final List<String> EMOTE_COMMANDS = List.of("pc", "ac", "gc", "cc", "msg", "w", "r");

   static {
      String[][] e = {
         {"<3", "❤"}, {"o/", "( ﾟ◡ﾟ)/"}, {":star:", "✮"}, {":yes:", "✔"}, {":no:", "✖"}, {":java:", "☕"}, {":arrow:", "➜"},
         {":shrug:", "¯\\_(ツ)_/¯"}, {":tableflip:", "(╯°□°）╯︵ ┻━┻"}, {":totem:", "☉_☉"}, {":typing:", "✎..."}, {":maths:", "√(π+x)=L"},
         {":snail:", "@'-'"}, {"ez", "ｅｚ"}, {":thinking:", "(0.o?)"}, {":gimme:", "༼つ◕_◕༽つ"}, {":wizard:", "('-')⊃━☆ﾟ.*･｡ﾟ"},
         {":pvp:", "⚔"}, {":peace:", "✌"}, {":puffer:", "<('O')>"}, {"h/", "ヽ(^◇^*)/"}, {":sloth:", "(・⊝・)"}, {":dog:", "(ᵔᴥᵔ)"},
         {":dj:", "ヽ(⌐■_■)ノ♬"}, {":yey:", "ヽ (◕◡◕) ﾉ"}, {":snow:", "☃"}, {":dab:", "<o/"}, {":cat:", "= ＾● ⋏ ●＾ ="},
         {":cute:", "(✿◠‿◠)"}, {":skull:", "☠"}, {":bum:", "♿"}
      };
      for (String[] p : e) {
         EMOTES.put(p[0], p[1]);
      }
   }

   private final List<String[]> dtReasons = new ArrayList<>();

   private ChatCommands() {
      super("chatcommands", "Chat Commands", "Answers !commands in party, guild, private and co-op chat (warp, kick, coinflip, 8ball and more)", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✉";
   }

   @Override
   public int iconColor() {
      return 0xFF7FE0A8;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new ChatCommandsScreen(parent);
   }

   private static ChatCommandsConfig c() {
      return ChatCommandsConfig.get();
   }

   @Override
   public void init() {
      ChatCommandsConfig.get();
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay) {
            return;
         }
         String plain = Skyblock.strip(message.getString());
         if (this.isEnabled()) {
            this.onChat(plain);
         }
      });
      ClientSendMessageEvents.MODIFY_CHAT.register(msg -> this.isEnabled() && c().chatEmotes ? emotes(msg) : msg);
      ClientSendMessageEvents.MODIFY_COMMAND.register(cmd -> {
         if (!this.isEnabled() || !c().chatEmotes) {
            return cmd;
         }
         int sp = cmd.indexOf(' ');
         if (sp < 0 || !EMOTE_COMMANDS.contains(cmd.substring(0, sp).toLowerCase(Locale.ROOT))) {
            return cmd;
         }
         return cmd.substring(0, sp + 1) + emotes(cmd.substring(sp + 1));
      });
   }

   private static String emotes(String msg) {
      String[] words = msg.split(" ", -1);
      boolean changed = false;
      for (int i = 0; i < words.length; i++) {
         String r = EMOTES.get(words[i]);
         if (r != null) {
            words[i] = r;
            changed = true;
         }
      }
      return changed ? String.join(" ", words) : msg;
   }

   /** Someone in the party asked for downtime (!dt) at the end of this run. */
   public boolean downtimeRequested() {
      return this.isEnabled() && c().downtime && !this.dtReasons.isEmpty();
   }

   private void onChat(String message) {
      if (END_RUN.matcher(message).find()) {
         if (c().downtime && !this.dtReasons.isEmpty()) {
            Ticks.later(30, () -> {
               Minecraft mc = Minecraft.getInstance();
               String me = mc.player == null ? "" : mc.player.getName().getString();
               for (String[] r : this.dtReasons) {
                  if (r[0].equals(me)) {
                     Chat.command("pc Downtime needed: " + r[1]);
                     break;
                  }
               }
               Map<String, List<String>> byReason = new LinkedHashMap<>();
               for (String[] r : this.dtReasons) {
                  byReason.computeIfAbsent(r[1], k -> new ArrayList<>()).add(r[0]);
               }
               List<String> parts = new ArrayList<>();
               byReason.forEach((reason, names) -> parts.add(String.join(", ", names) + ": " + reason));
               Chat.mod("DT Reasons: " + String.join(", ", parts));
               HudMessage.show("§cPlayers Need DT", 3000L);
               this.dtReasons.clear();
            });
         }
      }
      Matcher m = MESSAGE.matcher(message);
      if (!m.find()) {
         return;
      }
      ChatCommandsConfig c = c();
      Channel channel;
      String name;
      String msg;
      if (m.group(2) != null) {
         if (!c.party) return;
         channel = Channel.PARTY;
         name = m.group(2);
         msg = m.group(3);
      } else if (m.group(5) != null) {
         if (!c.guild) return;
         channel = Channel.GUILD;
         name = m.group(5);
         msg = m.group(7);
      } else if (m.group(9) != null) {
         if (!c.privateMsg) return;
         channel = Channel.PRIVATE;
         name = m.group(9);
         msg = m.group(10);
      } else {
         if (!c.coop) return;
         channel = Channel.COOP;
         name = m.group(12);
         msg = m.group(13);
      }
      if (name == null || msg == null || !msg.startsWith("!")) {
         return;
      }
      Ticks.later(c.delay, () -> this.handle(msg, name, channel));
   }

   private static void reply(Object message, String name, Channel channel) {
      switch (channel) {
         case GUILD -> Chat.command("gc " + message);
         case PARTY -> Chat.command("pc " + message);
         case PRIVATE -> Chat.command("msg " + name + " " + message);
         case COOP -> Chat.command("cc " + message);
      }
   }

   private static Map<String, Boolean> available(Channel channel) {
      ChatCommandsConfig c = c();
      Map<String, Boolean> m = new LinkedHashMap<>();
      m.put("coords", c.coords);
      m.put("boop", c.boop);
      m.put("cf", c.coinFlip);
      m.put("8ball", c.eightBall);
      m.put("dice", c.dice);
      m.put("racism", c.racism);
      m.put("tps", c.tps);
      m.put("time", c.time);
      if (channel == Channel.PARTY) {
         m.put("kick", c.kick);
         m.put("warp", c.warp);
         m.put("allinvite", c.allInvite);
         m.put("pt", c.partyTransfer);
         m.put("m?", c.queueInstance);
         m.put("f?", c.queueInstance);
         m.put("t?", c.queueInstance);
         m.put("demote", c.demote);
         m.put("promote", c.promote);
         m.put("reinvite", c.reinvite);
         m.put("kickoffline", c.kickOffline);
      } else {
         m.put("ping", c.ping);
         if (channel == Channel.PRIVATE) {
            m.put("invite", c.invite);
         }
      }
      return m;
   }

   private void handle(String message, String name, Channel channel) {
      ChatCommandsConfig c = c();
      Minecraft mc = Minecraft.getInstance();
      String[] words = message.substring(1).toLowerCase(Locale.ROOT).split(" ");
      String arg = words.length > 1 && words[1].length() <= 16 ? words[1] : null;
      boolean party = channel == Channel.PARTY;
      boolean leader = party && PartyTracker.isLeader();
      String target = arg != null ? PartyTracker.find(arg) : name;
      switch (words[0]) {
         case "help", "h" -> {
            List<String> on = new ArrayList<>();
            available(channel).forEach((k, v) -> {
               if (v) on.add(k);
            });
            reply("Commands: " + String.join(", ", on), name, channel);
         }
         case "coords", "co" -> {
            if (c.coords) {
               BlockPos p = mc.player == null ? BlockPos.ZERO : mc.player.blockPosition();
               reply("x: " + p.getX() + ", y: " + p.getY() + ", z: " + p.getZ(), name, channel);
            }
         }
         case "boop" -> {
            if (c.boop && arg != null) Chat.command("boop " + arg);
         }
         case "cf" -> {
            if (c.coinFlip) reply(ThreadLocalRandom.current().nextBoolean() ? "heads" : "tails", name, channel);
         }
         case "8ball" -> {
            if (c.eightBall) reply(RESPONSES[ThreadLocalRandom.current().nextInt(RESPONSES.length)], name, channel);
         }
         case "dice" -> {
            if (c.dice) reply(ThreadLocalRandom.current().nextInt(1, 7), name, channel);
         }
         case "racism" -> {
            if (c.racism) reply(name + " is " + ThreadLocalRandom.current().nextInt(1, 101) + "% racist. Racism is not allowed!", name, channel);
         }
         case "ping" -> {
            if (c.ping) reply("Current Ping: " + ServerStats.ping() + "ms", name, channel);
         }
         case "tps" -> {
            if (c.tps) reply(ServerStats.tpsString(), name, channel);
         }
         case "fps" -> {
            if (c.fps) reply("Current FPS: " + mc.getFps(), name, channel);
         }
         case "time" -> {
            if (c.time) reply("Current Time: " + ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z")), name, channel);
         }
         case "location" -> {
            if (c.location) {
               String a = Skyblock.area();
               reply("Current Location: " + (a.isEmpty() ? "Unknown" : a), name, channel);
            }
         }
         case "holding" -> {
            if (c.holding) {
               String held = mc.player == null || mc.player.getMainHandItem().isEmpty() ? "Nothing :(" : Skyblock.strip(mc.player.getMainHandItem().getHoverName().getString());
               reply("Holding: " + held, name, channel);
            }
         }
         case "warp", "w" -> {
            if (leader && c.warp) Chat.command("party warp");
         }
         case "allinvite", "allinv" -> {
            if (leader && c.allInvite) Chat.command("party settings allinvite");
         }
         case "pt", "ptme", "transfer" -> {
            if (leader && c.partyTransfer) Chat.command("party transfer " + target);
         }
         case "promote" -> {
            if (leader && c.promote) Chat.command("party promote " + target);
         }
         case "demote" -> {
            if (leader && c.demote) Chat.command("party demote " + target);
         }
         case "kick", "k" -> {
            if (leader && c.kick) Chat.command("p kick " + target);
         }
         case "kickoffline", "ko" -> {
            if (leader && c.kickOffline) Chat.command("p kickoffline");
         }
         case "f1", "f2", "f3", "f4", "f5", "f6", "f7", "m1", "m2", "m3", "m4", "m5", "m6", "m7", "t1", "t2", "t3", "t4", "t5" -> {
            if (!c.queueInstance || !leader) return;
            String w = words[0];
            int n = w.charAt(1) - '1';
            String instance = switch (w.charAt(0)) {
               case 'f' -> "CATACOMBS_FLOOR_" + FLOORS[n];
               case 'm' -> "MASTER_CATACOMBS_FLOOR_" + FLOORS[n];
               default -> "KUUDRA_" + KUUDRA[n];
            };
            Chat.mod("§8Entering -> §e" + Character.toUpperCase(w.charAt(0)) + w.substring(1));
            Chat.command("joininstance " + instance);
         }
         case "downtime", "dt" -> {
            if (!c.downtime || !party) return;
            String reason = words.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(words, 1, words.length)) : "No reason given";
            for (String[] r : this.dtReasons) {
               if (r[0].equals(name)) {
                  Chat.mod("§6" + name + " §calready has a reminder!");
                  return;
               }
            }
            Chat.mod("§aReminder set for the end of the run!");
            this.dtReasons.add(new String[]{name, reason});
         }
         case "undowntime", "undt" -> {
            if (!c.downtime || !party) return;
            if (!this.dtReasons.removeIf(r -> r[0].equals(name))) {
               Chat.mod("§6" + name + " §chas no reminder set!");
               return;
            }
            Chat.mod("§aReminder removed!");
         }
         case "reinv", "reinvite" -> {
            if (!c.reinvite || !party || !PartyTracker.isLeader()) return;
            Chat.mod("§aReinviting §6" + name + " §ain 5 seconds...");
            Ticks.later(100, () -> Chat.command("p invite " + name));
         }
         case "invite", "inv" -> {
            if (!c.invite || channel != Channel.PRIVATE) return;
            if (c.autoConfirm) {
               Chat.command("p invite " + name);
               return;
            }
            Chat.mod(Component.literal("§aClick on this message to invite " + name + " to your party!").withStyle(s -> s
               .withClickEvent(new ClickEvent.RunCommand("/party invite " + name))
               .withHoverEvent(new HoverEvent.ShowText(Component.literal("§6Click to invite " + name + " to your party.")))));
            mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F)));
         }
         default -> {
         }
      }
   }
}
