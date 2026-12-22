package com.fluffyaddons.features.mogslayers;

import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Every rank with the aura it takes, yours marked. Opened from Mogblock's settings. */
final class RanksScreen extends Screen {
   private static final int COL = 170, ROW = 14, PAD = 10, TOP = 30;
   private final Screen parent;
   private final String[] from = new String[Aura.FROM.length];

   RanksScreen(Screen parent) {
      super(Component.literal("Mogblock Ranks"));
      this.parent = parent;
      for (int i = 0; i < this.from.length; i++) this.from[i] = Aura.number(Aura.FROM[i]);
   }

   @Override
   public void onClose() {
      this.minecraft.gui.setScreen(this.parent);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      super.extractRenderState(g, mx, my, dt);
      int n = this.from.length, half = (n + 1) / 2;
      int w = COL * 2 + PAD * 3, h = TOP + half * ROW + PAD;
      float s = Math.min(1F, Math.min((this.width - 8F) / w, (this.height - 8F) / h));
      g.pose().pushMatrix();
      g.pose().translate((this.width - w * s) / 2, (this.height - h * s) / 2);
      g.pose().scale(s, s);
      Theme.panel(g, 0, 0, w, h);
      Fonts.text(g, this.font, "Mogblock Ranks", PAD, 11, 0xFFF2EEF9, false);
      boolean on = Aura.on();
      int mine = on ? Aura.rank(Aura.own()) : -1;
      String have = on ? Aura.progress(Aura.own()) : "Aura is off";
      Fonts.text(g, this.font, have, w - PAD - Fonts.width(this.font, have), 11, 0xFFA9A1BA, false);
      for (int i = 0; i < n; i++) {
         int x = PAD + i / half * (COL + PAD), y = TOP + i % half * ROW;
         if (i == mine) g.fill(x - 4, y - 3, x + COL + 4, y + ROW - 4, Theme.cardHover());
         Fonts.text(g, this.font, Aura.TITLES[i], x, y, 0xFF000000 | Aura.COLORS[i], false);
         Fonts.text(g, this.font, this.from[i], x + COL - Fonts.width(this.font, this.from[i]), y, 0xFFA9A1BA, false);
      }
      g.pose().popMatrix();
   }
}
