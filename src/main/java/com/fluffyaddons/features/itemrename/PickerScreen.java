package com.fluffyaddons.features.itemrename;

import com.fluffyaddons.core.ui.Draw;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.ui.Theme;
import com.fluffyaddons.core.ui.WindowScreen;
import com.fluffyaddons.features.itemlist.ItemRepo;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Every helmet skin, dye and item model as tiles, with a search. Clicking one fills that field in the rename menu. */
public final class PickerScreen extends WindowScreen {
   public enum Mode {
      SKINS("Helmet skins"), DYES("Dyes"), MODELS("Item models");

      final String title;

      Mode(String t) {
         this.title = t;
      }
   }

   /** One tile: icon, name, what the search looks in, description and the value it fills in. */
   private record Row(ItemStack icon, String name, String plain, String desc, String value) {
   }

   private static final int TILE_H = 54;
   private final ItemRenameScreen rename;
   private Mode mode;
   private final Map<Mode, List<Row>> all = new EnumMap<>(Mode.class);
   private List<Row> shown = List.of();
   private String query = "";
   private final Scroll scroll = new Scroll();
   private int repoSize = -1;

   PickerScreen(ItemRenameScreen parent, Mode mode) {
      super("Choose a look", parent, 500, 320);
      this.rename = parent;
      this.mode = mode;
   }

   private static List<Row> build(Mode mode) {
      List<Row> out = new ArrayList<>();
      if (mode == Mode.MODELS) {
         for (Item it : BuiltInRegistries.ITEM) {
            if (it == Items.AIR) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(it);
            ItemStack st = new ItemStack(it);
            String name = st.getHoverName().getString();
            String value = id.getNamespace().equals("minecraft") ? "minecraft_" + id.getPath() : id.toString();
            out.add(new Row(st, "§f" + name, (name + " " + id.getPath()).toLowerCase(Locale.ROOT), "§7" + id, value));
         }
      } else {
         for (ItemRepo.Entry e : ItemRepo.all()) {
            if (mode == Mode.DYES) {
               if (!e.id.startsWith("DYE_")) continue;
               String v = ItemRenameScreen.dyeValue(e);
               if (v.isEmpty()) continue;
               out.add(new Row(e.stack(), e.name, e.plainName, (v.contains("-") ? "§dAnimated §7" : "§7") + v, v));
            } else {
               if (e.texture == null || !(e.id.contains("SKIN") || e.plainName.contains("skin"))) continue;
               if (e.id.startsWith("PET_SKIN") || e.id.contains("MINION") || e.plainName.contains("minion")) continue;
               boolean pet = false;
               for (String l : e.lore) if (l.contains("Pet skins") || l.contains(" pets.") || l.contains("Minion Skin")) pet = true;
               if (pet) continue;
               out.add(new Row(e.stack(), e.name, e.plainName, skinDesc(e), e.texture));
            }
         }
      }
      out.sort(Comparator.comparing(Row::plain));
      return out;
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
      List<Row> rows = this.all.computeIfAbsent(this.mode, PickerScreen::build);
      String q = this.query.trim().toLowerCase(Locale.ROOT);
      this.shown = q.isEmpty() ? rows : rows.stream().filter(r -> r.plain.contains(q)).toList();
      this.scroll.top();
   }

   @Override
   protected String sub() {
      return this.w < 380 ? "" : String.format(Locale.ROOT, "%,d", this.shown.size()) + (this.mode == Mode.SKINS ? " skins" : this.mode == Mode.DYES ? " dyes" : " models");
   }

   @Override
   protected void init() {
      super.init();
      this.setInitialFocus(this.searchBox("Search by name", this.query, s -> {
         this.query = s;
         this.filter();
      }));
      this.filter();
   }

   @Override
   protected void draw(GuiGraphicsExtractor g) {
      // The item data may still be on its way when this opens.
      if (this.repoSize != ItemRepo.all().size()) {
         this.repoSize = ItemRepo.all().size();
         this.all.clear();
         this.filter();
      }
      int nw = 84;
      int ny = this.top() + 2;
      for (Mode m : Mode.values()) {
         this.nav(g, this.x + 6, ny, nw, 19, m.title, m == this.mode, () -> {
            this.mode = m;
            this.filter();
         });
         ny += 20;
      }
      int lx = this.x + 6 + nw + 12;
      int lw = this.right() - 4 - lx;
      int vh = this.bottom() - this.top();
      int cols = Math.max(2, (lw + 4) / 78);
      int tw = (lw - 4 * (cols - 1)) / cols;
      int rows = (this.shown.size() + cols - 1) / cols;
      if (this.shown.isEmpty()) {
         this.centerText(g, this.mode != Mode.MODELS && ItemRepo.all().isEmpty() ? "Loading..." : "Nothing is called that", lx, this.top() + vh / 2 - 4, lw, FluffyScreen.TEXT_DIM);
      }
      int top = this.beginScroll(g, this.scroll, lx, this.top(), lw, vh);
      int from = Math.max(0, this.scroll.offset() / (TILE_H + 4));
      Row over = null;
      for (int i = from * cols; i < this.shown.size() && i < (from + vh / (TILE_H + 4) + 2) * cols; i++) {
         Row r = this.shown.get(i);
         int tx = lx + i % cols * (tw + 4);
         int ty = top + i / cols * (TILE_H + 4);
         boolean hov = this.over(tx, ty, tw, TILE_H);
         Draw.roundFill(g, tx, ty, tw, TILE_H, Math.min(Theme.radius(), 6), hov ? Theme.cardHover() : Theme.card());
         if (hov) {
            over = r;
            Draw.roundOutline(g, tx, ty, tw, TILE_H, Math.min(Theme.radius(), 6), Theme.accent());
         }
         g.pose().pushMatrix();
         g.pose().translate(tx + tw / 2.0F - 12, ty + 8);
         g.pose().scale(1.5F, 1.5F);
         g.item(r.icon, 0, 0);
         g.pose().popMatrix();
         this.centerText(g, r.name.replaceAll("§.", ""), tx + 4, ty + 40, tw - 8, hov ? FluffyScreen.TEXT : 0xFFD8D1E8);
         this.hit(tx, ty, tw, TILE_H, () -> {
            this.rename.picked(this.mode, r.value, r.name);
            this.onClose();
         });
      }
      this.endScroll(g, this.scroll, rows * (TILE_H + 4) - 4);
      if (over != null) {
         List<Component> tip = new ArrayList<>();
         if (this.mode == Mode.MODELS) {
            tip.add(Component.literal(over.name));
         } else {
            tip.addAll(Screen.getTooltipFromItem(this.minecraft, over.icon));
         }
         if (!over.desc.isEmpty()) tip.add(1, Component.literal(over.desc));
         g.setComponentTooltipForNextFrame(this.font, tip, this.mx, this.my);
      }
   }
}
