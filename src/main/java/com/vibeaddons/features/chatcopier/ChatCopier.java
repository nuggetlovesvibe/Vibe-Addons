package com.vibeaddons.features.chatcopier;

import com.vibeaddons.core.util.Keys;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.HudMessage;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Always-on chat copier: with chat open, modifier + click on a message copies the whole message (every wrapped
 * line of it) to the clipboard. Button and modifier are set in the menu's Settings tab.
 */
public final class ChatCopier {
   public static final String[] BUTTONS = {"Left click", "Right click"};
   public static final String[] MODIFIERS = {"Ctrl", "Shift", "Alt", "None"};
   /** GLFW modifier bits for Ctrl, Shift, Alt. */
   private static final int[] MOD_BITS = {0x2, 0x1, 0x4, 0};

   public static final class Config {
      public int button = 0;
      public int modifier = 0;
   }

   private static Config config;

   private ChatCopier() {
   }

   public static Config get() {
      if (config == null) {
         config = JsonConfig.load("chatcopier", Config.class, Config::new);
      }
      return config;
   }

   public static void save() {
      JsonConfig.save("chatcopier", get());
   }

   public static void register() {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (screen instanceof ChatScreen) {
            ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
               Config c = get();
               int want = c.button == 1 ? 1 : 0;
               int bits = MOD_BITS[Math.max(0, Math.min(3, c.modifier))];
               if (Keys.button(e) != want || (bits != 0 && (e.modifiers() & bits) == 0)) {
                  return true;
               }
               String text = messageAt(e.x(), e.y());
               if (text == null) {
                  return true;
               }
               Minecraft.getInstance().keyboardHandler.setClipboard(text);
               HudMessage.show("§aCopied chat message", 1500L);
               return false;
            });
         }
      });
   }

   private static java.lang.reflect.Field chatField;

   /** The HUD's chat component, found by type so it survives renames. */
   public static ChatComponent chat(Minecraft mc) throws Exception {
      Object hud = mc.gui.hud;
      if (chatField == null) {
         for (Class<?> k = hud.getClass(); k != null && chatField == null; k = k.getSuperclass()) {
            for (java.lang.reflect.Field f : k.getDeclaredFields()) {
               if (ChatComponent.class.isAssignableFrom(f.getType())) {
                  f.setAccessible(true);
                  chatField = f;
                  break;
               }
            }
         }
      }
      return (ChatComponent)chatField.get(hud);
   }

   /** First no-argument method on o's class returning the given type (record accessors). */
   public static Object call(Object o, Class<?> type) throws Exception {
      for (java.lang.reflect.Method m : o.getClass().getMethods()) {
         if (m.getParameterCount() == 0 && type.isAssignableFrom(m.getReturnType()) && m.getDeclaringClass() != Object.class) {
            return m.invoke(o);
         }
      }
      return null;
   }

   /** Plain text of the whole chat message under the mouse, or null. */
   static String messageAt(double mx, double my) {
      try {
         Minecraft mc = Minecraft.getInstance();
         ChatComponent chat = chat(mc);
         double scale = mc.options.chatScale().get();
         int lineH = (int)(9.0 * (mc.options.chatLineSpacing().get() + 1.0));
         int height = mc.getWindow().getGuiScaledHeight();
         int width = ChatComponent.getWidth(mc.options.chatWidth().get());
         double cx = mx / scale - 4.0;
         double cy = (height - my - 40.0) / (scale * lineH);
         if (cx < -4.0 || cx > width + 8.0 || cy < 0.0) {
            return null;
         }
         List<?> lines = chat.trimmedMessages;
         int idx = (int)Math.floor(cy) + chat.chatScrollbarPos;
         if (idx < 0 || idx >= lines.size()) {
            return null;
         }
         // Lines are newest-first; a message's last wrapped line (endOfEntry) comes first in the list.
         int msg = -1;
         for (int i = 0; i <= idx; i++) {
            if (Boolean.TRUE.equals(call(lines.get(i), boolean.class))) {
               msg++;
            }
         }
         List<?> all = chat.allMessages;
         if (msg < 0 || msg >= all.size()) {
            return null;
         }
         Object content = call(all.get(msg), net.minecraft.network.chat.Component.class);
         if (content == null) {
            return null;
         }
         String text = ChatFormatting.stripFormatting(((net.minecraft.network.chat.Component)content).getString());
         // Chat Tweaks' compact counter is not part of the real message.
         return com.vibeaddons.features.chattweaks.ChatTweaks.INSTANCE.isEnabled() ? text.replaceFirst(" \\(\\d+\\)$", "") : text;
      } catch (Throwable t) {
         return null;
      }
   }
}
