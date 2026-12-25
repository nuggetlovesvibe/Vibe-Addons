package com.vibeaddons.features.chatsearch;

import com.mojang.blaze3d.platform.InputConstants;
import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.ui.Draw;
import com.vibeaddons.core.ui.Fonts;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.util.Chat;
import com.vibeaddons.core.util.Keys;
import com.vibeaddons.core.util.Skyblock;
import java.util.Locale;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Chat Search: Ctrl+F in the open chat shows only matching messages, and buttons above the chat box show one channel
 * and send to it. Messages are only left out of the drawn list (mixin/chatsearch), never removed from the history.
 */
public final class ChatSearch extends Feature {
   public static final ChatSearch INSTANCE = new ChatSearch();
   private static final String[] CHANNELS = {"All", "Party", "Guild", "Co-op", "DMs"};
   /** Optional leading time stamp, then the channel's prefix as Hypixel writes it. */
   private static final Pattern[] MATCH = {
      null,
      Pattern.compile("^(?:\\[[\\d: APMapm]+] ?)?(?:Party|P) > .*", Pattern.DOTALL),
      Pattern.compile("^(?:\\[[\\d: APMapm]+] ?)?(?:Guild|G|Officer|O) > .*", Pattern.DOTALL),
      Pattern.compile("^(?:\\[[\\d: APMapm]+] ?)?Co-op > .*", Pattern.DOTALL),
      Pattern.compile("^(?:\\[[\\d: APMapm]+] ?)?(?:From|To) .+?: .*", Pattern.DOTALL)
   };
   private static final String[] SEND = {null, "pc ", "gc ", "cc ", "r "};
   private static final int BTN_H = 11;
   private static final int SEARCH_W = 110;
   private static final Pattern CODES = Pattern.compile("§.");

   /** Chosen channel. Kept while the game runs so the next chat you open is still on it. */
   private static int channel;
   private static boolean searching;
   private static String query = "";
   /** Lower-case words every shown message must contain. */
   private static String[] words = {};
   private static EditBox box;
   /** Set while the chat is open; the chat on the HUD always shows everything. */
   private static boolean open;
   private static long refreshAt;
   private static final int[][] BUTTONS = new int[CHANNELS.length][];

   private ChatSearch() {
      super("chatsearch", "Chat Search", "Ctrl+F searches chat, and buttons show or talk in one channel: party, guild, co-op or DMs", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "⌕";
   }

   @Override
   public int iconColor() {
      return 0xFF8CE99A;
   }

   @Override
   protected void onToggle(boolean enabled) {
      channel = 0;
      clearSearch();
   }

   /** Whether this message is drawn (called for each message by ChatFilterMixin). */
   public static boolean shows(Component message) {
      if (!open || !INSTANCE.isEnabled() || channel == 0 && words.length == 0) {
         return true;
      }
      String text = CODES.matcher(message.getString()).replaceAll("");
      return matches(channel, words, text);
   }

   static boolean matches(int channel, String[] words, String text) {
      if (channel > 0 && !MATCH[channel].matcher(text.strip()).matches()) {
         return false;
      }
      if (words.length > 0) {
         String lower = text.toLowerCase(Locale.ROOT);
         for (String w : words) {
            if (!lower.contains(w)) {
               return false;
            }
         }
      }
      return true;
   }

   private static void refresh() {
      refreshAt = 0L;
      Minecraft.getInstance().gui.hud.getChat().rescaleChat();
   }

   private static void clearSearch() {
      searching = false;
      query = "";
      words = new String[0];
      box = null;
   }

   private static void setQuery(String q) {
      query = q;
      String t = q.trim().toLowerCase(Locale.ROOT);
      words = t.isEmpty() ? new String[0] : t.split("\\s+");
      // A long history takes a moment to lay out again, so wait for a pause in typing.
      refreshAt = System.currentTimeMillis() + 120L;
   }

   @Override
   public void init() {
      Config.get();
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof ChatScreen chat) || !this.isEnabled()) {
            return;
         }
         boolean first = !open;
         open = true;
         EditBox input = input(chat);
         box = new EditBox(mc.font, searchX() + 4, h - 26, SEARCH_W - 8, BTN_H - 2, Component.literal("Search chat"));
         box.setBordered(false);
         box.setMaxLength(80);
         box.setValue(query);
         box.setResponder(ChatSearch::setQuery);
         box.visible = searching;
         Screens.getWidgets(screen).add(box);
         if (searching) {
            focus(chat, input, true);
         }
         ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> !this.key(chat, input, e));
         ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> Keys.button(e) != 0 || !this.click(chat, input, e.x(), e.y()));
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> this.draw(g, s.height, mx, my));
         ScreenEvents.remove(screen).register(s -> {
            boolean filtered = channel != 0 || words.length > 0;
            open = false;
            clearSearch();
            if (filtered) {
               refresh();
            }
         });
         if (first && channel != 0) {
            refresh();
         }
      });
      ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
         if (this.isEnabled() && Config.get().buttons && Config.get().talk && channel != 0 && Skyblock.onHypixel() && Minecraft.getInstance().gui.screen() instanceof ChatScreen) {
            Chat.command(SEND[channel] + message);
            return false;
         }
         return true;
      });
   }

   private static EditBox input(ChatScreen chat) {
      for (Object o : chat.children()) {
         if (o instanceof EditBox e) {
            return e;
         }
      }
      return null;
   }

   private static void focus(ChatScreen chat, EditBox input, boolean search) {
      if (input != null) {
         input.setCanLoseFocus(search);
      }
      chat.setFocused(search ? box : input);
      if (input != null) {
         input.setFocused(!search);
      }
   }

   private void toggleSearch(ChatScreen chat, EditBox input, boolean on) {
      searching = on;
      if (box == null) {
         return;
      }
      box.visible = on;
      if (!on) {
         box.setValue("");
         query = "";
         words = new String[0];
         refresh();
      }
      focus(chat, input, on);
   }

   /** True when the key was used here. */
   private boolean key(ChatScreen chat, EditBox input, KeyEvent e) {
      if (!this.isEnabled() || box == null) {
         return false;
      }
      if (e.key() == InputConstants.KEY_F && e.hasControlDown()) {
         this.toggleSearch(chat, input, !searching || chat.getFocused() != box);
         return true;
      }
      if (!searching || chat.getFocused() != box) {
         return false;
      }
      if (e.key() == InputConstants.KEY_ESCAPE) {
         this.toggleSearch(chat, input, false);
         return true;
      }
      if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER || e.key() == InputConstants.KEY_TAB) {
         // Back to the message box, keeping the results on screen.
         focus(chat, input, false);
         return true;
      }
      // Page up/down still scroll the chat; everything else belongs to the search box, not the message being written.
      if (e.key() == InputConstants.KEY_PAGEUP || e.key() == InputConstants.KEY_PAGEDOWN) {
         return false;
      }
      box.keyPressed(e);
      return true;
   }

   private boolean click(ChatScreen chat, EditBox input, double mx, double my) {
      if (!this.isEnabled() || my < chat.height - 28 || my >= chat.height - 28 + BTN_H) {
         return false;
      }
      if (Config.get().buttons) {
         for (int i = 0; i < CHANNELS.length; i++) {
            int[] b = BUTTONS[i];
            if (b != null && mx >= b[0] && mx < b[1]) {
               channel = channel == i ? 0 : i;
               refresh();
               return true;
            }
         }
      }
      if (mx >= searchX() && mx < searchX() + (searching ? SEARCH_W : 14)) {
         if (searching) {
            focus(chat, input, true);
         } else {
            this.toggleSearch(chat, input, true);
         }
         return true;
      }
      return false;
   }

   private static int searchX() {
      if (!Config.get().buttons) {
         return 2;
      }
      int x = 2;
      for (String c : CHANNELS) {
         x += Fonts.width(Minecraft.getInstance().font, c) + 10;
      }
      return x + 2;
   }

   private void draw(GuiGraphicsExtractor g, int h, int mx, int my) {
      if (!this.isEnabled()) {
         return;
      }
      if (refreshAt != 0L && System.currentTimeMillis() >= refreshAt) {
         refresh();
      }
      Minecraft mc = Minecraft.getInstance();
      int y = h - 28;
      if (Config.get().buttons) {
         int x = 2;
         for (int i = 0; i < CHANNELS.length; i++) {
            int w = Fonts.width(mc.font, CHANNELS[i]) + 8;
            BUTTONS[i] = new int[]{x, x + w};
            boolean hover = mx >= x && mx < x + w && my >= y && my < y + BTN_H;
            Draw.roundFill(g, x, y, w, BTN_H, 3, channel == i ? Theme.accent() : hover ? 0xB0404050 : 0x90101018);
            Fonts.text(g, mc.font, CHANNELS[i], x + 4, y + 1, channel == i || hover ? 0xFFFFFFFF : 0xFFB8B8C4, false);
            x += w + 2;
         }
      }
      int sx = searchX();
      if (searching) {
         Draw.roundFill(g, sx, y, SEARCH_W, BTN_H, 3, 0xB0101018);
         Draw.roundOutline(g, sx, y, SEARCH_W, BTN_H, 3, Theme.accent());
         if (box != null) {
            if (box.getValue().isEmpty()) {
               g.text(mc.font, "Search chat...", box.getX(), box.getY(), 0xFF777784, false);
            }
            // Drawn again over our background.
            box.extractRenderState(g, mx, my, 0.0F);
         }
      } else {
         boolean hover = mx >= sx && mx < sx + 14 && my >= y && my < y + BTN_H;
         Draw.roundFill(g, sx, y, 14, BTN_H, 3, hover ? 0xB0404050 : 0x90101018);
         // A small magnifier, so it doesn't depend on the font having the symbol.
         int c = hover ? 0xFFFFFFFF : 0xFFB8B8C4;
         Draw.roundOutline(g, sx + 4, y + 2, 6, 6, 3, c);
         g.fill(sx + 9, y + 7, sx + 10, y + 8, c);
         g.fill(sx + 10, y + 8, sx + 11, y + 9, c);
      }
   }

   public static final class Config {
      private static Config instance;
      public boolean buttons = true;
      /** Messages go to the chosen channel. */
      public boolean talk = true;

      public static Config get() {
         if (instance == null) {
            instance = JsonConfig.load("chatsearch", Config.class, Config::new);
         }
         return instance;
      }

      public void save() {
         JsonConfig.save("chatsearch", this);
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new VibeScreen("Chat Search", parent) {
         @Override
         protected void buildRows() {
            Config c = Config.get();
            this.rows.add(new Toggle("Enabled", INSTANCE::isEnabled, INSTANCE::setEnabled));
            this.rows.add(new Toggle("Channel buttons", () -> c.buttons, v -> {
               c.buttons = v;
               channel = 0;
            }));
            this.rows.add(new Toggle("Talk in the chosen channel", () -> c.talk, v -> c.talk = v));
         }

         @Override
         protected String headerHint() {
            return "Ctrl+F in chat to search";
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
      };
   }
}
