package com.vibeaddons.features.galaxyhand;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minecraft 26.3 version of the Galaxy Hand shader patch. 26.3 shaders use #include, need an explicit
 * location on every value passed from the vertex to the fragment shader, and have OIT variants
 * (OIT_ALPHA_ONLY has no fragColor and no overlay sampler). Vanilla uses locations up to 7, so the galaxy
 * values take 8..15, packed to stay within the 16 locations every GPU supports.
 */
public final class ShaderPatcher {
   private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*(void)?\\s*\\)");
   private static final String VERTEX_ID = "\n#ifdef VULKAN\n#define GALAXY_VERTEX_ID gl_VertexIndex\n#else\n#define GALAXY_VERTEX_ID gl_VertexID\n#endif\n";
   private static final String VERTEX = "\n#include <minecraft:projection.glsl>\n#include <minecraft:globals.glsl>\n#include <minecraft:galaxyhand_vertex.glsl>\n"
      + VERTEX_ID
      + "\nlayout(location = 8) out vec4 galaxyClip;\nlayout(location = 9) out vec4 galaxyQuadUV;\nlayout(location = 10) out float galaxyShade;\nlayout(location = 11) flat out float galaxyMask;\nlayout(location = 12) flat out vec4 galaxyA;\nlayout(location = 13) flat out vec4 galaxyB;\nlayout(location = 14) flat out vec4 galaxyC;\nlayout(location = 15) flat out vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    galaxyClip = gl_Position;\n    galaxyQuadUV = vec4(galaxy_quad_corner(GALAXY_VERTEX_ID), UV0);\n    galaxyShade = galaxy_shade(Normal);\n    galaxyMask = galaxy_mask(UV2, Position);\n#if defined(GALAXY_NO_DATA) || defined(NO_OVERLAY) || defined(OIT_ALPHA_ONLY)\n    galaxy_default_settings(galaxyA, galaxyB, galaxyC, galaxyD);\n#else\n    galaxy_read_settings(Sampler1, galaxyA, galaxyB, galaxyC, galaxyD);\n#endif\n}\n";
   private static final String FRAGMENT_HEADER = "\n#include <minecraft:globals.glsl>\n#include <minecraft:galaxyhand_fragment.glsl>\n\nlayout(location = 8) in vec4 galaxyClip;\nlayout(location = 9) in vec4 galaxyQuadUV;\nlayout(location = 10) in float galaxyShade;\nlayout(location = 11) flat in float galaxyMask;\nlayout(location = 12) flat in vec4 galaxyA;\nlayout(location = 13) flat in vec4 galaxyB;\nlayout(location = 14) flat in vec4 galaxyC;\nlayout(location = 15) flat in vec4 galaxyD;\n#define galaxyQuad (galaxyQuadUV.xy)\n#define galaxyUV (galaxyQuadUV.zw)\n";
   private static final String FRAGMENT_ITEM = FRAGMENT_HEADER
      + "\nvoid main() {\n    galaxy_original_main();\n#ifndef OIT_ALPHA_ONLY\n    if (galaxyMask > 0.5) {\n        vec4 tex = texture(Sampler0, galaxyUV);\n        float shade = galaxyShade;\n        float edgePx = 1e4;\n        if (galaxy_is_side_strip(Sampler0, galaxyUV)) {\n            shade *= 0.8;   // no outline on the thin sides of flat items\n        } else {\n            edgePx = min(galaxy_alpha_edge_px(Sampler0, galaxyUV), galaxy_quad_edge_px(galaxyQuad));\n        }\n        fragColor = vec4(galaxy_apply(fragColor.rgb, galaxyClip, shade, edgePx, galaxyA, galaxyB, galaxyC, galaxyD), fragColor.a);\n    }\n#endif\n}\n";
   private static final String FRAGMENT_ENTITY = FRAGMENT_HEADER
      + "\nvoid main() {\n    galaxy_original_main();\n#ifndef OIT_ALPHA_ONLY\n    if (galaxyMask > 0.5) {\n        fragColor = vec4(galaxy_apply(fragColor.rgb, galaxyClip, galaxyShade, galaxy_quad_edge_px(galaxyQuad), galaxyA, galaxyB, galaxyC, galaxyD), fragColor.a);\n    }\n#endif\n}\n";

   private ShaderPatcher() {
   }

   public static String patch(String path, String source) {
      boolean item = path.endsWith("shaders/core/item.vsh") || path.endsWith("shaders/core/item.fsh");
      boolean entity = path.endsWith("shaders/core/entity.vsh") || path.endsWith("shaders/core/entity.fsh");
      if (!item && !entity || source.contains("galaxy_original_main")) {
         return source;
      }
      Matcher m = MAIN.matcher(source);
      if (!m.find()) {
         return source;
      }
      boolean vertex = path.endsWith(".vsh");
      if (vertex) {
         if (!has(source, "Position") || !has(source, "UV0") || !has(source, "UV2") || !has(source, "Normal")) {
            return source;
         }
      } else if (!has(source, "Sampler0") || !has(source, "fragColor")) {
         return source;
      }
      // Our locations must be free: bail out if a future vanilla shader already uses 8 or above.
      Matcher loc = Pattern.compile("location\\s*=\\s*(\\d+)\\s*\\)\\s*(flat\\s+)?(in|out)\\b").matcher(source);
      while (loc.find()) {
         if (Integer.parseInt(loc.group(1)) >= 8) {
            return source;
         }
      }
      String renamed = m.replaceFirst("void galaxy_original_main()");
      String extra = vertex ? VERTEX : (item ? FRAGMENT_ITEM : FRAGMENT_ENTITY);
      if (vertex && !has(source, "Sampler1")) {
         extra = "\n#define GALAXY_NO_DATA\n" + extra;
      }
      if (System.getenv("VIBE_SHADER_CHECK") != null) {
         System.out.println("VIBE_SHADER_PATCHED " + path);
      }
      return renamed + extra;
   }

   /** 26.3 includes are pasted in as-is, so our include files must not carry their own #version line. */
   public static String patchInclude(String path, String source) {
      if (!path.contains("galaxyhand_")) {
         return source;
      }
      String guard = "GALAXYHAND_" + (path.contains("vertex") ? "VERTEX" : "FRAGMENT") + "_GLSL";
      return "#ifndef " + guard + "\n#define " + guard + "\n" + source.replaceFirst("(?m)^\\s*#version[^\\n]*\\n", "") + "\n#endif\n";
   }

   private static boolean has(String src, String word) {
      return Pattern.compile("\\b" + word + "\\b").matcher(src).find();
   }
}
