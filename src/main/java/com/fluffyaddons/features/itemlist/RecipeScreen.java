package com.fluffyaddons.features.itemlist;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Recipes or uses of one item, over the screen it was opened from: the kinds on the left, what you still need on the right. */
final class RecipeScreen extends WindowScreen {
   private record View(String id, boolean usage, int page) {
   }

   /** One ingredient of the craft helper. */
   private record Need(ItemRepo.Stack stack, String name, long need, int have) {
   }

   private static final String[] MODES = {"Recipe", "Used in"};
   private final Deque<View> history = new ArrayDeque<>();
   private View view;
   private List<ItemRepo.Recipe> recipes = List.of();
   private final Scroll drops = new Scroll();
   private final Scroll needs = new Scroll();
   private List<Need> helper = List.of();
   private ItemRepo.Recipe helperFor;
   private long helperAt;
   private ItemRepo.Stack hovered;

   private RecipeScreen(Screen parent, String id, boolean usage) {
      super("Recipes", parent, 540, 300);
      this.show(new View(id, usage, 0));
   }

   static void open(Screen from, String id, boolean usage) {
      Screen base = from instanceof RecipeScreen r ? r.parent : from;
      List<ItemRepo.Recipe> list = list(id, usage);
      if (list.isEmpty()) {
         com.fluffyaddons.core.ui.HudMessage.show("§7No " + (usage ? "usages" : "recipes") + " for that item");
         return;
      }
      if (from instanceof RecipeScreen r) {
         r.history.push(r.view);
         r.show(new View(id, usage, 0));
         return;
      }
      Minecraft.getInstance().gui.setScreen(new RecipeScreen(base, id, usage));
   }

   /** Recipes of one kind follow each other, so the kinds on the left are stretches of this list. */
   private static List<ItemRepo.Recipe> list(String id, boolean usage) {
      ItemRepo.Entry e = usage ? null : ItemRepo.get(id);
      List<ItemRepo.Recipe> all = usage ? ItemRepo.usages(id) : e == null ? List.of() : e.recipes;
      if (all.size() < 2) return all;
      List<ItemRepo.Recipe> out = new ArrayList<>(all);
      out.sort(Comparator.comparing(r -> r.type));
      return out;
   }

   private void show(View v) {
      this.view = v;
      this.recipes = list(v.id(), v.usage());
      this.drops.top();
      this.needs.top();
   }

   private static String name(String id) {
      ItemRepo.Entry e = ItemRepo.get(id);
      return e == null ? id : e.name;
   }

   @Override
   protected String heading() {
      return name(this.view.id()).replaceAll("§.", "");
   }

   private static String kind(ItemRepo.RecipeType t) {
      return switch (t) {
         case CRAFTING -> "Crafting";
         case FORGE -> "Forge";
         case NPC_SHOP -> "NPC shop";
         case TRADE -> "Trade";
         case KAT -> "Kat";
         case DROPS -> "Mob drops";
      };
   }

   @Override
   protected void drawBehind(GuiGraphicsExtractor g) {
      if (this.parent != null) {
         this.parent.extractBackground(g, -1, -1, 0.0F);
         this.parent.extractRenderState(g, -1, -1, 0.0F);
         g.nextStratum();
      }
      super.drawBehind(g);
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      this.hovered = null;
      int sw = Ui.segWidth(this.font, MODES);
      boolean both = !list(this.view.id(), !this.view.usage()).isEmpty();
      if (both || this.w > 330) {
         this.seg(g, this.right() - sw, this.y + 9, sw, 19, MODES, this.view.usage() ? 1 : 0, i -> {
            if (both && i == 1 != this.view.usage()) open(this, this.view.id(), i == 1);
         });
      }
      boolean fav = ItemListConfig.get().favorites.contains(this.view.id());
      this.icon(g, this.right() - sw - 24, this.y + 9, 19, PixelIcons.STAR, fav ? "Remove from favorites" : "Add to favorites", fav, () -> ItemListOverlay.toggleFavorite(this.view.id()));
      int top = this.top(), h = this.bottom() - top;
      int nw = this.w >= 400 ? 84 : 72;
      int page = Math.min(this.view.page(), this.recipes.size() - 1);
      if (page < 0) return;
      ItemRepo.Recipe r = this.recipes.get(page);
      int first = 0, count = 0, ny = top;
      for (int i = 0; i < this.recipes.size(); ) {
         ItemRepo.RecipeType t = this.recipes.get(i).type;
         int from = i;
         while (i < this.recipes.size() && this.recipes.get(i).type == t) i++;
         if (t == r.type) {
            first = from;
            count = i - from;
         }
         this.nav(g, this.x + 6, ny, nw, 19, kind(t), t == r.type, () -> this.page(from));
         ny += 20;
      }
      boolean craft = r.type == ItemRepo.RecipeType.CRAFTING || r.type == ItemRepo.RecipeType.FORGE;
      if (craft) this.needs(r);
      int aw = !craft || this.helper.isEmpty() ? 0 : this.w >= 480 ? 160 : 116;
      int cx = this.x + 6 + nw + 8, cw = this.right() - cx - (aw == 0 ? 0 : aw + 12);
      int ch = h - 26;
      Draw.roundFill(g, cx, top, cw, ch, Theme.radius(), Theme.sunken());
      String note = r.note;
      if (r.type == ItemRepo.RecipeType.DROPS) {
         note = "";
         this.drops(g, r, cx, top, cw, ch);
      } else {
         this.recipe(g, r, cx, top, cw, ch);
      }
      // ---- under the recipe: what it needs, and the other recipes of its kind
      int fy = top + ch + 8;
      int right = cx + cw;
      if (count > 1) {
         String s = page - first + 1 + " of " + count;
         int at = page, a = first, n = count;
         this.icon(g, right - 18, fy, 18, PixelIcons.RIGHT, null, true, () -> this.page(a + Math.floorMod(at - a + 1, n)));
         int tw = Math.max(40, Fonts.width(this.font, s) + 12);
         this.centerText(g, s, right - 18 - tw, fy + 6, tw, FluffyScreen.TEXT);
         right -= 36 + tw;
         this.icon(g, right, fy, 18, PixelIcons.LEFT, null, true, () -> this.page(a + Math.floorMod(at - a - 1, n)));
         right -= 8;
      }
      ItemRepo.Entry made = r.output == null ? null : ItemRepo.get(r.output.id());
      String needs = craft && made != null ? made.requires.replace("Requires: ", "Needs ") : "";
      if (r.type == ItemRepo.RecipeType.FORGE) needs = note.isEmpty() || note.equals("0m") ? needs : "Takes " + note + (needs.isEmpty() ? "" : ". " + needs);
      else if (needs.isEmpty()) needs = note;
      this.fit(g, needs, cx + 2, fy + 6, right - cx - 2, FluffyScreen.TEXT_DIM);
      if (aw > 0) this.helper(g, this.right() - aw, top, aw, h);
      if (this.hovered != null) g.setTooltipForNextFrame(this.font, ItemRepo.stack(this.hovered), this.mx, this.my);
   }

   private void page(int i) {
      this.view = new View(this.view.id(), this.view.usage(), i);
      this.drops.top();
      this.needs.top();
   }

   private void turn(int d) {
      this.page(Math.floorMod(this.view.page() + d, Math.max(1, this.recipes.size())));
   }

   /** Ingredients in their grid, an arrow, and what comes out. */
   private void recipe(GuiGraphicsExtractor g, ItemRepo.Recipe r, int x, int y, int w, int h) {
      boolean grid = r.type == ItemRepo.RecipeType.CRAFTING;
      int n = grid ? 9 : r.inputs.size();
      int cols = grid ? 3 : n <= 1 ? 1 : n <= 4 ? 2 : n <= 9 ? 3 : 4;
      int rows = (n + cols - 1) / cols;
      int z = Math.max(20, Math.min(36, Math.min((w - 20 - 40) / (cols + 2), (h - 16) / Math.max(3, rows) - 3)));
      int big = Math.min(52, z * 3 / 2);
      int gw = cols * (z + 3) - 3, gh = rows * (z + 3) - 3;
      int gx = x + (w - gw - 34 - big) / 2, gy = y + (h - gh) / 2;
      for (int i = 0; i < n; i++) {
         this.ingredient(g, gx + i % cols * (z + 3), gy + i / cols * (z + 3), z, i < r.inputs.size() ? r.inputs.get(i) : null);
      }
      PixelIcons.RIGHT.draw(g, gx + gw + 15, y + h / 2 - 3, FluffyScreen.TEXT_DIM);
      this.ingredient(g, gx + gw + 34, y + (h - big) / 2, big, r.output);
   }

   private void drops(GuiGraphicsExtractor g, ItemRepo.Recipe r, int x, int y, int w, int h) {
      this.fit(g, r.note.substring(0, Math.max(0, r.note.indexOf('|'))), x + 12, y + 11, w - 24, FluffyScreen.TEXT);
      Map<String, String> chances = ItemRepo.dropChances(r);
      int cols = Math.max(1, (w - 24) / 130), cell = (w - 24) / cols;
      int y0 = this.beginScroll(g, this.drops, x + 12, y + 26, w - 24, h - 34);
      int i = 0;
      for (ItemRepo.Stack s : r.inputs) {
         int sx = x + 12 + i % cols * cell, sy = y0 + i / cols * 28;
         this.ingredient(g, sx, sy, 25, s);
         String chance = chances.getOrDefault(s.id(), "");
         this.fit(g, name(s.id()), sx + 31, sy + (chance.isEmpty() ? 9 : 3), cell - 36, FluffyScreen.TEXT);
         this.fit(g, chance, sx + 31, sy + 14, cell - 36, FluffyScreen.TEXT_DIM);
         i++;
      }
      this.endScroll(g, this.drops, (i + cols - 1) / cols * 28 - 3);
   }

   private void ingredient(GuiGraphicsExtractor g, int x, int y, int size, ItemRepo.Stack st) {
      this.slot(g, x, y, size, st == null ? null : ItemRepo.stack(st));
      if (st == null) return;
      if (st.amount() > 1) {
         String n = st.amount() >= 1000 ? ItemValue.shortNum(st.amount()) : String.valueOf((long) st.amount());
         g.text(this.font, n, x + size - 2 - this.font.width(n), y + size - 9, 0xFFFFFFFF, true);
      }
      if (this.over(x, y, size, size)) this.hovered = st;
      if (!st.id().equals("SKYBLOCK_COIN")) this.hitAny(x, y, size, size, b -> this.go(st.id(), b == 1));
   }

   private void go(String id, boolean usage) {
      if (!list(id, usage).isEmpty() && !(id.equals(this.view.id()) && usage == this.view.usage())) open(this, id, usage);
   }

   /** Counts what you carry of every ingredient, a few times a second. */
   private void needs(ItemRepo.Recipe r) {
      long now = System.currentTimeMillis();
      if (this.helperFor == r && now - this.helperAt < 300L) return;
      this.helperFor = r;
      this.helperAt = now;
      Map<String, Double> need = new LinkedHashMap<>();
      for (ItemRepo.Stack s : r.inputs) {
         if (s != null && !s.id().equals("SKYBLOCK_COIN")) need.merge(s.id(), s.amount(), Double::sum);
      }
      Map<String, Integer> have = new HashMap<>();
      if (this.minecraft != null && this.minecraft.player != null) {
         var inv = this.minecraft.player.getInventory();
         for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            String id = st.isEmpty() ? null : ItemRepo.idOf(st);
            if (id != null && need.containsKey(id)) have.merge(id, st.getCount(), Integer::sum);
         }
      }
      List<Need> out = new ArrayList<>();
      need.forEach((id, n) -> out.add(new Need(new ItemRepo.Stack(id, 1), name(id), (long)Math.ceil(n), have.getOrDefault(id, 0))));
      this.helper = out;
   }

   /** Craft helper: how much of every ingredient you carry. */
   private void helper(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      double part = 0.0;
      for (Need n : this.helper) part += Math.min(1.0, n.have / (double)Math.max(1L, n.need));
      part /= this.helper.size();
      Fonts.title(g, this.font, "Craft helper", x, y + 1, 1.0F, FluffyScreen.TEXT);
      this.rightText(g, (int)Math.floor(part * 100.0) + "%", x + w, y + 2, FluffyScreen.TEXT_DIM);
      progress(g, x, y + 16, w, part, part >= 1.0 ? Ui.OK : Theme.accent());
      int y0 = this.beginScroll(g, this.needs, x, y + 26, w, h - 26);
      int i = 0;
      for (Need n : this.helper) {
         int ry = y0 + i++ * 27;
         this.ingredient(g, x, ry, 24, n.stack);
         String s = n.have + " / " + n.need;
         this.rightText(g, s, x + w - 2, ry + 8, n.have >= n.need ? Ui.OK : Ui.WARN);
         this.fit(g, n.name, x + 30, ry + 8, w - 38 - Fonts.width(this.font, s), FluffyScreen.TEXT);
      }
      this.endScroll(g, this.needs, i * 27 - 3);
   }

   // ----- input -----

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
      if (!Ui.in(e.x(), e.y(), this.x, this.y, this.w, this.h)) {
         this.minecraft.gui.setScreen(this.parent);
         return true;
      }
      return super.mouseClicked(e, dbl);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      if (!super.mouseScrolled(mx, my, sx, sy)) this.turn(sy > 0 ? -1 : 1);
      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent e) {
      ItemListConfig c = ItemListConfig.get();
      if (e.key() == c.keyBack && !this.history.isEmpty()) {
         this.show(this.history.pop());
         return true;
      }
      if (e.key() == GLFW.GLFW_KEY_ESCAPE || Minecraft.getInstance().options.keyInventory.matches(e)) {
         this.minecraft.gui.setScreen(this.parent);
         return true;
      }
      if (e.key() == GLFW.GLFW_KEY_LEFT) { this.turn(-1); return true; }
      if (e.key() == GLFW.GLFW_KEY_RIGHT) { this.turn(1); return true; }
      if (e.key() == c.keyFavorite) { ItemListOverlay.toggleFavorite(this.view.id()); return true; }
      return super.keyPressed(e);
   }

   /** The back button: the item looked at before this one, or the screen under the window. */
   @Override
   public void onClose() {
      if (this.history.isEmpty()) this.minecraft.gui.setScreen(this.parent);
      else this.show(this.history.pop());
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
