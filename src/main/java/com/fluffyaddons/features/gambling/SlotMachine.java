package com.fluffyaddons.features.gambling;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Three-reel slot machine drawing. With a winner all three reels stop on it, else on three that don't all match. */
final class SlotMachine {
   private static final int SLOT = 18;
   private final List<List<ItemStack>> reels = new ArrayList<>();
   private final int[] last = {-1, -1, -1};
   private final double seconds;
   private final String title;

   SlotMachine(Supplier<ItemStack> random, ItemStack winner, double seconds, String title) {
      this.seconds = seconds;
      this.title = title;
      ItemStack[] fin = new ItemStack[3];
      if (winner != null) {
         fin[0] = fin[1] = fin[2] = winner;
      } else {
         fin[0] = random.get();
         fin[1] = random.get();
         int tries = 0;
         do {
            fin[2] = random.get();
         } while (ItemStack.isSameItemSameComponents(fin[0], fin[1]) && ItemStack.isSameItemSameComponents(fin[1], fin[2]) && ++tries < 20);
      }
      for (int i = 0; i < 3; i++) {
         int len = 250 + i * 20;
         List<ItemStack> r = new ArrayList<>(len);
         for (int j = 0; j < len; j++) r.add(random.get());
         r.set(len - 2, fin[i]);
         this.reels.add(r);
      }
   }

   /** Milliseconds until every reel has stopped. */
   long duration() {
      return (long) (this.seconds * 1000 + 2 * 1000);
   }

   void draw(GuiGraphicsExtractor g, Font font, int width, int height, long elapsed, boolean dim) {
      int cx = width / 2, cy = height / 2;
      float scale = 1.5F;
      if (dim) g.fill(0, 0, width, height, 0xE0000000);
      int bw = (int) (110 * scale), bh = (int) (150 * scale);
      g.fillGradient(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2, 0xF0202838, 0xF0101420);
      g.fill(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy - bh / 2 + 2, 0xFF55FFFF);
      g.fill(cx - bw / 2, cy + bh / 2 - 2, cx + bw / 2, cy + bh / 2, 0xFF55FFFF);
      for (int i = 0; i < 3; i++) this.reel(g, width, height, i, scale, elapsed);
      g.fill(cx - (int) (40 * scale), cy - 1, cx + (int) (40 * scale), cy, 0x80FF5555);
      float hue = (System.currentTimeMillis() % 2000) / 2000F;
      int col = 0xFF000000 | Mth.hsvToRgb(hue, 0.5F, 1F);
      g.pose().pushMatrix();
      g.pose().translate(cx, cy - bh / 2F + 10);
      g.pose().scale(scale, scale);
      g.text(font, this.title, -font.width(this.title) / 2, 0, col, true);
      g.pose().popMatrix();
      if (elapsed > this.duration()) {
         String price = CaseSpin.price(this.reels.get(2).get(this.reels.get(2).size() - 2));
         if (price != null) g.centeredText(font, "§6" + price, cx, cy + (int) (38 * scale), 0xFFFFFFFF);
      }
      if (elapsed > this.duration() + 600) g.centeredText(font, "§7Press Esc to close", cx, cy + bh / 2 - 14, 0xFFFFFFFF);
   }

   private void reel(GuiGraphicsExtractor g, int width, int height, int i, float scale, long elapsed) {
      double dur = this.seconds * 1000 + i * 1000;
      float p = (float) Mth.clamp(elapsed / dur, 0, 1);
      float eased = 1 - (1 - p) * (1 - p);
      int x = width / 2 + (int) ((i - 1) * 24 * scale), y = height / 2;
      int boxW = 40, boxH = 100;
      List<ItemStack> r = this.reels.get(i);
      float scroll = (r.size() - 2) * SLOT * eased;
      int base = (int) (scroll / SLOT);
      if (elapsed < dur && base > this.last[i]) {
         if (this.last[i] != -1 && base % 2 == 0) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ThreadLocalRandom.current().nextBoolean() ? SoundEvents.VAULT_INSERT_ITEM : SoundEvents.VAULT_INSERT_ITEM_FAIL, 2F, 0.5F));
         }
         this.last[i] = base;
      }
      int off = (int) (scroll % SLOT);
      g.enableScissor(x - boxW / 2, y - boxH / 2, x + boxW / 2, y + boxH / 2);
      g.fill(x - (int) (9 * scale), y - boxH / 2, x + (int) (9 * scale), y + boxH / 2, 0xFF2A2F3A);
      for (int o = -2; o <= 3; o++) {
         int idx = Mth.clamp(base + o, 0, r.size() - 1);
         int iy = y + off - (int) (o * SLOT * scale);
         ItemStack st = r.get(idx);
         int col = CaseSpin.rarityColor(st);
         g.fillGradient(x - 11, iy - 11, x + 11, iy + 11, 0x80303030, (col & 0xFFFFFF) | 0x70000000);
         g.fill(x - 11, iy + 10, x + 11, iy + 11, col);
         g.item(st, x - 8, iy - 8);
      }
      g.disableScissor();
   }
}
