package com.vibeaddons.features.chatpeek;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.VibeAddons;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.VibeScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Chat Peek: a key that shows the full chat (no fading) without opening the chat box, so you can keep moving. */
public final class ChatPeek extends Feature {
   public static final ChatPeek INSTANCE = new ChatPeek();
   public static final String[] MODES = {"Hold", "Toggle"};

   public static final class Config {
      public int mode = 0;
      /** Scroll the chat with the mouse wheel while peeking. */
      public boolean scroll = true;
      /** Grow the chat to the full screen height while peeking. */
      public boolean fullHeight = true;
      /** How tall the peeked chat is, in % of the screen height (100 = up to the top). */
      public int heightPercent = 100;
   }

   private static Config config;
   public static KeyMapping key;
   private static boolean peeking;

   private ChatPeek() {
      super("chatpeek", "Chat Peek", "Hold a key to see the whole chat, full screen height, without opening it", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "✉";
   }

   @Override
   public int iconColor() {
      return 0xFF9FE8A8;
   }

   static Config c() {
      if (config == null) {
         config = JsonConfig.load("chatpeek", Config.class, Config::new);
      }
      return config;
   }

   @Override
   protected void onToggle(boolean enabled) {
      stop();
   }

   @Override
   public void init() {
      c();
      // Z by default.
      key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vibeaddons.chatpeek", InputConstants.Type.KEYSYM, InputConstants.KEY_Z, VibeAddons.KEY_CATEGORY));
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         boolean on = peeking;
         if (!this.isEnabled() || mc.player == null) {
            on = false;
            while (key.consumeClick()) {
            }
         } else if (c().mode == 1) {
            while (key.consumeClick()) {
               on = !on;
            }
         } else {
            while (key.consumeClick()) {
            }
            on = key.isDown();
         }
         if (peeking && !on) {
            stop();
         }
         peeking = on;
      });
   }

   private static void stop() {
      if (peeking) {
         peeking = false;
         Minecraft.getInstance().gui.hud.getChat().resetChatScroll();
      }
   }

   public static boolean peeking() {
      return peeking && Minecraft.getInstance().gui.screen() == null;
   }

   public static boolean fullHeight() {
      return c().fullHeight;
   }

   public static int heightPercent() {
      return Math.max(10, Math.min(100, c().heightPercent));
   }

   /** Scroll while peeking: returns true if the scroll was used. */
   public static boolean scroll(double amount) {
      if (!peeking() || !c().scroll || amount == 0.0) {
         return false;
      }
      Minecraft.getInstance().gui.hud.getChat().scrollChat(amount > 0.0 ? 1 : -1);
      return true;
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Chat Peek", parent) {
         @Override
         protected void buildRows() {
            Config c = c();
            this.rows.add(new Toggle("Enabled", ChatPeek.INSTANCE::isEnabled, ChatPeek.INSTANCE::setEnabled));
            this.rows.add(new Keybind("Peek key", key));
            this.rows.add(new Dropdown("Key mode", MODES, () -> c.mode, v -> c.mode = v));
            this.rows.add(new Toggle("Taller chat while peeking", () -> c.fullHeight, v -> c.fullHeight = v));
            this.rows.add(new Slider("Peek height", 10.0, 100.0, 5.0, () -> c.heightPercent, v -> c.heightPercent = (int)Math.round(v), v -> Math.round(v) + "% of screen"));
            this.rows.add(new Toggle("Scroll chat while peeking", () -> c.scroll, v -> c.scroll = v));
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
            JsonConfig.save("chatpeek", c());
         }
      };
   }
}
