package com.fluffyaddons.features.customnames;

import com.fluffyaddons.core.License;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.Mannequin;
import com.fluffyaddons.core.ui.Scenery;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Thumbs;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.TextColor;

/** Your custom name and prefix, how they look, and how other players' are shown. */
public class CustomNamesScreen extends FluffyScreen {
   public CustomNamesScreen(Screen parent) {
      super("Custom Names", parent);
   }

   @Override
   protected void buildRows() {
      CustomNamesConfig c = CustomNamesConfig.get();
      this.rows.add(new Toggle("Enabled", CustomNames.INSTANCE::isEnabled, CustomNames.INSTANCE::setEnabled));
      this.rows.add(new Status("Account", () -> {
         Minecraft mc = Minecraft.getInstance();
         return mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
      }));

      this.rows.add(new Header("Your Name"));
      this.rows.add(new TextInput("Custom name", "Your Minecraft name", 600, () -> c.name, v -> c.name = v));
      this.rows.add(new ColorPicker("Color", false, () -> c.nameColor, v -> c.nameColor = v));
      this.rows.add(new Toggle("Gradient", () -> c.nameGradient, v -> c.nameGradient = v));
      this.rows.add(new ColorPicker("Gradient end color", false, () -> c.nameColor2, v -> c.nameColor2 = v));
      this.rows.add(new Toggle("Bold", () -> c.nameBold, v -> c.nameBold = v));
      this.rows.add(new Toggle("Italic", () -> c.nameItalic, v -> c.nameItalic = v));
      this.rows.add(new Toggle("Underline", () -> c.nameUnderline, v -> c.nameUnderline = v));
      this.rows.add(new Toggle("Strikethrough", () -> c.nameStrike, v -> c.nameStrike = v));
      this.rows.add(new Toggle("Obfuscated", () -> c.nameObfuscated, v -> c.nameObfuscated = v));

      this.rows.add(new Header("Your Prefix (Replaces Your Hypixel Rank)"));
      this.rows.add(new TextInput("Prefix", "e.g. OWNER, empty keeps your rank", 600, () -> c.rank, v -> c.rank = v));
      this.rows.add(new Toggle("Wrap in [brackets]", () -> c.rankBrackets, v -> c.rankBrackets = v));
      this.rows.add(new ColorPicker("Color", false, () -> c.rankColor, v -> c.rankColor = v));
      this.rows.add(new Toggle("Gradient", () -> c.rankGradient, v -> c.rankGradient = v));
      this.rows.add(new ColorPicker("Gradient end color", false, () -> c.rankColor2, v -> c.rankColor2 = v));
      this.rows.add(new Toggle("Bold", () -> c.rankBold, v -> c.rankBold = v));
      this.rows.add(new Toggle("Italic", () -> c.rankItalic, v -> c.rankItalic = v));
      this.rows.add(new Toggle("Underline", () -> c.rankUnderline, v -> c.rankUnderline = v));
      this.rows.add(new Status("Tip", () -> "& codes in the text override the colors (styles from the website show up here as codes)"));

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
   protected int stageWidth() {
      return 300;
   }

   /** Your character with the name over it, and a chat line, the way others will see them. */
   @Override
   protected void drawStage(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      int ph = h - 30;
      if (!Thumbs.draw(g, "scenery night", x, y, w, ph, () -> new Thumbs.Pixels(night(160, 120), 160, 120))) {
         g.fill(x, y, x + w, y + ph, Theme.sunken());
      }
      Mannequin.draw(g, this.font, x, y + 34, w, ph - 36, 0.44F, 0.55F, 180.0F, 0.0F, s -> null);
      List<NameFormat.Glyph> name = this.name();
      int nw = Math.min(w - 12, width(name));
      int nx = x + (w - nw) / 2;
      g.fill(nx - 4, y + 16, nx + nw + 4, y + 30, 0x90000000);
      draw(g, name, nx, y + 19, x + w - 6);
      Draw.roundFill(g, x, y + h - 24, w, 24, Math.min(Theme.radius(), 6), Theme.sunken());
      List<NameFormat.Glyph> chat = new java.util.ArrayList<>(name);
      chat.addAll(NameFormat.parse("&f: hi!"));
      draw(g, chat, x + 8, y + h - 16, x + w - 6);
   }

   private static int[] night(int w, int h) {
      int[] px = Scenery.land(w, h, true);
      for (int i = 0; i < px.length; i++) {
         if (px[i] == 0) {
            px[i] = Scenery.mix(0xFF16122E, 0xFF4A3A78, (double)(i / w) / h / 0.6);
         }
      }
      return px;
   }

   private List<NameFormat.Glyph> name() {
      CustomNamesConfig c = CustomNamesConfig.get();
      Minecraft mc = Minecraft.getInstance();
      String ign = mc.player != null ? mc.player.getGameProfile().name() : "You";
      String rank = c.rankCodes();
      String name = c.nameCodes();
      List<NameFormat.Glyph> glyphs = new java.util.ArrayList<>(NameFormat.parse(rank.isEmpty() ? "&b[MVP&c+&b]" : rank));
      glyphs.addAll(NameFormat.parse("&r " + (name.isEmpty() ? "&b" + ign : name)));
      return glyphs;
   }

   private int width(List<NameFormat.Glyph> glyphs) {
      int total = 0;
      for (NameFormat.Glyph gl : glyphs) {
         total += this.font.width(new String(Character.toChars(gl.codePoint())));
      }
      return total;
   }

   /** Minecraft's own font, since that is what names in the game use. */
   private void draw(GuiGraphicsExtractor g, List<NameFormat.Glyph> glyphs, int x, int y, int right) {
      for (NameFormat.Glyph gl : glyphs) {
         String ch = new String(Character.toChars(gl.codePoint()));
         int cw = this.font.width(ch);
         if (x + cw > right) {
            return;
         }
         TextColor col = gl.color();
         g.text(this.font, ch, x, y, 0xFF000000 | (col == null ? 0xFFFFFF : col.getValue()), true);
         x += cw;
      }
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
      com.fluffyaddons.core.JsonConfig.assign(c, d);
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
}
