package com.fluffyaddons.features.gambling;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** CS-style case opening strip: cards scroll past a marker and land on the winner. */
final class CaseSpin {
   private static final int SCALE = 4;
   private static final int CARD_W = 24, CARD_H = 18;
   private static final int COUNT = 50, WINNER = COUNT - 10, GAP = 5;
   private static final int FULL_W = CARD_W * SCALE + GAP, FULL_H = CARD_H * SCALE;
   private final List<ItemStack> items = new ArrayList<>();
   private final int offset;
   private final double seconds;
   private int lastSound;

   CaseSpin(Supplier<ItemStack> random, ItemStack winner, double seconds) {
      this.seconds = seconds;
      for (int i = 0; i < COUNT; i++) this.items.add(random.get());
      if (winner != null) this.items.set(WINNER, winner);
      ThreadLocalRandom r = ThreadLocalRandom.current();
      this.offset = (4 * SCALE + r.nextInt(4 * SCALE)) * (r.nextBoolean() ? 1 : -1);
   }

   long duration() {
      return (long) (this.seconds * 1000);
   }

   /** Elapsed time at which the winner reveal starts (used to skip). */
   long revealAt() {
      return (long) (this.duration() * 0.71);
   }

   void skip() {
      this.lastSound = WINNER;
   }

   private static float ease(float t) {
      return t < 0.5F ? (float) (1 - Math.sqrt(1 - Math.pow(2 * t, 2))) / 2F : (float) (Math.sqrt(1 - Math.pow(-2 * t + 2, 2)) + 1) / 2F;
   }

   private static int rarityColor(ItemStack st) {
      TextColor c = st.getHoverName().getStyle().getColor();
      if (c == null && !st.getHoverName().getSiblings().isEmpty()) c = st.getHoverName().getSiblings().get(0).getStyle().getColor();
      return 0xFF000000 | (c == null ? 0xFFFFFF : c.getValue());
   }

   void draw(GuiGraphicsExtractor g, Font font, int w, int h, long elapsed, boolean dim) {
      float raw = elapsed / (float) this.duration();
      float progress = Mth.clamp(raw + 0.25F, 0F, 1F);
      float end = WINNER * FULL_W * ease(progress);
      int idx = (int) end / FULL_W;
      if (idx > this.lastSound) {
         this.lastSound = idx;
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 2.0F, 0.6F));
      }
      if (dim) g.fill(0, 0, w, h, 0xC0000000);
      float baseX = w / 2F - end - (8 * SCALE + this.offset);
      int baseY = (h - FULL_H) / 2;
      for (int i = 0; i < this.items.size(); i++) {
         float x = baseX + i * FULL_W;
         if (x + FULL_W < 0 || x > w) continue;
         ItemStack st = this.items.get(i);
         int col = rarityColor(st);
         g.pose().pushMatrix();
         g.pose().translate(x, baseY);
         g.pose().scale(SCALE, SCALE);
         g.fillGradient(0, 0, CARD_W, CARD_H - 1, 0x80303030, (col & 0xFFFFFF) | 0x60000000);
         g.fill(0, CARD_H - 1, CARD_W, CARD_H, col);
         g.item(st, CARD_W / 2 - 8, CARD_H / 2 - 8);
         g.pose().popMatrix();
      }
      g.fill(w / 2 - 1, baseY - 12, w / 2 + 1, baseY + FULL_H + 12, 0xFFFF5555);
      if (progress >= 0.96F) {
         Component name = this.items.get(WINNER).getHoverName();
         float sc = Mth.lerp(Mth.clamp((progress - 0.96F) / 0.04F, 0F, 1F), 1F, 3F);
         g.pose().pushMatrix();
         g.pose().translate(w / 2F, h * 0.2F);
         g.pose().scale(sc, sc);
         g.text(font, name, -font.width(name) / 2, 0, 0xFFFFFFFF, true);
         g.pose().popMatrix();
      }
      if (raw >= 1.2F) g.centeredText(font, "§7Press Esc to close", w / 2, baseY + FULL_H + 24, 0xFFFFFFFF);
   }
}
