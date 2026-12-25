package com.vibeaddons.features.chatextender;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.minecraft.client.gui.screens.Screen;

/** Chat Extender: keeps more chat lines than vanilla's 100, so older messages can be scrolled back to. */
public final class ChatExtender extends Feature {
   public static final ChatExtender INSTANCE = new ChatExtender();
   public static final String[] SIZES = {"100 (vanilla)", "250", "500", "1,000", "2,500", "5,000", "10,000", "All chats"};
   private static final int[] LIMITS = {100, 250, 500, 1000, 2500, 5000, 10000, Integer.MAX_VALUE};

   public static final class Config {
      public int size = 3;
      /** Keep the messages when you leave a server. */
      public boolean keep = false;
   }

   private static Config config;

   private ChatExtender() {
      super("chatextender", "Chat Extender", "Keeps chat history longer so you can scroll back to older messages", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "☰";
   }

   @Override
   public int iconColor() {
      return 0xFF9FD0E8;
   }

   static Config c() {
      if (config == null) {
         config = JsonConfig.load("chatextender", Config.class, Config::new);
      }
      return config;
   }

   @Override
   public void init() {
      c();
   }

   public static boolean keep() {
      return INSTANCE.isEnabled() && c().keep;
   }

   /** The chat line limit to use in place of vanilla's 100. */
   public static int limit(int vanilla) {
      if (!INSTANCE.isEnabled()) {
         return vanilla;
      }
      int i = Math.max(0, Math.min(LIMITS.length - 1, c().size));
      return LIMITS[i];
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Chat Extender", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", ChatExtender.INSTANCE::isEnabled, ChatExtender.INSTANCE::setEnabled));
            this.rows.add(new Dropdown("Chat saved", SIZES, () -> c.size, v -> c.size = v));
            this.rows.add(new Toggle("Keep chat after disconnecting", () -> c.keep, v -> c.keep = v));
         }

         @Override
         protected boolean canReset() {
            return true;
         }

         @Override
         protected boolean reset() {
            JsonConfig.assign(c(), new Config());
            this.rebuild();
            return true;
         }

         @Override
         protected void save() {
            JsonConfig.save("chatextender", c());
         }
      };
   }
}
