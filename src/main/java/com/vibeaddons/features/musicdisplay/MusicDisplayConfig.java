package com.vibeaddons.features.musicdisplay;

import com.vibeaddons.core.JsonConfig;
import com.vibeaddons.core.hud.HudPos;

public final class MusicDisplayConfig {
   private static MusicDisplayConfig instance;

   // Music Display HUD
   public boolean showCover = true;
   public boolean showArtist = true;
   public boolean showAlbum = false;
   public boolean showBar = true;
   public boolean showTimes = true;
   /** Slide long artist / album text instead of cutting it with "...". */
   public boolean scrollText = true;
   public boolean hideWhenPaused = false;
   public boolean hideWhenNothing = true;
   public int background = 60;
   /** No box or outline, just the content. */
   public boolean transparent = false;
   /** Colour index into Colors (Light Purple). */
   public int barColor = 13;
   public HudPos pos = new HudPos(0.01F, 0.30F);

   // Lyrics HUD
   public boolean showLyrics = false;
   public int lyricsAround = 1;
   public float lyricsOffset = 0.0F;
   /** Find lyrics for sped-up / slowed versions too and stretch their timing to the song's length. */
   public boolean autoSync = true;
   public boolean lyricsCentered = true;
   public int lyricsBackground = 40;
   public boolean lyricsTransparent = false;
   /** Colour index of the line being sung (Light Purple). */
   public int lyricsColor = 13;
   /** Fill the current line with colour as it's sung, karaoke style (timed lyrics only). */
   public boolean karaoke = false;
   /** Show the lyrics translated into {@link #translateTo}. */
   public boolean translate = false;
   /** Translation goes under each original line in parentheses; off = the translation replaces the line. */
   public boolean translateUnder = true;
   /** Index into LyricsTranslation.NAMES (English). */
   public int translateTo = 0;
   public HudPos lyricsPos = new HudPos(0.35F, 0.05F);

   public static MusicDisplayConfig get() {
      if (instance == null) {
         instance = JsonConfig.load("musicdisplay", MusicDisplayConfig.class, MusicDisplayConfig::new);
         MusicDisplayConfig d = new MusicDisplayConfig();
         if (instance.pos == null) instance.pos = d.pos;
         if (instance.lyricsPos == null) instance.lyricsPos = d.lyricsPos;
      }
      return instance;
   }

   public void save() {
      JsonConfig.save("musicdisplay", this);
   }
}
