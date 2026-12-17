package com.vibeaddons.features.cape;

import com.mojang.blaze3d.platform.NativeImage;
import com.vibeaddons.VibeAddons;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Wavey Capes support. Wavey Capes draws the player's normal cape texture (the vanilla 64x32 layout, any multiple
 * of it for HD) with its own physics. Vibe capes are any image plus a crop, so with Wavey Capes installed each
 * cape frame is converted once into a vanilla-layout texture and put in the player's skin as their cape; our own
 * cape layer then steps aside and Wavey Capes (or the vanilla cape layer) draws it.
 */
public final class WaveyCapesCompat {
   private static Boolean loaded;
   private static final Map<String, Identifier> CONVERTED = new HashMap<>();
   private static int next;

   private WaveyCapesCompat() {
   }

   public static boolean active() {
      if (loaded == null) {
         FabricLoader l = FabricLoader.getInstance();
         loaded = l.isModLoaded("waveycapes") || l.isModLoaded("wavey-capes") || l.isModLoaded("wavey_capes");
      }
      return loaded && CapeConfig.get().waveyCapes;
   }

   /** Called after the player's render state is filled: swaps their cape texture for the Vibe cape. */
   public static void apply(AvatarRenderState s) {
      if (!active() || s.isInvisible || !CapeFeature.INSTANCE.isEnabled() || s.skin == null) {
         return;
      }
      CapeFeature.View view = CapeFeature.INSTANCE.viewFor(s);
      if (view == null) {
         return;
      }
      CapeConfig c = CapeConfig.get();
      Identifier frame = view.img().frame(c.animate, c.speed);
      if (frame == null) {
         return;
      }
      Identifier tex = convert(frame, view.uv());
      if (tex == null) {
         return;
      }
      PlayerSkin k = s.skin;
      s.skin = new PlayerSkin(k.body(), new ClientAsset.ResourceTexture(tex, tex), k.elytra(), k.model(), k.secure());
      s.showCape = true;
   }

   private static Identifier convert(Identifier frame, float[] uv) {
      String key = frame + "|" + uv[0] + "," + uv[1] + "," + uv[2] + "," + uv[3];
      Identifier done = CONVERTED.get(key);
      if (done != null) {
         return done;
      }
      Minecraft mc = Minecraft.getInstance();
      AbstractTexture src = mc.getTextureManager().getTexture(frame);
      if (!(src instanceof DynamicTexture dyn) || dyn.getPixels() == null) {
         return null;
      }
      NativeImage in = dyn.getPixels();
      int sw = in.getWidth();
      // Crop size in source pixels decides the resolution: 10 px of cape face per k.
      int cropW = Math.max(1, Math.round((uv[1] - uv[0]) * sw));
      int k = Math.max(1, Math.min(16, Math.round(cropW / 10.0F)));
      DynamicTexture out = new DynamicTexture(() -> "vibeaddons wavey cape", 64 * k, 32 * k, true);
      NativeImage o = out.getPixels();
      // Vanilla cape layout (in 1/64 units): outside face (1,1)-(11,17), inside face (12,1)-(22,17),
      // top (1,0)-(11,1), bottom (11,0)-(21,1), right side (0,1)-(1,17), left side (11,1)-(12,17).
      fill(o, in, uv, k, 1, 1, 10, 16, false);
      fill(o, in, uv, k, 12, 1, 10, 16, true);
      int K = k;
      for (int px = 0; px < 10 * K; px++) {
         for (int py = 0; py < K; py++) {
            o.setPixel(K + px, py, o.getPixel(K + px, K));                // top: first row of the face
            o.setPixel(11 * K + px, py, o.getPixel(K + px, 17 * K - 1)); // bottom: last row of the face
         }
      }
      for (int py = 0; py < 16 * K; py++) {
         for (int px = 0; px < K; px++) {
            o.setPixel(px, K + py, o.getPixel(K, K + py));                // right side: first column
            o.setPixel(11 * K + px, K + py, o.getPixel(11 * K - 1, K + py)); // left side: last column
         }
      }
      out.upload();
      Identifier id = VibeAddons.id("wavey_cape_" + next++);
      mc.getTextureManager().register(id, out);
      if (CONVERTED.size() > 256) {
         // Old frames get re-made if needed. Free their textures too (next tick, after this frame), or every clear
         // leaked up to 256 textures.
         Identifier[] old = CONVERTED.values().toArray(new Identifier[0]);
         CONVERTED.clear();
         mc.execute(() -> {
            for (Identifier stale : old) {
               mc.getTextureManager().release(stale);
            }
         });
      }
      CONVERTED.put(key, id);
      return id;
   }

   /** Copies the cropped image into a face of w x h cape units at (x, y), optionally mirrored. */
   private static void fill(NativeImage o, NativeImage in, float[] uv, int k, int x, int y, int w, int h, boolean mirror) {
      int sw = in.getWidth();
      int sh = in.getHeight();
      int pw = w * k;
      int ph = h * k;
      for (int py = 0; py < ph; py++) {
         float fv = uv[2] + (uv[3] - uv[2]) * (py + 0.5F) / ph;
         int sy = Math.max(0, Math.min(sh - 1, (int)(fv * sh)));
         for (int px = 0; px < pw; px++) {
            float t = (px + 0.5F) / pw;
            if (mirror) {
               t = 1.0F - t;
            }
            float fu = uv[0] + (uv[1] - uv[0]) * t;
            int sx = Math.max(0, Math.min(sw - 1, (int)(fu * sw)));
            o.setPixel(x * k + px, y * k + py, in.getPixel(sx, sy) | 0xFF000000);
         }
      }
   }

}
