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
   private static final int PRE = 30, COUNT = 50 + PRE, WINNER = COUNT - 10, GAP = 5;
   private static final int FULL_W = CARD_W * SCALE + GAP, FULL_H = CARD_H * SCALE;
   private final List<ItemStack> items = new ArrayList<>();
   private final int offset;
   private final double seconds;
   private int lastSound = PRE;

   CaseSpin(Supplier<ItemStack> random, ItemStack winner, double seconds) {
      this.seconds = seconds;
      for (int i = 0; i < COUNT; i++) this.items.add(random.get());
      if (winner != null) this.items.set(WINNER, winner);
      ThreadLocalRandom r = ThreadLocalRandom.current();
      int half = CARD_W * SCALE / 2 - 4; // stop anywhere on the winning card
      this.offset = r.nextInt(2 * half + 1) - half;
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

   private static final String[] TIERS = {"VERY SPECIAL", "SPECIAL", "DIVINE", "MYTHIC", "LEGENDARY", "EPIC", "RARE", "UNCOMMON", "COMMON"};
   private static final int[] TIER_COLS = {0xFF5555, 0xFF5555, 0x55FFFF, 0xFF55FF, 0xFFAA00, 0xAA00AA, 0x5555FF, 0x55FF55, 0xFFFFFF};
   private static final java.util.Map<ItemStack, Integer> CACHE = new java.util.IdentityHashMap<>();

   /** Rarity colour of an item (from its lore's rarity line, else its name colour), cached per stack. */
   static int rarityColor(ItemStack st) {
      Integer c = CACHE.get(st);
      if (c == null) {
         c = 0xFF000000 | findColor(st);
         if (CACHE.size() > 500) CACHE.clear();
         CACHE.put(st, c);
      }
      return c;
   }

   /** "1.2M coins" style price of a stack, or null when it has none. */
   static String price(ItemStack st) {
      String key = com.fluffyaddons.features.itemvalue.ItemValue.priceKey(st);
      if (key == null) return null;
      double v = com.fluffyaddons.features.itemvalue.ItemValue.unitPrice(key, false) * st.getCount();
      if (v <= 0) return null;
      String n = v >= 1e9 ? String.format(java.util.Locale.ROOT, "%.2fB", v / 1e9) : v >= 1e6 ? String.format(java.util.Locale.ROOT, "%.2fM", v / 1e6)
         : v >= 1e3 ? String.format(java.util.Locale.ROOT, "%.1fK", v / 1e3) : String.valueOf((long) v);
      return n + " coins";
   }

   private static int findColor(ItemStack st) {
      java.util.List<String> lore = com.fluffyaddons.core.util.ItemData.lore(st);
      for (int i = lore.size() - 1; i >= 0 && i >= lore.size() - 3; i--) {
         String l = com.fluffyaddons.core.util.Skyblock.strip(lore.get(i)).trim();
         for (int t = 0; t < TIERS.length; t++) if (l.startsWith(TIERS[t]) || l.contains(" " + TIERS[t])) return TIER_COLS[t];
      }
      TextColor c = st.getHoverName().getStyle().getColor();
      if (c == null && !st.getHoverName().getSiblings().isEmpty()) c = st.getHoverName().getSiblings().get(0).getStyle().getColor();
      if (c != null) return c.getValue();
      String n = st.getHoverName().getString();
      if (n.length() > 1 && n.charAt(0) == '\u00a7') {
         net.minecraft.ChatFormatting f = net.minecraft.ChatFormatting.getByCode(n.charAt(1));
         TextColor tc = f == null ? null : TextColor.fromLegacyFormat(f);
         if (tc != null) return tc.getValue();
      }
      return 0xFFFFFF;
   }

   void draw(GuiGraphicsExtractor g, Font font, int w, int h, long elapsed, boolean dim) {
      float raw = elapsed / (float) this.duration();
      float progress = Mth.clamp(raw + 0.25F, 0F, 1F);
      float end = (WINNER - PRE) * FULL_W * ease(progress);
      int idx = (int) end / FULL_W + PRE;
      if (idx > this.lastSound) {
         this.lastSound = idx;
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 2.0F, 0.6F));
      }
      if (dim) g.fill(0, 0, w, h, 0xC0000000);
      float baseX = w / 2F - end - PRE * FULL_W - (CARD_W * SCALE / 2F + this.offset);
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
         String price = price(this.items.get(WINNER));
         if (price != null) g.centeredText(font, "§6" + price, w / 2, (int) (h * 0.2F) + 34, 0xFFFFFFFF);
      }
      if (raw >= 1.2F) g.centeredText(font, "§7Press Esc to close", w / 2, baseY + FULL_H + 24, 0xFFFFFFFF);
   }
}
