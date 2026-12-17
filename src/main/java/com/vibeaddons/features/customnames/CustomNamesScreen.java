package com.vibeaddons.features.customnames;

import com.vibeaddons.core.License;
import com.vibeaddons.core.ui.VibeScreen;
import com.vibeaddons.core.ui.Fonts;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.TextColor;

/** Your custom name and prefix, how they look, and how other players' are shown. */
public class CustomNamesScreen extends VibeScreen {
   public CustomNamesScreen(Screen parent) {
      super("Custom Names", parent);
   }

   @Override
   protected void buildRows() {
      CustomNamesConfig c = CustomNamesConfig.get();
      this.rows.add(new Toggle("Enabled", CustomNames.INSTANCE::isEnabled, CustomNames.INSTANCE::setEnabled));
      this.rows.add(new Preview());
      this.rows.add(new Status("Account", () -> {
         Minecraft mc = Minecraft.getInstance();
         return mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
      }));

      this.rows.add(new Header("Your Name"));
      this.rows.add(new TextInput("Custom name", "Your Minecraft name", 600, () -> c.name, v -> c.name = v));
      this.rows.add(new ColorPicker("Colour", false, () -> c.nameColor, v -> c.nameColor = v));
      this.rows.add(new Toggle("Gradient", () -> c.nameGradient, v -> c.nameGradient = v));
      this.rows.add(new ColorPicker("Gradient end colour", false, () -> c.nameColor2, v -> c.nameColor2 = v));
      this.rows.add(new Toggle("Bold", () -> c.nameBold, v -> c.nameBold = v));
      this.rows.add(new Toggle("Italic", () -> c.nameItalic, v -> c.nameItalic = v));
      this.rows.add(new Toggle("Underline", () -> c.nameUnderline, v -> c.nameUnderline = v));
      this.rows.add(new Toggle("Strikethrough", () -> c.nameStrike, v -> c.nameStrike = v));
      this.rows.add(new Toggle("Obfuscated", () -> c.nameObfuscated, v -> c.nameObfuscated = v));

      this.rows.add(new Header("Your Prefix (Replaces Your Hypixel Rank)"));
      this.rows.add(new TextInput("Prefix", "e.g. OWNER, empty keeps your rank", 600, () -> c.rank, v -> c.rank = v));
      this.rows.add(new Toggle("Wrap in [brackets]", () -> c.rankBrackets, v -> c.rankBrackets = v));
      this.rows.add(new ColorPicker("Colour", false, () -> c.rankColor, v -> c.rankColor = v));
      this.rows.add(new Toggle("Gradient", () -> c.rankGradient, v -> c.rankGradient = v));
      this.rows.add(new ColorPicker("Gradient end colour", false, () -> c.rankColor2, v -> c.rankColor2 = v));
      this.rows.add(new Toggle("Bold", () -> c.rankBold, v -> c.rankBold = v));
      this.rows.add(new Toggle("Italic", () -> c.rankItalic, v -> c.rankItalic = v));
      this.rows.add(new Toggle("Underline", () -> c.rankUnderline, v -> c.rankUnderline = v));
      this.rows.add(new Status("Tip", () -> "& codes in the text override the colours (styles from the website show up here as codes)"));

      this.rows.add(new Header("Name Key"));
      this.rows.add(new Status("Name keys", () -> License.nameKeysRequired() ? "Needed to set a name" : "Not needed right now"));
      this.rows.add(new TextInput("Name key", "NAME-XXXX-XXXX-XXXX", 24, () -> c.nameKey, v -> c.nameKey = v.trim().toUpperCase()));
      this.rows.add(new Status("Status", () -> CustomNames.INSTANCE.syncStatus.isEmpty() ? "-" : CustomNames.INSTANCE.syncStatus));

      this.rows.add(new Header("Display"));
      this.rows.add(new Toggle("Show custom names", () -> c.showNames, v -> c.showNames = v));
      this.rows.add(new Toggle("Show prefixes instead of ranks", () -> c.showPrefixes, v -> c.showPrefixes = v));
      this.rows.add(new Toggle("Prefix players with no rank", () -> c.prefixWithoutRank, v -> c.prefixWithoutRank = v));
      this.rows.add(new Toggle("Show your own name and prefix", () -> c.showOwn, v -> c.showOwn = v));
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      CustomNamesConfig c = CustomNamesConfig.get();
      CustomNamesConfig d = new CustomNamesConfig();
      // Keep the name key, what was synced and the other accounts; reset everything you can see.
      d.nameKey = c.nameKey;
      d.synced = c.synced;
      d.seen = c.seen;
      d.accounts = c.accounts;
      d.account = c.account;
      com.vibeaddons.core.JsonConfig.assign(c, d);
      return true;
   }

   @Override
   protected void save() {
      CustomNamesConfig.get().save();
      CustomNames.INSTANCE.reapply();
      CustomNames.INSTANCE.share();
   }

   /** Read-only row showing a live value. */
   private class Status extends Row {
      private final Supplier<String> value;

      Status(String label, Supplier<String> value) {
         super(label);
         this.value = value;
      }

      @Override
      protected String value() {
         String v = this.value.get();
         return v.length() > 44 ? v.substring(0, 43) + "…" : v;
      }
   }

   /** Shows your prefix and name the way others will see them. */
   private class Preview extends Row {
      Preview() {
         super("Preview");
      }

      @Override
      protected String value() {
         return "";
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         super.draw(g);
         CustomNamesConfig c = CustomNamesConfig.get();
         Minecraft mc = Minecraft.getInstance();
         String ign = mc.player != null ? mc.player.getGameProfile().name() : "You";
         String rank = c.rankCodes();
         String name = c.nameCodes();
         List<NameFormat.Glyph> glyphs = new java.util.ArrayList<>();
         glyphs.addAll(NameFormat.parse(rank.isEmpty() ? "&b[MVP&c+&b]" : rank));
         glyphs.addAll(NameFormat.parse("&r " + (name.isEmpty() ? "&b" + ign : name)));
         glyphs.addAll(NameFormat.parse("&f: hi!"));
         int total = 0;
         for (NameFormat.Glyph gl : glyphs) {
            total += Fonts.width(CustomNamesScreen.this.font, new String(Character.toChars(gl.codePoint())));
         }
         int x = this.x + this.w - 7 - total;
         int ty = this.y + (this.h - 8) / 2;
         for (NameFormat.Glyph gl : glyphs) {
            String ch = new String(Character.toChars(gl.codePoint()));
            TextColor col = gl.color();
            Fonts.text(g, CustomNamesScreen.this.font, ch, x, ty, 0xFF000000 | (col == null ? 0xFFFFFF : col.getValue()), false);
            x += Fonts.width(CustomNamesScreen.this.font, ch);
         }
      }
   }
}
