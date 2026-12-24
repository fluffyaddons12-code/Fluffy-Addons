package com.fluffyaddons.features.auctioninput;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Fonts;
import com.fluffyaddons.core.ui.PrimaryButton;
import com.fluffyaddons.core.ui.Theme;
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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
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

   private static final class InputScreen extends Screen {
      private static final int W = 220, H = 106;
      private final SignInput sign;
      private final ItemStack stack;
      private final boolean bin;
      private EditBox box;
      private PrimaryButton done;
      private Long value;
      private long lowestBin;
      private boolean undercut;
      private String warning = "";
      /** The price undercut mode filled in, to tell it from one the player typed. */
      private String filled = "";
      private String typed = "";
      private int ticks;

      InputScreen(SignInput sign, ItemStack stack, boolean bin) {
         super(Component.literal("Auction Price"));
         this.sign = sign;
         this.stack = stack;
         this.bin = bin;
         this.undercut = Opts.i(ID, Opts.b(ID, "rememberMode", true) ? "last" : "mode", Opts.i(ID, "mode", 0)) == 1;
         this.typed = Opts.b(ID, "rememberText", false) ? lastInput : "";
         ItemValue.freshBins();
      }

      private int left() {
         return (this.width - W) / 2;
      }

      private int top() {
         return (this.height - H) / 2;
      }

      @Override
      protected void init() {
         int x = this.left() + 10, y = this.top() + 34;
         String was = this.box == null ? this.typed : this.box.getValue(); // the window was resized
         this.box = new EditBox(this.font, x, y, W - 20, 20, Component.literal("Price"));
         this.box.setMaxLength(32);
         this.box.setValue(was);
         this.box.setResponder(v -> this.recalc());
         this.addRenderableWidget(this.box);
         this.setInitialFocus(this.box);
         int half = (W - 26) / 2;
         this.addRenderableWidget(Button.builder(Component.literal(this.modeText()), b -> {
            this.undercut = !this.undercut;
            Opts.set(ID, "last", this.undercut ? 1 : 0); // kept after a restart too
            b.setMessage(Component.literal(this.modeText()));
            this.switched();
            this.setFocused(this.box);
         }).bounds(x, y + 42, half, 20).build());
         this.done = new PrimaryButton(x + half + 6, y + 42, half, 20, "Set price", this::finish);
         this.addRenderableWidget(this.done);
         if (this.undercut && was.equals(this.typed)) {
            this.switched();
         } else {
            this.select();
            this.recalc();
         }
      }

      private String modeText() {
         return this.undercut ? "Undercut" : "Normal";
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
         this.done.active = this.value != null;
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
      public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
         int x = this.left(), y = this.top();
         Theme.panel(g, x, y, W, H);
         super.extractRenderState(g, mx, my, dt); // the box and buttons, on top of the panel
         int ix = x + 11, iy = y + 10;
         if (this.stack.isEmpty()) {
            Fonts.text(g, this.font, "Auction price", ix, iy - 1, 0xFFF2EEF9, false);
            Fonts.text(g, this.font, "§7No item in the auction yet", ix, iy + 10, 0xFFFFFFFF, false);
            Fonts.text(g, this.font, this.status(), x + 12, y + 60, 0xFFFFFFFF, false);
            return;
         }
         g.item(this.stack, ix, iy);
         g.itemDecorations(this.font, this.stack, ix, iy);
         int tx = ix + 23;
         String name = ItemData.formatted(this.stack.getHoverName());
         Fonts.text(g, this.font, FluffyScreen.fit(this.font, name, W - 44), tx, iy - 1, 0xFFF2EEF9, false);
         Fonts.text(g, this.font, "§7Lowest BIN: " + (this.lowestBin > 0 ? "§6" + fmt(this.lowestBin) : "§8unknown"), tx, iy + 10, 0xFFFFFFFF, false);
         Fonts.text(g, this.font, this.status(), x + 12, y + 60, 0xFFFFFFFF, false);
         if (mx >= ix && mx < ix + 16 && my >= iy && my < iy + 16) {
            g.setTooltipForNextFrame(this.font, Screen.getTooltipFromItem(Minecraft.getInstance(), this.stack), this.stack.getTooltipImage(), mx, my);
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
