package com.fluffyaddons.features.tunnelmaps;

import com.fluffyaddons.core.hud.Movable;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.ScreenLayer;
import com.fluffyaddons.core.util.Ticks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** The destinations beside your inventory. Laid out from 0, 0 and moved and scaled when drawn, so Edit GUI can use it too. */
final class TunnelList implements Movable {
   private static final int LINE = 11, WORD_HEIGHT = 10, NO_CHOICE_GAP = 20;
   private static final int FAIRY_GAP = 2, GEM_GAP = 6;
   private static final int HOVER = 0x40FFFFFF, TIP_BACK = 0xF0100010;

   /** One piece of text. Without a left click it's only a caption; without a right click both buttons do the same. */
   private record Word(int x, int y, int width, String text, Runnable left, Runnable right, String[] tip) {
      boolean has(double mx, double my) {
         return this.left != null && mx >= this.x && mx < this.x + this.width && my >= this.y && my < this.y + WORD_HEIGHT;
      }
   }

   private List<Word> words = List.of();
   private long builtAt = -1L;
   private boolean shown;
   private int x, y;

   void register() {
      ScreenLayer.LAYERS.add((screen, g, mx, my) -> {
         if (screen instanceof InventoryScreen) this.draw(g, mx, my);
      });
   }

   void watch(Screen screen) {
      if (!(screen instanceof InventoryScreen)) return;
      ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
         Word word = this.shown && TunnelGuide.active() ? this.under(click.x(), click.y()) : null;
         if (word == null) return true;
         (Keys.button(click) == 1 && word.right != null ? word.right : word.left).run();
         this.builtAt = -1L;
         return false;
      });
   }

   // ---- layout

   /** Built at most once a tick. */
   private List<Word> words() {
      if (this.builtAt != Ticks.now()) {
         this.builtAt = Ticks.now();
         this.build();
      }
      return this.words;
   }

   private int add(String text, Runnable left, Runnable right, String... tip) {
      String shownText = Draw.title(text);
      for (int i = 0; i < tip.length; i++) tip[i] = Draw.title(tip[i]);
      int width = Minecraft.getInstance().font.width(shownText);
      this.words.add(new Word(this.x, this.y, width, shownText, left, right, tip));
      return width;
   }

   private void line(String text, Runnable left, Runnable right, String... tip) {
      this.x = 0;
      this.add(text, left, right, tip);
      this.y += LINE;
   }

   private void place(String name) {
      this.line(name, () -> TunnelGuide.choose(name, false), null);
   }

   private void build() {
      TunnelNet net = TunnelGuide.net();
      TunnelMapsConfig cfg = TunnelMapsConfig.get();
      this.words = new ArrayList<>();
      this.x = this.y = 0;
      this.status(net);

      this.line("§6Locations:", null, null);
      if (net.campfire >= 0) {
         String fire = net.name[net.campfire];
         this.line(fire, () -> TunnelGuide.choose(fire, false), TunnelGuide::toCampfire, "§eLeft Click to set active", "§eRight Click for override");
      }
      if (!cfg.excludeFairy && !net.fairies.isEmpty()) {
         this.x = 0;
         this.x += this.add("§dFairy Souls ", null, null);
         for (String soul : net.fairies) {
            this.x += FAIRY_GAP + this.add("§d[" + soul.replace("§dFairy Soul ", "") + "]", () -> TunnelGuide.choose(soul, false), null);
         }
         this.y += LINE;
      }
      if (cfg.compactGemstone) {
         this.x = 0;
         for (String gem : net.gems) {
            String shortName = gem.replace(" Gemstone", "");
            this.x += GEM_GAP + this.add(shortName, () -> TunnelGuide.choose(gem, false), null, gem);
         }
         this.y += LINE;
      } else {
         net.gems.forEach(this::place);
      }
      net.others.forEach(this::place);
   }

   /** What you chose, always two lines high. */
   private void status(TunnelNet net) {
      String chosen = TunnelGuide.chosen();
      if (chosen.isEmpty()) {
         this.y = NO_CHOICE_GAP;
      } else if (TunnelGuide.detour()) {
         this.line("§6Override for " + net.name[net.campfire], null, null);
         this.line("§eMake §f" + chosen + " §eactive", TunnelGuide::chooseSpot, null);
      } else {
         this.line("§6Active: §f" + chosen, TunnelGuide::stop, null, "§eClick to disable current Waypoint");
         if (TunnelGuide.hasMoreSpots()) this.line("§eNext Spot", TunnelGuide::chooseSpot, null);
         else this.y += LINE;
      }
   }

   // ---- on screen

   private Word under(double mouseX, double mouseY) {
      TunnelMapsConfig cfg = TunnelMapsConfig.get();
      double mx = (mouseX - cfg.listX) / cfg.listScale, my = (mouseY - cfg.listY) / cfg.listScale;
      for (Word w : this.words) {
         if (w.has(mx, my)) return w;
      }
      return null;
   }

   private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
      this.shown = TunnelGuide.active();
      if (!this.shown) return;
      TunnelMapsConfig cfg = TunnelMapsConfig.get();
      this.words();
      Word hovered = this.under(mouseX, mouseY);
      g.pose().pushMatrix();
      g.pose().translate(cfg.listX, cfg.listY);
      g.pose().scale(cfg.listScale, cfg.listScale);
      if (hovered != null) g.fill(hovered.x - 1, hovered.y - 1, hovered.x + hovered.width + 1, hovered.y + WORD_HEIGHT - 1, HOVER);
      this.drawPreview(g);
      g.pose().popMatrix();
      if (hovered != null && hovered.tip.length > 0) tip(g, hovered.tip, mouseX + 10, mouseY - 4);
   }

   private static void tip(GuiGraphicsExtractor g, String[] lines, int x, int y) {
      Font font = Minecraft.getInstance().font;
      int width = 0;
      for (String line : lines) width = Math.max(width, font.width(line));
      Draw.roundFill(g, x - 4, y - 4, width + 8, lines.length * WORD_HEIGHT + 6, 3, TIP_BACK);
      for (int i = 0; i < lines.length; i++) g.text(font, lines[i], x, y + i * WORD_HEIGHT, -1, true);
   }

   // ---- Edit GUI

   @Override
   public String name() {
      return "Tunnel Maps List";
   }

   /** Only there while your inventory is open. */
   @Override
   public boolean popup() {
      return true;
   }

   @Override
   public boolean visible() {
      return TunnelMapsFeature.INSTANCE.isEnabled();
   }

   @Override
   public int x(int w, int h) {
      return TunnelMapsConfig.get().listX;
   }

   @Override
   public int y(int w, int h) {
      return TunnelMapsConfig.get().listY;
   }

   @Override
   public float scale() {
      return TunnelMapsConfig.get().listScale;
   }

   @Override
   public int baseWidth() {
      int right = 40;
      for (Word w : this.words()) right = Math.max(right, w.x + w.width);
      return right;
   }

   @Override
   public int baseHeight() {
      int bottom = WORD_HEIGHT;
      for (Word w : this.words()) bottom = Math.max(bottom, w.y + WORD_HEIGHT);
      return bottom;
   }

   @Override
   public void drawPreview(GuiGraphicsExtractor g) {
      Font font = Minecraft.getInstance().font;
      for (Word w : this.words()) g.text(font, w.text, w.x, w.y, -1, true);
   }

   @Override
   public void set(int x, int y, float scale, int w, int h) {
      TunnelMapsConfig cfg = TunnelMapsConfig.get();
      cfg.listX = x;
      cfg.listY = y;
      cfg.listScale = scale;
   }

   @Override
   public void reset() {
      TunnelMapsConfig fresh = new TunnelMapsConfig();
      this.set(fresh.listX, fresh.listY, fresh.listScale, 0, 0);
   }

   @Override
   public void save() {
      TunnelMapsConfig.get().save();
   }
}
