package com.vibeaddons.core.util;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

/** Hooks into container screens, fed by mixin/core container mixins. Handlers return true to cancel. */
public final class ContainerHooks {
   public interface Key {
      boolean onKey(AbstractContainerScreen<?> screen, KeyEvent e);
   }

   public interface Click {
      boolean onClick(AbstractContainerScreen<?> screen, MouseButtonEvent e);
   }

   public interface SlotInput {
      boolean onSlotInput(AbstractContainerScreen<?> screen, int slot, int button, ContainerInput input);
   }

   public interface SlotDraw {
      void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Slot slot);
   }

   public interface Overlay {
      void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY);
   }

   public static final List<Key> KEYS = new ArrayList<>();
   public static final List<Click> CLICKS = new ArrayList<>();
   public static final List<SlotInput> SLOT_INPUTS = new ArrayList<>();
   public static final List<SlotDraw> SLOT_PRE = new ArrayList<>();
   public static final List<SlotDraw> SLOT_POST = new ArrayList<>();
   public static final List<Overlay> OVERLAYS = new ArrayList<>();
   /** Draws the whole screen in place of the container (return true): no chest, background or tooltips. */
   public static final List<Replace> REPLACE = new ArrayList<>();

   public interface Replace {
      boolean draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY);
   }

   public static boolean replace(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      for (Replace r : REPLACE) {
         try {
            if (r.draw(s, g, mx, my)) {
               return true;
            }
         } catch (Throwable ignored) {
         }
      }
      return false;
   }
   public static final List<Runnable> CLOSE = new ArrayList<>();
   public static final List<Scroll> SCROLLS = new ArrayList<>();

   public interface Scroll {
      boolean onScroll(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double amount);
   }

   public static boolean scroll(AbstractContainerScreen<?> s, double mx, double my, double amount) {
      for (Scroll sc : SCROLLS) {
         try {
            if (sc.onScroll(s, mx, my, amount)) return true;
         } catch (Throwable t) {
            error(t);
         }
      }
      return false;
   }

   private ContainerHooks() {
   }

   public static Slot hovered(AbstractContainerScreen<?> s) {
      return s.hoveredSlot;
   }

   public static int left(AbstractContainerScreen<?> s) {
      return s.leftPos;
   }

   public static int top(AbstractContainerScreen<?> s) {
      return s.topPos;
   }

   public static boolean shift(MouseButtonEvent e) {
      return (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
   }

   private static void error(Throwable t) {
      LoggerFactory.getLogger("vibeaddons").error("Container hook failed", t);
   }

   public static boolean key(AbstractContainerScreen<?> s, KeyEvent e) {
      for (Key k : KEYS) {
         try {
            if (k.onKey(s, e)) return true;
         } catch (Throwable t) {
            error(t);
         }
      }
      return false;
   }

   public static boolean click(AbstractContainerScreen<?> s, MouseButtonEvent e) {
      for (Click c : CLICKS) {
         try {
            if (c.onClick(s, e)) return true;
         } catch (Throwable t) {
            error(t);
         }
      }
      return false;
   }

   public static boolean slotInput(int slot, int button, ContainerInput input) {
      if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> s)) {
         return false;
      }
      for (SlotInput c : SLOT_INPUTS) {
         try {
            if (c.onSlotInput(s, slot, button, input)) return true;
         } catch (Throwable t) {
            error(t);
         }
      }
      return false;
   }

   public static void slot(List<SlotDraw> list, AbstractContainerScreen<?> s, GuiGraphicsExtractor g, Slot slot) {
      for (SlotDraw d : list) {
         try {
            d.draw(s, g, slot);
         } catch (Throwable t) {
            error(t);
         }
      }
   }

   public static void overlay(AbstractContainerScreen<?> s, GuiGraphicsExtractor g, int mx, int my) {
      for (Overlay o : OVERLAYS) {
         try {
            o.draw(s, g, mx, my);
         } catch (Throwable t) {
            error(t);
         }
      }
   }

   public static void close() {
      for (Runnable r : CLOSE) {
         try {
            r.run();
         } catch (Throwable t) {
            error(t);
         }
      }
   }
}
