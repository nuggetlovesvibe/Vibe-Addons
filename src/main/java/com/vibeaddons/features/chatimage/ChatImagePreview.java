package com.vibeaddons.features.chatimage;

import com.vibeaddons.core.opts.Opts;
import com.vibeaddons.core.opts.OptsScreen;
import net.minecraft.client.gui.screens.Screen;

import com.vibeaddons.core.Category;
import com.vibeaddons.core.Feature;
import com.vibeaddons.core.ui.Theme;
import com.vibeaddons.core.util.ChatBus;
import com.vibeaddons.features.cape.CapeImage;
import com.vibeaddons.features.cape.CapeLoader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Image Preview: while chat is open, shows the newest image link from chat as a picture. */
public final class ChatImagePreview extends Feature {
   public static final ChatImagePreview INSTANCE = new ChatImagePreview();
   private static final Pattern URL = Pattern.compile("https?://[^\\s]+?(?:\\.(?:png|jpe?g|gif)(?:\\?[^\\s]*)?|imgur\\.com/[A-Za-z0-9]+|tenor\\.com/[^\\s]+|giphy\\.com/[^\\s]+)", Pattern.CASE_INSENSITIVE);
   private static final long KEEP_MS = 5 * 60_000L;
   private final Map<String, CapeImage> cache = new LinkedHashMap<>();
   private String latest;
   private long latestAt;

   private ChatImagePreview() {
      super("chatimagepreview", "Image Preview in Chat", "When an image link (png, jpg, gif, Imgur, Tenor, Giphy) is posted in chat, shows the picture while your chat is open", Category.MISC, false);
   }

   @Override
   public String icon() {
      return "🖼";
   }

   @Override
   public void init() {
      ChatBus.listen((msg, overlay) -> {
         if (overlay || !this.isEnabled()) return;
         Matcher m = URL.matcher(msg.getString());
         String found = null;
         while (m.find()) found = m.group();
         if (found == null) return;
         String url = CapeLoader.normalize(found);
         this.latest = url;
         this.latestAt = System.currentTimeMillis();
         if (!this.cache.containsKey(url)) {
            if (this.cache.size() >= 8) {
               String old = this.cache.keySet().iterator().next();
               CapeLoader.release(this.cache.remove(old));
            }
            CapeImage img = new CapeImage();
            this.cache.put(url, img);
            CapeLoader.load(url, img);
         }
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof ChatScreen)) return;
         ScreenEvents.afterExtract(screen).register((s, g, mx, my, dt) -> {
            if (!this.isEnabled() || this.latest == null || System.currentTimeMillis() - this.latestAt > (long)(Opts.n("chatimagepreview", "keep", 5) * 60_000L)) return;
            CapeImage img = this.cache.get(this.latest);
            if (img == null || img.state != CapeImage.State.READY) return;
            Identifier tex = img.frame(true, 1.0F);
            if (tex == null) return;
            double z = Opts.n("chatimagepreview", "size", 1.0);
            int maxW = (int)(Math.min(220, w / 3) * z), maxH = (int)(Math.min(160, h / 3) * z);
            float sc = Math.min((float) maxW / img.width, (float) maxH / img.height);
            int iw = Math.max(1, (int) (img.width * sc)), ih = Math.max(1, (int) (img.height * sc));
            int x = w - iw - 8, y = 8;
            Theme.panel(g, x - 3, y - 3, iw + 6, ih + 14);
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0F, 0.0F, iw, ih, img.width, img.height, img.width, img.height);
            String label = Minecraft.getInstance().font.plainSubstrByWidth(this.latest.replaceFirst("https?://", ""), iw);
            g.text(Minecraft.getInstance().font, "§7" + label, x, y + ih + 2, 0xFFFFFFFF, false);
         });
      });
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s.slider("size", "Preview size", 0.5, 2, 0.1, 1.0, v -> String.format(java.util.Locale.ROOT, "%.1fx", v)).slider("keep", "Keep last image for", 1, 30, 1, 5, v -> Math.round(v) + " min"));
   }
}
