package com.vibeaddons.features.galaxyhand;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ShaderPatcher {
   private static final Pattern MAIN = Pattern.compile("void\\s+main\\s*\\(\\s*(void)?\\s*\\)");
   private static final String VERTEX = "\n#moj_import <minecraft:projection.glsl>\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_vertex.glsl>\n\nout vec4 galaxyClip;\nout vec2 galaxyQuad;\nout vec2 galaxyUV;\nout float galaxyShade;\nflat out float galaxyMask;\nflat out vec4 galaxyA;\nflat out vec4 galaxyB;\nflat out vec4 galaxyC;\nflat out vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    galaxyClip = gl_Position;\n    galaxyQuad = galaxy_quad_corner(gl_VertexID);\n    galaxyUV = UV0;\n    galaxyShade = galaxy_shade(Normal);\n    galaxyMask = galaxy_mask(UV2, Position);\n#if defined(GALAXY_NO_DATA) || defined(NO_OVERLAY)\n    galaxy_default_settings(galaxyA, galaxyB, galaxyC, galaxyD);\n#else\n    galaxy_read_settings(Sampler1, galaxyA, galaxyB, galaxyC, galaxyD);\n#endif\n}\n";
   private static final String FRAGMENT_HEADER = "\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_fragment.glsl>\n\nin vec4 galaxyClip;\nin vec2 galaxyQuad;\nin vec2 galaxyUV;\nin float galaxyShade;\nflat in float galaxyMask;\nflat in vec4 galaxyA;\nflat in vec4 galaxyB;\nflat in vec4 galaxyC;\nflat in vec4 galaxyD;\n";
   private static final String FRAGMENT_ITEM = "\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_fragment.glsl>\n\nin vec4 galaxyClip;\nin vec2 galaxyQuad;\nin vec2 galaxyUV;\nin float galaxyShade;\nflat in float galaxyMask;\nflat in vec4 galaxyA;\nflat in vec4 galaxyB;\nflat in vec4 galaxyC;\nflat in vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    if (galaxyMask > 0.5) {\n        float shade = galaxyShade;\n        float edgePx = 1e4;\n        if (galaxy_is_side_strip(Sampler0, galaxyUV)) {\n            shade *= 0.8;   // no outline on the thin sides of flat items\n        } else if (galaxyC.z > 0.5) {\n            edgePx = min(galaxy_alpha_edge_px(Sampler0, galaxyUV), galaxy_quad_edge_px(galaxyQuad));\n        }\n        fragColor = vec4(galaxy_apply(fragColor.rgb, galaxyClip, shade, edgePx, galaxyA, galaxyB, galaxyC, galaxyD), fragColor.a);\n    }\n}\n";
   private static final String FRAGMENT_ENTITY = "\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_fragment.glsl>\n\nin vec4 galaxyClip;\nin vec2 galaxyQuad;\nin vec2 galaxyUV;\nin float galaxyShade;\nflat in float galaxyMask;\nflat in vec4 galaxyA;\nflat in vec4 galaxyB;\nflat in vec4 galaxyC;\nflat in vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    if (galaxyMask > 0.5) {\n        fragColor = vec4(galaxy_apply(fragColor.rgb, galaxyClip, galaxyShade, galaxy_quad_edge_px(galaxyQuad), galaxyA, galaxyB, galaxyC, galaxyD), fragColor.a);\n    }\n}\n";

   private ShaderPatcher() {
   }

   public static String patch(String path, String source) {
      boolean item = path.endsWith("shaders/core/item.vsh") || path.endsWith("shaders/core/item.fsh");
      boolean entity = path.endsWith("shaders/core/entity.vsh") || path.endsWith("shaders/core/entity.fsh");
      if (!item && !entity) {
         return source;
      } else if (source.contains("galaxy_original_main")) {
         return source;
      } else {
         Matcher m = MAIN.matcher(source);
         if (!m.find()) {
            return source;
         } else {
            boolean vertex = path.endsWith(".vsh");
            if (vertex) {
               if (!has(source, "Position") || !has(source, "UV0") || !has(source, "UV2") || !has(source, "Normal")) {
                  return source;
               }
            } else if (!has(source, "Sampler0") || !has(source, "fragColor")) {
               return source;
            }

            String renamed = m.replaceFirst("void galaxy_original_main()");
            String extra = vertex
               ? "\n#moj_import <minecraft:projection.glsl>\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_vertex.glsl>\n\nout vec4 galaxyClip;\nout vec2 galaxyQuad;\nout vec2 galaxyUV;\nout float galaxyShade;\nflat out float galaxyMask;\nflat out vec4 galaxyA;\nflat out vec4 galaxyB;\nflat out vec4 galaxyC;\nflat out vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    galaxyClip = gl_Position;\n    galaxyQuad = galaxy_quad_corner(gl_VertexID);\n    galaxyUV = UV0;\n    galaxyShade = galaxy_shade(Normal);\n    galaxyMask = galaxy_mask(UV2, Position);\n#if defined(GALAXY_NO_DATA) || defined(NO_OVERLAY)\n    galaxy_default_settings(galaxyA, galaxyB, galaxyC, galaxyD);\n#else\n    galaxy_read_settings(Sampler1, galaxyA, galaxyB, galaxyC, galaxyD);\n#endif\n}\n"
               : (
                  item
                     ? "\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_fragment.glsl>\n\nin vec4 galaxyClip;\nin vec2 galaxyQuad;\nin vec2 galaxyUV;\nin float galaxyShade;\nflat in float galaxyMask;\nflat in vec4 galaxyA;\nflat in vec4 galaxyB;\nflat in vec4 galaxyC;\nflat in vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    if (galaxyMask > 0.5) {\n        float shade = galaxyShade;\n        float edgePx = 1e4;\n        if (galaxy_is_side_strip(Sampler0, galaxyUV)) {\n            shade *= 0.8;   // no outline on the thin sides of flat items\n        } else if (galaxyC.z > 0.5) {\n            edgePx = min(galaxy_alpha_edge_px(Sampler0, galaxyUV), galaxy_quad_edge_px(galaxyQuad));\n        }\n        fragColor = vec4(galaxy_apply(fragColor.rgb, galaxyClip, shade, edgePx, galaxyA, galaxyB, galaxyC, galaxyD), fragColor.a);\n    }\n}\n"
                     : "\n#moj_import <minecraft:globals.glsl>\n#moj_import <minecraft:galaxyhand_fragment.glsl>\n\nin vec4 galaxyClip;\nin vec2 galaxyQuad;\nin vec2 galaxyUV;\nin float galaxyShade;\nflat in float galaxyMask;\nflat in vec4 galaxyA;\nflat in vec4 galaxyB;\nflat in vec4 galaxyC;\nflat in vec4 galaxyD;\n\nvoid main() {\n    galaxy_original_main();\n    if (galaxyMask > 0.5) {\n        fragColor = vec4(galaxy_apply(fragColor.rgb, galaxyClip, galaxyShade, galaxy_quad_edge_px(galaxyQuad), galaxyA, galaxyB, galaxyC, galaxyD), fragColor.a);\n    }\n}\n"
               );
            if (vertex && !has(source, "Sampler1")) {
               extra = "\n#define GALAXY_NO_DATA\n" + extra;
            }

            return renamed + extra;
         }
      }
   }

   private static boolean has(String src, String word) {
      return Pattern.compile("\\b" + word + "\\b").matcher(src).find();
   }
}
