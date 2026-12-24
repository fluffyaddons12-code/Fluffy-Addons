package com.fluffyaddons.features.auctioninput;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PixelIcons;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.Ui;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.SignInput;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemlist.ItemListCalc;
import com.fluffyaddons.features.itemvalue.ItemValue;
import com.fluffyaddons.features.trading.AuctionGuard;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/**
 * Auction Price Input: replaces the auction "starting bid" sign with a price box that understands 10m / 2.5k. Its Undercut
 * mode fills in a price just below the lowest BIN. Enter also confirms the Create / Confirm Auction menus.
 */
public final class AuctionPriceInput extends Feature {
   public static final AuctionPriceInput INSTANCE = new AuctionPriceInput();
   private static final String ID = "auctioninput";
   private static final List<String> CREATE = List.of("Create BIN Auction", "Create Auction");
   private static final List<String> CONFIRM = List.of("Confirm BIN Auction", "Confirm Auction");
   /** What is in the auction slot, or empty when the price is set before the item. */
   private static ItemStack item = ItemStack.EMPTY;
   /** Whether {@link #item} is being listed as a BIN, not as a normal auction. */
   private static boolean bin;
   private static String lastInput = "";

   private AuctionPriceInput() {
      super(ID, "Auction Price Input", "A price box instead of the auction sign: type 10m or 5k, or let Undercut fill in just below the lowest BIN", Category.TRADING, false);
   }

   @Override
   public String icon() {
      return "✍";
   }

   private static String title(AbstractContainerScreen<?> s) {
      return Skyblock.strip(s.getTitle().getString()).trim();
   }

   @Override
   public void init() {
      ContainerHooks.SLOT_INPUTS.add((s, slot, button, input) -> {
         if (this.isEnabled() && slot == 31 && CREATE.contains(title(s))) {
            ItemStack st = s.getMenu().getSlot(13).getItem();
            item = ItemData.id(st).isEmpty() ? ItemStack.EMPTY : st.copy();
            bin = title(s).equals(CREATE.get(0));
         }
         return false;
      });
      ContainerHooks.KEYS.add((s, e) -> {
         if (!this.isEnabled() || !Opts.b(ID, "enter", true) || e.key() != GLFW.GLFW_KEY_ENTER && e.key() != GLFW.GLFW_KEY_KP_ENTER) return false;
         String t = title(s);
         int slot = CREATE.contains(t) ? 29 : CONFIRM.contains(t) ? 11 : -1;
         if (slot < 0 || slot >= s.getMenu().slots.size()) return false;
         Slot sl = s.getMenu().getSlot(slot);
         ItemStack st = sl.getItem();
         if (!st.is(net.minecraft.world.level.block.Blocks.DYED_TERRACOTTA.green().asItem())) return false;
         String name = Skyblock.strip(st.getHoverName().getString());
         if (!CREATE.contains(name) && !CONFIRM.contains(name)) return false;
         Minecraft mc = Minecraft.getInstance();
         mc.gameMode.handleContainerInput(s.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
         return true;
      });
      ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
         if (!this.isEnabled()) return;
         SignInput sign = SignInput.of(screen);
         if (sign != null && sign.line(2).trim().equals("Your auction") && sign.line(3).trim().equals("starting bid")) {
            sign.replace(new InputScreen(sign, item, bin), w, h);
         }
      });
   }

   private static final class InputScreen extends WindowScreen {
      private static final String[] MODES = {"Normal", "Undercut"};
      private final SignInput sign;
      private final ItemStack stack;
      private final boolean bin;
      private EditBox box;
      private Long value;
      private long lowestBin;
      private boolean undercut;
      private String warning = "";
      /** The price undercut mode filled in, to tell it from one the player typed. */
      private String filled = "";
      private String typed = "";
      private int ticks;

      InputScreen(SignInput sign, ItemStack stack, boolean bin) {
         super("Set your price", null, 250, 176);
         this.sign = sign;
         this.stack = stack;
         this.bin = bin;
         this.undercut = Opts.i(ID, Opts.b(ID, "rememberMode", true) ? "last" : "mode", Opts.i(ID, "mode", 0)) == 1;
         this.typed = Opts.b(ID, "rememberText", false) ? lastInput : "";
         ItemValue.freshBins();
      }

      @Override
      protected void init() {
         super.init();
         String was = this.box == null ? this.typed : this.box.getValue(); // the window was resized
         this.box = this.box("Price", was, 32, v -> this.recalc());
         this.setInitialFocus(this.box);
         if (this.undercut && was.equals(this.typed)) {
            this.switched();
         } else {
            this.select();
            this.recalc();
         }
      }

      private void mode(boolean undercut) {
         if (this.undercut != undercut) {
            this.undercut = undercut;
            Opts.set(ID, "last", undercut ? 1 : 0); // kept after a restart too
            this.switched();
         }
         this.focusBox();
      }

      private void focusBox() {
         this.setFocused(this.box);
         this.box.setFocused(true);
      }

      /** Types a share of the lowest BIN into the box. */
      private void part(int percent) {
         this.undercut = false;
         Opts.set(ID, "last", 0);
         this.box.setValue(fmt(Math.max(1L, this.lowestBin * percent / 100L)));
         this.focusBox();
      }

      /** Selects the whole price, so typing replaces it. */
      private void select() {
         this.box.moveCursorToEnd(false);
         this.box.setHighlightPos(0);
      }

      private void switched() {
         if (this.undercut) {
            if (!this.box.getValue().equals(this.filled)) {
               this.typed = this.box.getValue();
            }
            this.filled = "";
            this.box.setValue("");
         } else {
            this.box.setValue(this.typed);
            this.select();
         }
         this.recalc();
      }

      /** The price lists may still be loading when the box opens. */
      @Override
      public void tick() {
         if (++this.ticks % 10 == 0) {
            this.recalc();
         }
      }

      private void recalc() {
         this.lowestBin = Math.round(AuctionGuard.lowestBin(this.stack));
         if (this.undercut && this.lowestBin > 0 && this.box.getValue().equals(this.filled)) {
            // follow the lowest BIN until the player types a price; never more than a tenth off cheap items
            long by = Math.min(Opts.i(ID, "by", 5_000), Math.max(1L, this.lowestBin / 10));
            String price = fmt(Math.max(1L, this.lowestBin - by));
            if (!price.equals(this.filled)) {
               this.filled = price;
               this.box.setValue(price); // comes back here through the responder
               this.box.moveCursorToEnd(false);
               return;
            }
         }
         this.value = parse(this.box.getValue());
         this.warning = this.value == null || !this.bin ? "" : AuctionGuard.listWarning(this.stack, this.value);
      }

      private static Long parse(String t) {
         t = t.trim();
         // 10,000,000 has thousands commas; 1,5m is a decimal comma
         t = t.matches("\\d{1,3}(,\\d{3})+(\\D.*)?") ? t.replace(",", "") : t.replace(',', '.');
         Double d = t.isEmpty() ? null : t.matches("\\d+(\\.\\d+)?") ? Double.valueOf(t) : ItemListCalc.eval("=" + t);
         return d == null || d.isNaN() || d.isInfinite() || d < 0 ? null : (Long) Math.round(d);
      }

      private String status() {
         if (!this.warning.isEmpty()) {
            return this.warning;
         }
         if (this.box.getValue().isBlank()) {
            if (this.undercut && this.stack.isEmpty()) {
               return "§cUndercut needs an item in the auction";
            }
            return !this.undercut || this.lowestBin > 0 ? "§7Type a price, like 10m or 5k"
               : ItemValue.pricesLoading() && this.ticks < 200 ? "§7Finding the lowest BIN..." : "§cNo lowest BIN found, type a price";
         }
         return this.value == null ? "§cNot a number" : "§6" + fmt(this.value) + " §7coins";
      }

      @Override
      protected void draw(GuiGraphicsExtractor g) {
         int lx = this.left(), lw = this.right() - lx, y = this.top();
         Draw.roundFill(g, lx, y, 28, 28, Math.min(Theme.radius(), 6), Theme.card());
         if (this.stack.isEmpty()) {
            PixelIcons.PLUS.draw(g, lx + 11, y + 11, FluffyScreen.TEXT_MUTED);
            this.fit(g, "No item yet", lx + 36, y + 4, lw - 36, FluffyScreen.TEXT);
            this.fit(g, "The price goes on the next one", lx + 36, y + 17, lw - 36, FluffyScreen.TEXT_DIM);
         } else {
            g.item(this.stack, lx + 6, y + 6);
            g.itemDecorations(this.font, this.stack, lx + 6, y + 6);
            this.fit(g, ItemData.formatted(this.stack.getHoverName()), lx + 36, y + 4, lw - 36, FluffyScreen.TEXT);
            this.text(g, "Lowest now ", lx + 36, y + 17, FluffyScreen.TEXT_DIM);
            this.text(g, this.lowestBin > 0 ? fmt(this.lowestBin) : "not known", lx + 36 + Fonts.width(this.font, "Lowest now "), y + 17, this.lowestBin > 0 ? Ui.GOLD : FluffyScreen.TEXT_MUTED);
         }
         this.field(g, this.box, lx, y + 36, lw, 22);
         this.fit(g, this.status(), lx + 2, y + 63, lw - 4, FluffyScreen.TEXT);
         int by = y + 77;
         int sw = this.seg(g, lx, by, 0, 19, MODES, this.undercut ? 1 : 0, i -> this.mode(i == 1));
         if (this.lowestBin > 0) {
            int bx = lx + sw + 5, bw = (this.right() - bx - 6) / 3;
            this.button(g, bx, by, bw, 19, "-1%", null, false, () -> this.part(99));
            this.button(g, bx + bw + 3, by, bw, 19, "-5%", null, false, () -> this.part(95));
            this.button(g, bx + 2 * bw + 6, by, bw, 19, "Same", null, false, () -> this.part(100));
         }
         this.button(g, lx, by + 26, lw, 21, "Set price", null, this.value != null, this::finish);
         if (!this.stack.isEmpty() && this.over(lx, y, 28, 28)) {
            g.setTooltipForNextFrame(this.font, Screen.getTooltipFromItem(Minecraft.getInstance(), this.stack), this.stack.getTooltipImage(), this.mx, this.my);
         }
      }

      @Override
      public boolean keyPressed(KeyEvent e) {
         if (this.getFocused() == this.box && (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            this.finish();
            return true;
         }
         return super.keyPressed(e);
      }

      private void finish() {
         if (this.value == null) return;
         if (!this.undercut) {
            lastInput = this.box.getValue();
         }
         this.sign.send(String.valueOf(this.value));
         item = ItemStack.EMPTY;
         this.onClose();
      }

      /** Esc, or anything else that closes the box. */
      @Override
      public void removed() {
         super.removed();
         this.sign.cancel();
      }

      @Override
      public boolean isPauseScreen() {
         return false;
      }
   }

   private static String fmt(long v) {
      return String.format(Locale.ROOT, "%,d", v);
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("mode", "Default mode", new String[]{"Normal", "Undercut"}, 0)
         .slider("by", "Undercut by", 1_000, 1_000_000, 1_000, 5_000, v -> fmt((long) v))
         .toggle("rememberMode", "Remember last mode", true)
         .toggle("rememberText", "Remember last price", false)
         .toggle("enter", "Enter confirms auction menus", true));
   }
}
