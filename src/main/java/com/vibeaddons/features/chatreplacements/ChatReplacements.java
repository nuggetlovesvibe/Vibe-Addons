package com.vibeaddons.features.chatreplacements;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.npcchat.HideNpcChat;
import com.vibeaddons.features.profileviewer.ProfileViewer;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Chat Replacements: shortens dungeon and Party Finder messages and hides chat spam. Port of quoi!'s Chat Replacements
 * (jcnlk), GPL-3.0: see LICENSE-GPL-3.0.txt. Each hide list is merged into one pattern, so a message is matched
 * once per list instead of hundreds of times.
 */
public final class ChatReplacements extends Feature {
   public static final ChatReplacements INSTANCE = new ChatReplacements();
   private static final Pattern RARE_DROP = Pattern.compile(
      "^RARE DROP! (?:\\d+x )?(?:Machine Gun Shortbow|Beating Heart|Zombie Commander Boots|Skeleton Lord Chestplate|Earth Shard)(?: x\\d+)?(?: \\(.+\\))?$");
   private static final Pattern PF_CLASS = Pattern.compile("^Party Finder > (.+?) set their class to (\\w+) Level (\\d+)!$");
   private static final Pattern PF_JOIN = Pattern.compile("^Party Finder > (.+?) joined the dungeon group! \\((\\w+) Level (\\d+)\\)$");
   private static final Pattern NON_RANK_INVITE = Pattern.compile(
      "^(.+?) has invited you to join their party!\\nYou have 60 seconds to accept\\. Click here to join!.*$", Pattern.DOTALL);
   private static final String DISCORD_WARNING = "Please be mindful of Discord links in chat as they may pose a security risk";
   private static final String MICROSOFT_WARNING = "You should NEVER enter your Microsoft account details anywhere but on official Microsoft services!";

   private static Pattern dungeonHide;
   private static Pattern formattedHide;
   private static Pattern plainHide;
   private static final List<Pattern> REPLACE = new ArrayList<>();
   private static final List<String> REPLACE_WITH = new ArrayList<>();
   private static final Map<String, String> PARTY_FINDER = new HashMap<>();
   private static boolean loaded;
   /** RGB of each of the 16 chat colors → its § code. */
   private static final Map<Integer, Character> CODES = new HashMap<>();

   static {
      for (char ch : "0123456789abcdef".toCharArray()) {
         ChatFormatting f = ChatFormatting.getByCode(ch);
         TextColor tc = f == null ? null : TextColor.fromLegacyFormat(f);
         if (tc != null) {
            CODES.put(tc.getValue(), ch);
         }
      }
   }

   private ChatReplacements() {
      super("chatreplacements", "Chat Replacements", "Hides dungeon spam, shortens Party Finder messages and hides chat spam", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✎";
   }

   @Override
   public int iconColor() {
      return 0xFFFF77FF;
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
      Config c = Config.get();
      if (c.hideNpc != null) {
         if (c.hideNpc && this.isEnabled()) {
            HideNpcChat.INSTANCE.setEnabled(true);
         }
         c.hideNpc = null;
         c.save();
      }
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return true;
         }
         try {
            return !this.handle(message);
         } catch (Throwable t) {
            return true;
         }
      });
   }

   /** Loads the pattern lists the first time they are needed. */
   private static synchronized void load() {
      if (loaded) {
         return;
      }
      loaded = true;
      try (InputStream in = ChatReplacements.class.getResourceAsStream("/assets/vibeaddons/chatreplacements.json")) {
         JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         dungeonHide = merge(o.getAsJsonArray("dungeonHide"));
         formattedHide = merge(o.getAsJsonArray("formattedHide"));
         plainHide = merge(o.getAsJsonArray("plainHide"));
         for (JsonElement e : o.getAsJsonArray("dungeonReplace")) {
            JsonArray a = e.getAsJsonArray();
            REPLACE.add(Pattern.compile(a.get(0).getAsString()));
            REPLACE_WITH.add(a.get(1).getAsString());
         }
         for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("partyFinder").entrySet()) {
            PARTY_FINDER.put(e.getKey(), e.getValue().getAsString());
         }
      } catch (Throwable t) {
         org.slf4j.LoggerFactory.getLogger("vibeaddons").warn("[Vibe Addons] Chat Replacements patterns failed to load", t);
      }
   }

   /** One alternation of every pattern in the list. */
   private static Pattern merge(JsonArray list) {
      StringBuilder sb = new StringBuilder();
      for (JsonElement e : list) {
         if (!sb.isEmpty()) {
            sb.append('|');
         }
         sb.append("(?:").append(e.getAsString()).append(')');
      }
      return Pattern.compile(sb.toString());
   }

   /** True when the message is hidden (a replacement, if any, has already been sent). */
   private boolean handle(Component message) {
      load();
      Config c = c();
      String plain = Skyblock.strip(message.getString());
      if (c.hideNonRankInvites) {
         Matcher m = NON_RANK_INVITE.matcher(plain);
         if (m.matches() && m.group(1).indexOf('[') < 0) {
            return true;
         }
      }
      if (HideNpcChat.isNpc(plain)) {
         return false; // left to Hide NPC Chat
      }
      if (c.dungeonMode != 2) {
         for (int i = 0; i < REPLACE.size(); i++) {
            Matcher m = REPLACE.get(i).matcher(plain);
            if (m.find()) {
               if (c.dungeonMode == 1) {
                  String text = m.group().replaceAll(REPLACE.get(i).pattern(), REPLACE_WITH.get(i));
                  Chat.local(Component.literal("§dDungeon §8» " + text));
               }
               return true;
            }
         }
         if (RARE_DROP.matcher(plain).matches() || dungeonHide != null && dungeonHide.matcher(plain).find()) {
            return true;
         }
      }
      if (c.partyFinder) {
         String pf = PARTY_FINDER.get(plain);
         if (pf != null) {
            Chat.local(Component.literal(pf));
            return true;
         }
         Matcher m = PF_CLASS.matcher(plain);
         if (m.find()) {
            Chat.local(Component.literal("§dPF > ").append(ProfileViewer.clickableName("§b", m.group(1))).append(" §echanged to §b" + m.group(2) + " " + m.group(3) + "§e!"));
            return true;
         }
         m = PF_JOIN.matcher(plain);
         if (m.find()) {
            Chat.local(Component.literal("§dPF > ").append(ProfileViewer.clickableName("§b", m.group(1))).append(" §ejoined the group! (§b" + m.group(2) + " " + m.group(3) + "§e)"));
            return true;
         }
      }
      if (c.hideUseless) {
         if (plain.isBlank() || plain.contains(MICROSOFT_WARNING)) {
            return true;
         }
         if (plainHide != null && plainHide.matcher(plain).find()) {
            return true;
         }
         if (formattedHide != null && formattedHide.matcher(legacy(message)).find()) {
            return true;
         }
         if (plain.contains(DISCORD_WARNING)) {
            Chat.local(Component.literal(legacy(message).replace(DISCORD_WARNING, "").trim()));
            return true;
         }
      }
      return false;
   }

   /** The message with § codes, as Hypixel sends it: each part after the first starts with §r. */
   private static String legacy(Component message) {
      StringBuilder sb = new StringBuilder();
      message.visit((Style style, String text) -> {
         if (text.isEmpty()) {
            return Optional.empty();
         }
         if (!sb.isEmpty()) {
            sb.append("§r");
         }
         TextColor color = style.getColor();
         if (color != null) {
            Character code = CODES.get(color.getValue());
            if (code != null) {
               sb.append('§').append(code.charValue());
            }
         }
         if (style.isBold()) {
            sb.append("§l");
         }
         if (style.isItalic()) {
            sb.append("§o");
         }
         if (style.isUnderlined()) {
            sb.append("§n");
         }
         if (style.isStrikethrough()) {
            sb.append("§m");
         }
         if (style.isObfuscated()) {
            sb.append("§k");
         }
         sb.append(text);
         return Optional.empty();
      }, Style.EMPTY);
      return sb.toString();
   }

   public static final class Config {
      private static Config instance;
      /** Shortened dungeon messages (blessings, essence, keys...): 0 hide, 1 show short version, 2 leave alone. */
      public int dungeonMode = 0;
      public boolean partyFinder = true;
      public boolean hideUseless = false;
      public boolean hideNonRankInvites = false;
      /** Old setting, moved to the Hide NPC Chat module once by init. */
      public Boolean hideNpc;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("chatreplacements", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("chatreplacements", this);
      }
   }

   static final String[] DUNGEON_MODES = {"Hide", "Shorten", "Show normally"};

   static final class SettingsScreen extends VibeScreen {
      SettingsScreen(Screen parent) {
         super("Chat Replacements", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Dropdown("Dungeon spam (blessings, essence, keys)", DUNGEON_MODES, () -> c.dungeonMode, v -> c.dungeonMode = v));
         this.rows.add(new Toggle("Cleaner Party Finder messages", () -> c.partyFinder, v -> c.partyFinder = v));
         this.rows.add(new Toggle("Hide useless messages", () -> c.hideUseless, v -> c.hideUseless = v));
         this.rows.add(new Toggle("Hide invites from players without a rank", () -> c.hideNonRankInvites, v -> c.hideNonRankInvites = v));
      }

      @Override
      protected void save() {
         Config.get().save();
      }
   }
}
