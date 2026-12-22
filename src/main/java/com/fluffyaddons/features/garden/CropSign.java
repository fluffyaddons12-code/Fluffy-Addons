package com.fluffyaddons.features.garden;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.features.signcalc.SignCalculator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/** A list of crops next to a sign you type a number on; clicking one writes its value. */
final class CropSign {
   private static final int ROW = 12;

   private CropSign() {
   }

   static void register(Feature f, String title, Predicate<String[]> sign, Function<Crop, String> value, BiConsumer<String[], Crop> write) {
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!(screen instanceof AbstractSignEditScreen s) || !f.isEnabled()) return;
         String[] lines = SignCalculator.lines(s);
         if (lines == null || lines.length < 4 || !sign.test(lines)) return;
         List<Crop> crops = new ArrayList<>(List.of(Crop.ALL));
         // The crop in hand goes first.
         if (Garden.crop != null) {
            crops.remove(Garden.crop);
            crops.add(0, Garden.crop);
         }
         Font font = mc.font;
         int width = font.width(title);
         for (Crop c : crops) width = Math.max(width, font.width(c.label) + 12 + font.width(value.apply(c)));
         int boxW = width + 12;
         int boxH = crops.size() * ROW + 20;
         int x = Math.max(4, w / 2 - 110 - boxW);
         int y = Math.max(4, (h - boxH) / 2);
         ScreenEvents.afterExtract(screen).register((sc, g, mx, my, d) -> {
            Theme.panel(g, x, y, boxW, boxH);
            g.text(font, title, x + 6, y + 5, 0xFFC9BCFB, false);
            for (int i = 0; i < crops.size(); i++) {
               Crop c = crops.get(i);
               int ry = y + 17 + i * ROW;
               boolean hover = mx >= x + 2 && mx < x + boxW - 2 && my >= ry && my < ry + ROW;
               if (hover) g.fill(x + 2, ry, x + boxW - 2, ry + ROW, 0x40845EF7);
               String v = value.apply(c);
               g.text(font, c.label, x + 6, ry + 2, c == Garden.crop ? 0xFF5BE584 : 0xFFF2EEF9, false);
               g.text(font, v, x + boxW - 6 - font.width(v), ry + 2, 0xFFA9A1BA, false);
            }
         });
         ScreenMouseEvents.allowMouseClick(screen).register((sc, e) -> {
            int i = (int)Math.floor((e.y() - y - 17) / ROW);
            if (e.x() < x || e.x() >= x + boxW || e.y() < y + 17 || i >= crops.size()) return true;
            write.accept(lines, crops.get(i));
            return false;
         });
      });
   }
}
