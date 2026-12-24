package com.fluffyaddons.features.missingaccessories;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyBaseScreen;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.Keys;
import com.fluffyaddons.core.util.Ticks;
import com.fluffyaddons.features.itemlist.ItemRepo;
import com.fluffyaddons.features.profileviewer.SkyNetworth;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The list. Click a row to look for it on the Auction House. */
final class MissingScreen extends FluffyBaseScreen {
   private static final int ROW = 22;
   /** The item repo's upgrade families; read once a game. */
   private static JsonObject misc;
   private static CompletableFuture<Void> reading;

   private List<AccessoryMath.Missing> list = List.of();
   private String summary = "";
   private long builtAt = -1000L;
   private int builtFor = -1;
   private int scroll;
   private int px, py, pw, ph;

   MissingScreen() {
      super(Component.literal("Missing Accessories"), null);
   }

   @Override
   protected void init() {
      this.pw = Math.min(this.width - 16, 400);
      this.ph = Math.min(this.height - 16, 300);
      this.px = (this.width - this.pw) / 2;
      this.py = (this.height - this.ph) / 2;
      MissingAccessories.INSTANCE.fetch();
      SkyNetworth.loadItems();
      this.builtFor = -1;
   }

   private static void readMisc() {
      if (misc != null || reading != null && !reading.isDone()) return;
      reading = CompletableFuture.runAsync(() -> {
         String s = ItemRepo.constant("misc.json");
         if (s != null) misc = JsonParser.parseString(s).getAsJsonObject();
      });
   }

   /** Again when what you own changes, and every few seconds for prices that have just arrived. */
   private void build() {
      int version = MissingAccessories.INSTANCE.version;
      long now = Ticks.now();
      boolean waiting = this.list.isEmpty();
      if (version == this.builtFor && now - this.builtAt < (waiting ? 20 : 100)) return;
      this.builtFor = version;
      this.builtAt = now;
      readMisc();
      boolean prices = SkyNetworth.ready();
      if (misc == null || !prices) return;
      this.list = AccessoryMath.find(SkyNetworth.itemList(), misc, MissingAccessories.INSTANCE.owned(), SkyNetworth::price);
      int mp = 0, priced = 0;
      for (AccessoryMath.Missing m : this.list) {
         if (m.price() > 0) {
            priced++;
            mp += m.gain();
         }
      }
      this.summary = priced + " to buy (+" + mp + " MP), " + (this.list.size() - priced) + " not sold";
      this.scroll = this.clamp(this.scroll);
   }

   private int top() {
      return this.py + 34;
   }

   private int listH() {
      return this.ph - 34 - 18;
   }

   private int clamp(int v) {
      return Math.max(0, Math.min(Math.max(0, this.list.size() * ROW - this.listH()), v));
   }

   private int rowAt(double mx, double my) {
      if (mx < this.px + 6 || mx >= this.px + this.pw - 10 || my < this.top() || my >= this.top() + this.listH()) return -1;
      int i = (int)(my - this.top() + this.scroll) / ROW;
      return i < this.list.size() ? i : -1;
   }

   private static String coins(double v) {
      if (v >= 1e9) return String.format(Locale.ROOT, "%.2fB", v / 1e9);
      if (v >= 1e6) return String.format(Locale.ROOT, "%.1fM", v / 1e6);
      return v >= 1e3 ? String.format(Locale.ROOT, "%.0fk", v / 1e3) : String.format(Locale.ROOT, "%.0f", v);
   }

   private static String color(String tier) {
      return switch (tier) {
         case "UNCOMMON" -> "§a";
         case "RARE" -> "§9";
         case "EPIC" -> "§5";
         case "LEGENDARY" -> "§6";
         case "MYTHIC" -> "§d";
         case "SPECIAL", "VERY_SPECIAL" -> "§c";
         default -> "§f";
      };
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      if (Keys.button(e) == 0) {
         int i = this.rowAt(e.x(), e.y());
         if (i >= 0 && this.list.get(i).price() > 0) {
            this.minecraft.gui.setScreen(null);
            this.minecraft.player.connection.sendCommand("ahs " + this.list.get(i).name());
            return true;
         }
      }
      return super.mouseClicked(e, doubled);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = this.clamp(this.scroll - (int)(sy * ROW * 2));
      return true;
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      this.build();
      Theme.panel(g, this.px, this.py, this.pw, this.ph);
      g.text(this.font, "Missing Accessories", this.px + 8, this.py + 7, 0xFFFFFFFF, true);
      g.text(this.font, this.summary, this.px + 8, this.py + 21, FluffyScreen.TEXT_DIM, false);
      String head = "cheapest MP first";
      g.text(this.font, head, this.px + this.pw - 8 - this.font.width(head), this.py + 7, FluffyScreen.TEXT_MUTED, false);
      int top = this.top(), h = this.listH(), w = this.pw - 16;
      Draw.roundFill(g, this.px + 6, top, this.pw - 12, h, 4, Theme.sunken());
      g.enableScissor(this.px, top, this.px + this.pw, top + h);
      int over = this.rowAt(mx, my);
      ItemStack tip = ItemStack.EMPTY;
      for (int i = this.scroll / ROW; i < this.list.size() && i * ROW - this.scroll < h; i++) {
         AccessoryMath.Missing m = this.list.get(i);
         int y = top + i * ROW - this.scroll;
         if (i == over) Draw.roundFill(g, this.px + 7, y + 1, w - 2, ROW - 2, 3, Theme.cardHover());
         ItemRepo.Entry entry = ItemRepo.get(m.id());
         ItemStack icon = entry != null ? entry.stack() : null;
         if (icon != null) g.item(icon, this.px + 9, y + 3);
         String price = m.price() > 0 ? coins(m.price()) : "not sold";
         String per = m.price() > 0 ? "+" + m.gain() + " MP, " + coins(m.perMp()) + " each" : "+" + m.gain() + " MP";
         int right = this.px + this.pw - 12;
         g.text(this.font, price, right - this.font.width(price), y + 3, m.price() > 0 ? 0xFFFFD040 : FluffyScreen.TEXT_MUTED, false);
         g.text(this.font, per, right - this.font.width(per), y + 13, FluffyScreen.TEXT_DIM, false);
         int room = w - 40 - Math.max(this.font.width(price), this.font.width(per));
         g.text(this.font, this.font.plainSubstrByWidth(color(m.tier()) + m.name(), room), this.px + 29, y + 3, FluffyScreen.TEXT, false);
         if (m.from() != null) {
            ItemRepo.Entry from = ItemRepo.get(m.from());
            String s = "upgrades your " + (from != null ? from.name.replaceAll("§.", "") : m.from());
            g.text(this.font, this.font.plainSubstrByWidth(s, room), this.px + 29, y + 13, FluffyScreen.TEXT_MUTED, false);
         }
         if (i == over && icon != null && mx < this.px + 27) tip = icon;
      }
      g.disableScissor();
      if (this.list.size() * ROW > h) {
         int size = Math.max(12, h * h / (this.list.size() * ROW));
         Draw.roundFill(g, this.px + this.pw - 9, top + (h - size) * this.scroll / (this.list.size() * ROW - h), 2, size, 1, Theme.accent(0.6F));
      }
      if (this.list.isEmpty()) g.text(this.font, this.builtAt >= 0 && !this.summary.isEmpty() ? "Nothing missing" : "Loading items and prices...", this.px + 12, top + 6, FluffyScreen.TEXT_DIM, false);
      String foot = MissingAccessories.INSTANCE.apiState;
      if (foot.isEmpty()) foot = MissingAccessories.INSTANCE.knowsBag() ? "Click a row to search the Auction House" : "Open your Accessory Bag once so it knows what you have";
      g.text(this.font, FluffyScreen.fit(this.font, foot, this.pw - 16), this.px + 8, this.py + this.ph - 13, FluffyScreen.TEXT_MUTED, false);
      super.extractRenderState(g, mx, my, dt);
      if (!tip.isEmpty()) g.setTooltipForNextFrame(this.font, tip, mx, my);
   }
}
