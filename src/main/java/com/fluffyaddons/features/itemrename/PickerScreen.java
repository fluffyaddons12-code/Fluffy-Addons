package com.fluffyaddons.features.itemrename;

import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A searchable list of helmet skins, dyes or item models. Clicking one fills that field in the rename menu. */
public final class PickerScreen extends Screen {
   public enum Mode {
      SKINS("Helmet Skins"), DYES("Dyes"), MODELS("Item Models");

      final String title;

      Mode(String t) {
         this.title = t;
      }
   }

   /** One row: icon, name, description, the value it fills in, and a colour swatch (-1 = none, dyes use value). */
   private record Row(ItemStack icon, String name, String plain, String desc, String value) {
   }

   private static final int W = 280, ROW = 22;
   private final ItemRenameScreen parent;
   private final Mode mode;
   private final List<Row> all = new ArrayList<>();
   private List<Row> shown = new ArrayList<>();
   private EditBox search;
   private int scroll, px, py, ph, repoSize = -1;

   PickerScreen(ItemRenameScreen parent, Mode mode) {
      super(Component.literal(mode.title));
      this.parent = parent;
      this.mode = mode;
   }

   private void build() {
      this.all.clear();
      if (this.mode == Mode.MODELS) {
         for (Item it : BuiltInRegistries.ITEM) {
            if (it == Items.AIR) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(it);
            ItemStack st = new ItemStack(it);
            String name = st.getHoverName().getString();
            String value = id.getNamespace().equals("minecraft") ? "minecraft_" + id.getPath() : id.toString();
            this.all.add(new Row(st, "§f" + name, (name + " " + id.getPath()).toLowerCase(Locale.ROOT), "§7" + id, value));
         }
      } else {
         List<ItemRepo.Entry> repo = ItemRepo.all();
         this.repoSize = repo.size();
         for (ItemRepo.Entry e : repo) {
            if (this.mode == Mode.DYES) {
               if (!e.id.startsWith("DYE_")) continue;
               String v = ItemRenameScreen.dyeValue(e);
               if (v.isEmpty()) continue;
               this.all.add(new Row(e.stack(), e.name, e.plainName, (v.contains("-") ? "§dAnimated §7" : "§7") + v, v));
            } else {
               if (e.texture == null || !(e.id.contains("SKIN") || e.plainName.contains("skin"))) continue;
               if (e.id.startsWith("PET_SKIN") || e.id.contains("MINION") || e.plainName.contains("minion")) continue;
               boolean pet = false;
               for (String l : e.lore) if (l.contains("Pet skins") || l.contains(" pets.") || l.contains("Minion Skin")) pet = true;
               if (pet) continue;
               this.all.add(new Row(e.stack(), e.name, e.plainName, skinDesc(e), e.texture));
            }
         }
      }
      this.all.sort(Comparator.comparing(Row::plain));
      filter();
   }

   private static String skinDesc(ItemRepo.Entry e) {
      for (int i = 0; i < e.lore.size(); i++) {
         String p = e.lore.get(i).replaceAll("§.", "").trim();
         if (p.contains("applied to")) {
            String rest = p.substring(p.indexOf("applied to") + 10).trim();
            if (rest.isEmpty() && i + 1 < e.lore.size()) rest = e.lore.get(i + 1).replaceAll("§.", "").trim();
            return "§7For " + rest.replaceAll("[.!]$", "");
         }
      }
      return "";
   }

   private void filter() {
      String q = this.search == null ? "" : this.search.getValue().trim().toLowerCase(Locale.ROOT);
      List<Row> out = new ArrayList<>();
      for (Row r : this.all) if (q.isEmpty() || r.plain().contains(q)) out.add(r);
      this.shown = out;
      this.scroll = Math.min(this.scroll, maxScroll());
   }

   private int listY() {
      return this.py + 40;
   }

   private int listH() {
      return this.ph - 68;
   }

   private int maxScroll() {
      return Math.max(0, this.shown.size() * ROW - listH());
   }

   @Override
   protected void init() {
      this.ph = Math.min(this.height - 20, 320);
      this.px = (this.width - W) / 2;
      this.py = (this.height - this.ph) / 2;
      String q = this.search == null ? "" : this.search.getValue();
      this.search = new EditBox(this.font, this.px + 8, this.py + 20, W - 16, 14, Component.literal("Search"));
      this.search.setHint(Component.literal("§8Search " + this.mode.title.toLowerCase(Locale.ROOT) + " by name..."));
      this.search.setValue(q);
      this.search.setResponder(t -> {
         this.scroll = 0;
         filter();
      });
      this.addRenderableWidget(this.search);
      this.setInitialFocus(this.search);
      this.addRenderableWidget(Button.builder(Component.literal("Back"), b -> this.onClose()).bounds(this.px + W - 68, this.py + this.ph - 24, 60, 18).build());
      build();
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().gui.setScreen(this.parent);
   }

   @Override
   public boolean mouseScrolled(double mx, double my, double sx, double sy) {
      this.scroll = Math.max(0, Math.min(maxScroll(), this.scroll - (int) (sy * ROW * 2)));
      return true;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
      if (e.x() >= this.px && e.x() < this.px + W && e.y() >= listY() && e.y() < listY() + listH()) {
         int idx = (int) ((e.y() - listY() + this.scroll) / ROW);
         if (idx >= 0 && idx < this.shown.size()) {
            Row r = this.shown.get(idx);
            this.parent.picked(this.mode, r.value(), r.name());
            this.onClose();
            return true;
         }
      }
      return super.mouseClicked(e, doubled);
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
      if (this.mode != Mode.MODELS && this.repoSize != ItemRepo.all().size()) build();
      Theme.panel(g, this.px, this.py, W, this.ph);
      g.text(this.font, "§d" + this.mode.title + " §8(" + this.shown.size() + ")", this.px + 8, this.py + 7, 0xFFFFFFFF, true);
      g.enableScissor(this.px, listY(), this.px + W, listY() + listH());
      Row hovered = null;
      int first = this.scroll / ROW;
      for (int i = first; i < this.shown.size() && i <= first + listH() / ROW + 1; i++) {
         Row r = this.shown.get(i);
         int ry = listY() + i * ROW - this.scroll;
         boolean hov = mx >= this.px && mx < this.px + W && my >= Math.max(ry, listY()) && my < Math.min(ry + ROW, listY() + listH());
         if (hov) {
            g.fill(this.px + 4, ry, this.px + W - 4, ry + ROW, 0x33FFFFFF);
            hovered = r;
         }
         g.item(r.icon(), this.px + 8, ry + 3);
         g.text(this.font, this.font.plainSubstrByWidth(r.name(), W - 50), this.px + 28, ry + 2, 0xFFFFFFFF, false);
         g.text(this.font, this.font.plainSubstrByWidth(r.desc(), W - 50), this.px + 28, ry + 12, 0xFFFFFFFF, false);
         if (this.mode == Mode.DYES) {
            int c = ItemRename.dyeNow(r.value());
            if (c >= 0) g.fill(this.px + W - 18, ry + 6, this.px + W - 8, ry + 16, 0xFF000000 | c);
         }
      }
      g.disableScissor();
      if (this.shown.isEmpty()) {
         g.text(this.font, this.mode != Mode.MODELS && ItemRepo.all().isEmpty() ? "§7Loading..." : "§7Nothing found", this.px + 10, listY() + 4, 0xFFFFFFFF, false);
      }
      g.text(this.font, "§7Click one to use it", this.px + 8, this.py + this.ph - 19, 0xFFFFFFFF, false);
      super.extractRenderState(g, mx, my, dt);
      if (hovered != null) g.setTooltipForNextFrame(this.font, hovered.icon(), mx, my);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
