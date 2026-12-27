package com.vibeaddons.features.chattweaks;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Skyblock;
import com.vibeaddons.features.dungeons.map.RoomDb;
import com.vibeaddons.features.npcchat.HideNpcChat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.gui.screens.Screen;

/**
 * Chat Tweaks: hides SkyBlock's useless chat spam (NoammAddons' list), your own regex hiders and repeated blank lines,
 * and shows Explosive Shot damage per enemy. Ported from NoammAddons' chat features
 * (https://github.com/Noamm9/NoammAddons, CC0). Ctrl-click copy and chat emotes already live in Chat Copier and
 * Chat Commands.
 */
public final class ChatTweaks extends Feature {
   public static final ChatTweaks INSTANCE = new ChatTweaks();
   private static final Pattern EXPLOSIVE = Pattern.compile("^Your Explosive Shot hit (\\d+) (?:enemy|enemies) for ([\\d,.]+) damage\\.$");

   private static final Pattern COUNTER = Pattern.compile("^ (?:\u00a78)?\\(\\d+\\)$");
   private boolean lastBlank;
   private boolean compacting;
   private String lastKey;
   private int repeats = 1;
   private List<Pattern> custom;

   private ChatTweaks() {
      super("chattweaks", "Chat Tweaks", "Hides useless chat spam and your own regex filters, and shows Explosive Shot damage per enemy", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✉";
   }

   @Override
   public int iconColor() {
      return 0xFF74C0FC;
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
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         if (overlay || !this.isEnabled()) {
            return true;
         }
         String s = Skyblock.strip(message.getString());
         Config c = c();
         if (s.isBlank()) {
            if (c.collapseBlank && this.lastBlank) {
               return false;
            }
            this.lastBlank = true;
            return true;
         }
         if (c.compactRepeats && !this.compacting) {
            String key = message.getString();
            if (key.equals(this.lastKey) && this.removeNewest()) {
               this.repeats++;
               this.compacting = true;
               try {
                  net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                  mc.player.sendSystemMessage(message.copy().append(net.minecraft.network.chat.Component.literal(" §8(" + this.repeats + ")")));
               } catch (Throwable t) {
                  this.compacting = false;
                  return true;
               }
               this.compacting = false;
               return false;
            }
            this.lastKey = key;
            this.repeats = 1;
         }
         // NPC lines are left to Hide NPC Chat; your own hiders below still apply to them.
         if (c.hideUseless && !HideNpcChat.isNpc(s)) {
            for (Pattern p : RoomDb.uselessMessages()) {
               if (p.matcher(s).matches()) {
                  return false;
               }
            }
         }
         for (Pattern p : this.custom()) {
            if (p.matcher(s).find()) {
               return false;
            }
         }
         this.lastBlank = false;
         return true;
      });
      com.vibeaddons.core.util.ChatBus.listen((message, overlay) -> {
         if (overlay || !this.isEnabled() || !c().explosiveShot) {
            return;
         }
         Matcher m = EXPLOSIVE.matcher(Skyblock.strip(message.getString()).trim());
         if (m.find()) {
            int hits = Integer.parseInt(m.group(1));
            double dmg = Double.parseDouble(m.group(2).replace(",", ""));
            double per = hits > 0 ? dmg / hits : dmg;
            Chat.mod("§aExplosive Shot did §e" + format(per) + " §adamage per enemy.");
         }
      });
   }

   /** Removes every earlier copy of the repeated message (with or without its counter) so the repeat replaces them. */
   private boolean removeNewest() {
      try {
         net.minecraft.client.gui.components.ChatComponent chat = com.vibeaddons.features.chatcopier.ChatCopier.chat(net.minecraft.client.Minecraft.getInstance());
         List<?> all = chat.allMessages;
         boolean removed = false;
         for (java.util.Iterator<?> it = all.iterator(); it.hasNext(); ) {
            Object content = com.vibeaddons.features.chatcopier.ChatCopier.call(it.next(), net.minecraft.network.chat.Component.class);
            if (content == null) {
               continue;
            }
            String text = ((net.minecraft.network.chat.Component)content).getString();
            if (text.equals(this.lastKey) || (text.startsWith(this.lastKey) && COUNTER.matcher(text.substring(this.lastKey.length())).matches())) {
               it.remove();
               removed = true;
            }
         }
         if (removed) {
            chat.rescaleChat();
         }
         return removed;
      } catch (Throwable t) {
         return false;
      }
   }

   private static String format(double v) {
      if (v >= 1.0E9) {
         return String.format(Locale.ROOT, "%.2fB", v / 1.0E9);
      }
      if (v >= 1.0E6) {
         return String.format(Locale.ROOT, "%.2fM", v / 1.0E6);
      }
      if (v >= 1.0E3) {
         return String.format(Locale.ROOT, "%.1fk", v / 1.0E3);
      }
      return String.format(Locale.ROOT, "%.0f", v);
   }

   private List<Pattern> custom() {
      if (this.custom == null) {
         List<Pattern> out = new ArrayList<>();
         for (String s : c().hiders) {
            try {
               out.add(Pattern.compile(s));
            } catch (Exception ignored) {
            }
         }
         this.custom = out;
      }
      return this.custom;
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (enabled) {
         RoomDb.ensureLoaded();
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean hideUseless = true;
      public boolean collapseBlank = true;
      public boolean explosiveShot = true;
      /** Repeated messages replace the old line and show a dark gray (count) after them. */
      public boolean compactRepeats = true;
      /** Your own hiders: a message is hidden if any of these regexes is found in it. */
      public List<String> hiders = new ArrayList<>();

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("chattweaks", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("chattweaks", this);
         INSTANCE.custom = null;
      }
   }

   static final class SettingsScreen extends VibeScreen {
      private String draft = "";

      SettingsScreen(Screen parent) {
         super("Chat Tweaks", parent);
      }

      @Override
      protected void buildRows() {
         Config c = Config.get();
         this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
         this.rows.add(new Toggle("Hide useless messages", () -> c.hideUseless, v -> c.hideUseless = v));
         this.rows.add(new Toggle("Collapse repeated blank lines", () -> c.collapseBlank, v -> c.collapseBlank = v));
         this.rows.add(new Toggle("Compact repeated messages", () -> c.compactRepeats, v -> c.compactRepeats = v));
         this.rows.add(new Toggle("Explosive Shot damage per enemy", () -> c.explosiveShot, v -> c.explosiveShot = v));
         this.rows.add(new Header("Your hiders (regex)"));
         this.rows.add(new TextInput("New hider", "regex", 200, () -> this.draft, v -> this.draft = v));
         this.rows.add(new Link("Add it", () -> valid(this.draft) ? "Add" : "Invalid regex", () -> {
            this.add(this.draft);
            return null;
         }));
         for (String h : new ArrayList<>(c.hiders)) {
            this.rows.add(new Link(h, () -> "Remove", () -> {
               c.hiders.remove(h);
               c.save();
               this.rebuild();
               return null;
            }));
         }
      }

      private static boolean valid(String s) {
         if (s == null || s.isBlank()) {
            return false;
         }
         try {
            Pattern.compile(s);
            return true;
         } catch (Exception e) {
            return false;
         }
      }

      private void add(String s) {
         Config c = Config.get();
         if (valid(s) && !c.hiders.contains(s)) {
            c.hiders.add(s);
            c.save();
         }
         this.draft = "";
         this.rebuild();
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
