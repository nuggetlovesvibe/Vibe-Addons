package com.vibeaddons.core.util;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

/**
 * Plain text of components the server sent (name tags, tab lines), remembered per component. About a dozen modules read
 * every name tag in the world many times a second, and the text only changes when the server sends a new component.
 * Only pass components that are never edited in place.
 */
public final class PlainText {
   /** Weak identity keys: an entry goes away with its component, and no component is ever hashed. */
   private static final Map<Component, String> CACHE = new MapMaker().weakKeys().makeMap();

   private PlainText() {
   }

   /** Text without § codes, not trimmed. */
   public static String of(Component c) {
      if (c == null) {
         return "";
      }
      String s = CACHE.get(c);
      if (s == null) {
         s = Skyblock.strip(c.getString());
         CACHE.put(c, s);
      }
      return s;
   }

   /** The entity's custom name, or null if it has none. */
   public static String name(Entity e) {
      NameMemo m = memo(e);
      return m == null ? null : m.plain;
   }

   /** The entity's custom name with its plain text, or null if it has none. Same object until the name changes. */
   public static NameMemo memo(Entity e) {
      Component c = e.getCustomName();
      if (c == null) {
         return null;
      }
      NameMemo.Holder h = (NameMemo.Holder)e;
      NameMemo m = h.vibe$nameMemo();
      if (m == null || m.name != c) {
         m = new NameMemo(c, Skyblock.strip(c.getString()));
         h.vibe$nameMemo(m);
      }
      return m;
   }

   /** What a floating tag says: a text display's text, else the entity's custom name, else null. */
   public static String tag(Entity e) {
      if (e instanceof Display.TextDisplay t) {
         Display.TextDisplay.TextRenderState st = t.textRenderState();
         if (st != null) {
            return of(st.text());
         }
      }
      return name(e);
   }
}
