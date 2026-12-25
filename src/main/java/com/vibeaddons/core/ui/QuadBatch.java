package com.vibeaddons.core.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Many plain colour rectangles submitted to the GUI as ONE element. Emits exactly the same vertices, in the same
 * order, as the equivalent {@code g.fill}/{@code g.fillGradient} calls (same pipeline, texture, pose and scissor),
 * so the picture is identical. Vanilla places every GUI element by scanning the elements already on screen, so
 * hundreds of 1-pixel fills per rounded shape made menu frames cost O(n²); one element per shape avoids that.
 */
final class QuadBatch implements GuiElementRenderState {
   private static final RenderPipeline PIPELINE = RenderPipelines.GUI;
   private final Matrix3x2f pose;
   private final ScreenRectangle scissor;
   private final Shape shape;
   private final ScreenRectangle bounds;

   private QuadBatch(GuiGraphicsExtractor g, Shape shape) {
      this.pose = new Matrix3x2f(g.pose());
      this.scissor = g.scissorStack.peek();
      this.shape = shape;
      ScreenRectangle r = new ScreenRectangle(shape.minX, shape.minY, shape.maxX - shape.minX, shape.maxY - shape.minY).transformMaxBounds(this.pose);
      this.bounds = this.scissor != null ? this.scissor.intersection(r) : r;
   }

   /** Hands a shape to the GUI renderer with the current pose and scissor. Nothing is drawn if it holds no quads. */
   static void submit(GuiGraphicsExtractor g, Shape shape) {
      if (shape.n > 0) {
         g.guiRenderState.addGuiElement(new QuadBatch(g, shape));
      }
   }

   /** The rectangles themselves. Never changed once submitted, so one shape can be drawn again every frame. */
   static final class Shape {
      /** x0, y0, x1, y1, col1, col2 per quad. */
      private int[] q = new int[96];
      private int n;
      private int minX = Integer.MAX_VALUE;
      private int minY = Integer.MAX_VALUE;
      private int maxX = Integer.MIN_VALUE;
      private int maxY = Integer.MIN_VALUE;

      /** Same as {@code g.fill(x0, y0, x1, y1, color)}. */
      void fill(int x0, int y0, int x1, int y1, int color) {
         // GuiGraphicsExtractor.fill orders the corners this way before building the quad.
         if (x0 < x1) {
            int t = x0;
            x0 = x1;
            x1 = t;
         }
         if (y0 < y1) {
            int t = y0;
            y0 = y1;
            y1 = t;
         }
         this.add(x0, y0, x1, y1, color, color);
      }

      /** Same as {@code g.fillGradient(x0, y0, x1, y1, top, bottom)} (no corner reordering, like vanilla). */
      void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
         this.add(x0, y0, x1, y1, top, bottom);
      }

      private void add(int x0, int y0, int x1, int y1, int c1, int c2) {
         if (this.n + 6 > this.q.length) {
            this.q = Arrays.copyOf(this.q, this.q.length * 2);
         }
         int[] a = this.q;
         int i = this.n;
         a[i] = x0;
         a[i + 1] = y0;
         a[i + 2] = x1;
         a[i + 3] = y1;
         a[i + 4] = c1;
         a[i + 5] = c2;
         this.n = i + 6;
         this.minX = Math.min(this.minX, Math.min(x0, x1));
         this.minY = Math.min(this.minY, Math.min(y0, y1));
         this.maxX = Math.max(this.maxX, Math.max(x0, x1));
         this.maxY = Math.max(this.maxY, Math.max(y0, y1));
      }
   }

   @Override
   public void buildVertices(VertexConsumer vc) {
      int[] a = this.shape.q;
      Matrix3x2fc p = this.pose;
      for (int i = 0; i < this.shape.n; i += 6) {
         float x0 = a[i];
         float y0 = a[i + 1];
         float x1 = a[i + 2];
         float y1 = a[i + 3];
         int c1 = a[i + 4];
         int c2 = a[i + 5];
         // Same vertex order and colours as ColoredRectangleRenderState.
         vc.addVertexWith2DPose(p, x0, y0).setColor(c1);
         vc.addVertexWith2DPose(p, x0, y1).setColor(c2);
         vc.addVertexWith2DPose(p, x1, y1).setColor(c2);
         vc.addVertexWith2DPose(p, x1, y0).setColor(c1);
      }
   }

   @Override
   public RenderPipeline pipeline() {
      return PIPELINE;
   }

   @Override
   public TextureSetup textureSetup() {
      return TextureSetup.noTexture();
   }

   @Override
   public ScreenRectangle scissorArea() {
      return this.scissor;
   }

   @Override
   public ScreenRectangle bounds() {
      return this.bounds;
   }
}
