package com.vibeaddons.core.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.vibeaddons.VibeAddons;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.slf4j.LoggerFactory;

/**
 * Runs our own full-screen effects (assets/vibeaddons/post_effect) on the finished world picture, before the HUD.
 * Vanilla only reads an effect's settings from its json, so changed settings are written to a fresh uniform buffer.
 */
public final class PostFx {
   private static final Set<String> FAILED = new HashSet<>();
   /** Values last written per effect and uniform group, with the chain they went into (a resource reload makes a new one). */
   private static final Map<String, Written> WRITTEN = new HashMap<>();

   private record Written(PostChain chain, float[] values) {
   }

   private PostFx() {
   }

   /** The effect's chain, or null when it can't be used (still loading, or it failed once). */
   public static PostChain chain(String effect) {
      if (FAILED.contains(effect)) {
         return null;
      }
      PostChain chain = Minecraft.getInstance().getShaderManager().getPostChain(VibeAddons.id(effect), LevelTargetBundle.MAIN_TARGETS);
      if (chain == null) {
         FAILED.add(effect);
         LoggerFactory.getLogger("vibeaddons").warn("Screen effect {} couldn't be loaded, leaving it off", effect);
      }
      return chain;
   }

   /** Sets a uniform group to these floats, which must be laid out the way the shader declares them (std140). */
   public static void set(String effect, PostChain chain, String group, float... values) {
      String key = effect + "/" + group;
      Written last = WRITTEN.get(key);
      if (last != null && last.chain == chain && Arrays.equals(last.values, values)) {
         return;
      }
      int size = (values.length + 3) / 4 * 16;
      ByteBuffer data = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
      for (float v : values) {
         data.putFloat(v);
      }
      data.position(0).limit(size);
      for (PostPass pass : chain.passes) {
         GpuBuffer old = pass.customUniforms.get(group);
         if (old != null) {
            pass.customUniforms.put(group, RenderSystem.getDevice().createBuffer(() -> "Vibe Addons " + key, GpuBuffer.USAGE_UNIFORM, data.duplicate().order(ByteOrder.nativeOrder())));
            old.close();
         }
      }
      WRITTEN.put(key, new Written(chain, values.clone()));
   }

   /** Draws the effect. An effect that throws is switched off until the game restarts. */
   public static void run(String effect, PostChain chain) {
      Minecraft mc = Minecraft.getInstance();
      try {
         chain.process(mc.gameRenderer.mainRenderTarget(), mc.gameRenderer.resourcePool);
      } catch (Throwable t) {
         FAILED.add(effect);
         LoggerFactory.getLogger("vibeaddons").error("Screen effect {} failed, leaving it off", effect, t);
      }
   }

   /** Lets effects that failed try again, e.g. after changing their settings. */
   public static void retry(String effect) {
      FAILED.remove(effect);
   }
}
