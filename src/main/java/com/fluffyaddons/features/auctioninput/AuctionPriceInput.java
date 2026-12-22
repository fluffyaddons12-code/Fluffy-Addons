package com.fluffyaddons.features.auctioninput;

import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.util.ContainerHooks;
import com.fluffyaddons.core.util.ItemData;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.itemlist.ItemListCalc;
import com.fluffyaddons.features.itemvalue.ItemValue;
import java.lang.reflect.Field;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.lwjgl.glfw.GLFW;

/**
 * Auction Price Input: replaces the auction "starting bid" sign with a text box that understands 10m / 2.5k, shows the
 * item's lowest BIN and has an Undercut mode (lowest BIN minus what you type). Enter also confirms the Create / Confirm
 * Auction menus.
 */
public final class AuctionPriceInput extends Feature {
   public static final AuctionPriceInput INSTANCE = new AuctionPriceInput();
   private static final String ID = "auctioninput";
   private static final List<String> CREATE = List.of("Create BIN Auction", "Create Auction");
   private static final List<String> CONFIRM = List.of("Confirm BIN Auction", "Confirm Auction");
   private static ItemStack item = ItemStack.EMPTY;
   private static String lastInput = "";
   private static Boolean lastUndercut;

   private AuctionPriceInput() {
      super(ID, "Auction Price Input", "A proper price box for auctions, with lowest BIN, 10m / 5k input and an undercut mode", Category.MISC, false);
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
         if (!this.isEnabled() || !(screen instanceof AbstractSignEditScreen sign) || item.isEmpty()) return;
         String[] lines = lines(sign);
         if (lines == null || lines.length < 4) return;
         if (!"^^^^^^^^^^^^^^^".equals(lines[1]) || !"Your auction".equals(lines[2]) || !"starting bid".equals(lines[3])) return;
         SignBlockEntity be = field(sign, SignBlockEntity.class);
         if (be == null) return;
         ItemStack st = item;
         String[] orig = lines.clone();
         mc.execute(() -> {
            InputScreen in = new InputScreen(be.getBlockPos(), orig, st);
            // Swap the screen in directly so the sign is not closed (closing it would send an empty bid).
            if (setScreenDirect(mc.gui, in)) {
               in.init(w, h);
            }
         });
      });
   }

   private static String[] lines(AbstractSignEditScreen s) {
      return field(s, String[].class);
   }

   @SuppressWarnings("unchecked")
   private static <T> T field(Object o, Class<T> type) {
      for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
         for (Field f : c.getDeclaredFields()) {
            if (f.getType() == type) {
               try {
                  f.setAccessible(true);
                  return (T) f.get(o);
               } catch (Exception ignored) {
               }
            }
         }
      }
      return null;
   }

   private static boolean setScreenDirect(Gui gui, Screen screen) {
      try {
         for (Field f : Gui.class.getDeclaredFields()) {
            if (f.getType() == Screen.class) {
               f.setAccessible(true);
               f.set(gui, screen);
               return true;
            }
         }
      } catch (Exception ignored) {
      }
      return false;
   }

   static String fmt(long v) {
      return String.format("%,d", v);
   }

   private static final class InputScreen extends Screen {
      private final BlockPos pos;
      private final String[] orig;
      private final ItemStack stack;
      private EditBox box;
      private Long value;
      private long lowestBin;
      private boolean undercut;

      InputScreen(BlockPos pos, String[] orig, ItemStack stack) {
         super(Component.literal("Auction Price"));
         this.pos = pos;
         this.orig = orig;
         this.stack = stack;
      }

      @Override
      protected void init() {
         this.undercut = Opts.b(ID, "rememberMode", false) && lastUndercut != null ? lastUndercut : Opts.i(ID, "mode", 0) == 1;
         String key = ItemValue.priceKey(this.stack);
         this.lowestBin = key == null ? 0L : Math.round(ItemValue.unitPrice(key, false));
         int cx = this.width / 2, cy = this.height / 2;
         this.box = new EditBox(this.font, cx - 100, cy - 20, 200, 20, Component.literal("Price"));
         this.box.setMaxLength(32);
         this.box.setValue(Opts.b(ID, "rememberText", false) ? lastInput : "");
         this.box.setResponder(v -> {
            lastInput = v;
            this.recalc();
         });
         this.addRenderableWidget(this.box);
         this.setInitialFocus(this.box);
         this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.finish()).bounds(cx - 100, cy + 6, 200, 20).build());
         this.addRenderableWidget(Button.builder(Component.literal(this.modeText()), b -> {
            this.undercut = !this.undercut;
            lastUndercut = this.undercut;
            b.setMessage(Component.literal(this.modeText()));
            this.recalc();
         }).bounds(cx - 100, cy + 30, 200, 20).build());
         this.recalc();
      }

      private String modeText() {
         return "Mode: " + (this.undercut ? "Undercut" : "Normal");
      }

      private void recalc() {
         String t = this.box == null ? "" : this.box.getValue().trim();
         // 10,000,000 has thousands commas; 1,5m is a decimal comma
         t = t.matches("\\d{1,3}(,\\d{3})+(\\D.*)?") ? t.replace(",", "") : t.replace(',', '.');
         Double d = t.isEmpty() ? null : t.matches("\\d+(\\.\\d+)?") ? Double.valueOf(t) : ItemListCalc.eval("=" + t);
         if (d == null || d.isNaN() || d.isInfinite() || d < 0) {
            this.value = null;
            return;
         }
         long v = Math.round(d);
         this.value = this.undercut ? Math.max(0L, this.lowestBin - v) : v;
      }

      @Override
      public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
         int cx = this.width / 2, cy = this.height / 2;
         Theme.panel(g, cx - 110, cy - 88, 220, 146);
         super.extractRenderState(g, mx, my, dt); // the box and buttons, on top of the panel
         int ix = cx - 8, iy = cy - 80;
         g.item(this.stack, ix, iy);
         g.itemDecorations(this.font, this.stack, ix, iy);
         g.centeredText(this.font, this.undercut ? "§6Undercut Mode" : "§6Set Auction Price", cx, cy - 60, 0xFFFFFFFF);
         g.centeredText(this.font, "§7Lowest BIN: §e" + (this.lowestBin > 0 ? fmt(this.lowestBin) : "unknown"), cx, cy - 49, 0xFFFFFFFF);
         String v = this.value != null ? "§aValue: §e" + fmt(this.value) : this.box.getValue().isBlank() ? "§7Enter a value (10m, 5k, 1.5m*2)" : "§cInvalid number";
         g.centeredText(this.font, v, cx, cy - 34, 0xFFFFFFFF);
         if (mx >= ix && mx < ix + 16 && my >= iy && my < iy + 16) {
            g.setTooltipForNextFrame(this.font, Screen.getTooltipFromItem(Minecraft.getInstance(), this.stack), this.stack.getTooltipImage(), mx, my);
         }
      }

      @Override
      public boolean keyPressed(KeyEvent e) {
         if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
            this.finish();
            return true;
         }
         return super.keyPressed(e);
      }

      private void finish() {
         if (this.value == null) return;
         Minecraft mc = Minecraft.getInstance();
         if (mc.getConnection() != null) {
            mc.getConnection().send(new ServerboundSignUpdatePacket(this.pos, List.of(String.valueOf(this.value), this.orig[1], this.orig[2], this.orig[3]), SignTextSlot.FRONT));
         }
         item = ItemStack.EMPTY;
         this.onClose();
      }

      @Override
      public boolean isPauseScreen() {
         return false;
      }
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      return new OptsScreen(parent, this, s -> s
         .dropdown("mode", "Default mode", new String[]{"Normal", "Undercut"}, 0)
         .toggle("rememberText", "Remember last price", false)
         .toggle("rememberMode", "Remember last mode", false)
         .toggle("enter", "Enter confirms auction menus", true));
   }
}
