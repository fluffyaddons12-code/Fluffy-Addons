package com.fluffyaddons.core.opts;

import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.hud.Bubble;
import com.fluffyaddons.core.ui.FluffyScreen;
import com.fluffyaddons.core.util.ModSounds;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.screens.Screen;

/** Generic settings screen for modules whose options live in {@link Opts}. */
public class OptsScreen extends FluffyScreen {
   private final Feature feature;
   private final Consumer<OptsScreen> builder;
   private Runnable onSave = () -> {};
   private Runnable onReset = () -> {};

   public OptsScreen(Screen parent, Feature feature, Consumer<OptsScreen> builder) {
      super(feature.name, parent);
      this.feature = feature;
      this.builder = builder;
   }

   @Override
   protected void buildRows() {
      this.rows.add(new Toggle("Enabled", this.feature::isEnabled, this.feature::setEnabled));
      this.builder.accept(this);
   }

   private boolean dock;
   private String chip = "";
   private String left;
   private Runnable runLeft;

   /** A second button beside Done. */
   public OptsScreen footer(String name, Runnable run) {
      this.left = name;
      this.runLeft = run;
      return this;
   }

   @Override
   protected String footerLeft() {
      return this.left;
   }

   @Override
   protected void clickFooterLeft() {
      this.runLeft.run();
   }

   /** Shows the panel at the right edge with the game in full view, and one short tip at the bottom left. */
   public OptsScreen dock(String chip) {
      this.dock = true;
      this.chip = chip;
      return this;
   }

   @Override
   protected boolean dockRight() {
      return this.dock;
   }

   @Override
   protected String chip() {
      return this.chip;
   }

   /** The rows after this stand behind "More options". */
   public OptsScreen rest() {
      this.more();
      return this;
   }

   /** Puts the last n rows side by side. */
   public OptsScreen beside(int n) {
      java.util.List<Row> last = this.rows.subList(this.rows.size() - n, this.rows.size());
      Group group = new Group(last);
      last.clear();
      this.rows.add(group);
      return this;
   }

   /** A compass for a direction in degrees, with the last n rows at its left. */
   public OptsScreen compass(int n, String key, String label, double step, double def, DoubleFunction<String> fmt) {
      String id = this.feature.id;
      java.util.List<Row> last = this.rows.subList(this.rows.size() - n, this.rows.size());
      Row dial = new Compass(label, last, step, () -> Opts.n(id, key, def), v -> Opts.get().nums.put(id + "." + key, v), fmt);
      last.clear();
      this.rows.add(dial);
      return this;
   }

   /** A choice shown as pictures. */
   public OptsScreen tiles(String key, String label, int cols, float shape, String[] options, int def, Painter painter) {
      String id = this.feature.id;
      return this.tiles(label, cols, shape, () -> options, () -> Opts.i(id, key, def), v -> Opts.get().nums.put(id + "." + key, (double)v), painter);
   }

   public OptsScreen tiles(String label, int cols, float shape, java.util.function.Supplier<String[]> options, java.util.function.IntSupplier get,
      java.util.function.IntConsumer set, Painter painter) {
      this.rows.add(new Tiles(label, cols, shape, options, get, set, painter));
      return this;
   }

   /** One more tile after the last {@link #tiles} that does something. */
   public OptsScreen tile(String name, com.fluffyaddons.core.ui.PixelIcons icon, Runnable run) {
      ((Tiles)this.rows.getLast()).extra(name, icon, run);
      return this;
   }

   @Override
   protected String soundModule() {
      return SoundOptions.has(this.feature.id) ? this.feature.id : null;
   }

   public OptsScreen header(String label) {
      this.rows.add(new Header(label));
      return this;
   }

   public OptsScreen toggle(String key, String label, boolean def) {
      String id = this.feature.id;
      this.rows.add(new Toggle(label, () -> Opts.b(id, key, def), v -> Opts.get().bools.put(id + "." + key, v)));
      return this;
   }

   /** A toggle that shows or hides the rows its builder adds after asking for it. */
   public OptsScreen fold(String key, String label, boolean def, Consumer<OptsScreen> rows) {
      String id = this.feature.id;
      this.rows.add(new Toggle(label, () -> Opts.b(id, key, def), v -> {
         Opts.get().bools.put(id + "." + key, v);
         this.rebuildSoon();
      }));
      if (Opts.b(id, key, def)) {
         rows.accept(this);
      }
      return this;
   }

   public OptsScreen slider(String key, String label, double min, double max, double step, double def, DoubleFunction<String> fmt) {
      String id = this.feature.id;
      this.rows.add(new Slider(label, min, max, step, () -> Opts.n(id, key, def), v -> Opts.get().nums.put(id + "." + key, v), fmt));
      return this;
   }

   public OptsScreen dropdown(String key, String label, String[] options, int def) {
      String id = this.feature.id;
      this.rows.add(new Dropdown(label, options, () -> Opts.i(id, key, def), v -> Opts.get().nums.put(id + "." + key, (double)v)));
      return this;
   }

   public OptsScreen color(String key, String label, int def) {
      String id = this.feature.id;
      this.rows.add(new ColorPicker(label, () -> Opts.color(id, key, def), v -> Opts.get().colors.put(id + "." + key, v)));
      return this;
   }

   /** A colour bound to a module's own config field. */
   public OptsScreen color(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
      this.rows.add(new ColorPicker(label, get, set));
      return this;
   }

   /** A dropdown whose choices can change while the screen is open, saved under key. */
   public OptsScreen dropdown(String key, String label, java.util.function.Supplier<String[]> options, int def) {
      String id = this.feature.id;
      this.rows.add(new Dropdown(label, options, () -> Math.min(Opts.i(id, key, def), options.get().length - 1), v -> Opts.get().nums.put(id + "." + key, (double)v)));
      return this;
   }

   /** A toggle bound to a module's own config field instead of {@link Opts}. */
   public OptsScreen toggle(String label, java.util.function.BooleanSupplier get, Consumer<Boolean> set) {
      this.rows.add(new Toggle(label, get, set));
      return this;
   }

   /** A dropdown bound to a module's own config field. */
   public OptsScreen dropdown(String label, java.util.function.Supplier<String[]> options, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
      this.rows.add(new Dropdown(label, options, get, set));
      return this;
   }

   /** A slider bound to a module's own config field. */
   public OptsScreen slider(String label, double min, double max, double step, java.util.function.DoubleSupplier get, java.util.function.DoubleConsumer set, DoubleFunction<String> fmt) {
      this.rows.add(new Slider(label, min, max, step, get, set, fmt));
      return this;
   }

   /** A text box bound to a module's own config field. */
   public OptsScreen text(String label, String placeholder, int max, java.util.function.Supplier<String> get, Consumer<String> set) {
      this.rows.add(new TextInput(label, placeholder, max, get, set));
      return this;
   }

   /** A volume slider for the module's own key, up to twice as loud. */
   public OptsScreen volume(String key, String label, double def) {
      return this.slider(key, label, 0, SoundOptions.MAX_VOLUME, 5, def, SoundOptions::percent);
   }

   /** The pitch of every sound of a module that has its own volume slider. */
   public OptsScreen soundPitch() {
      this.rows.add(SoundOptions.pitchRow(this, this.feature.id));
      return this;
   }

   /** The rows for a player's own sound: a sound ID or a file name, and the folder the files go in. */
   public OptsScreen customSound(java.util.function.Supplier<String> get, Consumer<String> set) {
      return this.text("Custom sound", ModSounds.CUSTOM_HINT, 120, get, set).button("Your sound files (.ogg, .wav)", "Open folder", ModSounds::openFolder);
   }

   /** The look of a {@link Bubble}, as the last rows. */
   public OptsScreen bubble(Bubble.Style style) {
      Bubble.rows(this, this.rows, style);
      return this;
   }

   /** Saves the module's own config too when the screen closes. */
   public OptsScreen onSave(Runnable r) {
      this.onSave = r;
      return this;
   }

   /** Resets the module's own config fields when Reset is pressed. */
   public OptsScreen onReset(Runnable r) {
      this.onReset = r;
      return this;
   }

   /** A row that runs something when clicked, showing value on its right (for example a Test button). */
   /** Sets one of the module's keys right here; the same key as in Options > Controls. */
   public OptsScreen key(String label, net.minecraft.client.KeyMapping mapping) {
      this.rows.add(new Keybind(label, mapping));
      return this;
   }

   /** A key saved as its number (-1 for none), for keys that only count inside a menu. */
   public OptsScreen keyCode(String label, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
      this.rows.add(new KeyCapture(label, get, set));
      return this;
   }

   public OptsScreen button(String label, String value, Runnable run) {
      this.rows.add(new Action(label, run) {
         @Override
         protected String value() {
            return value;
         }
      });
      return this;
   }

   /** Like {@link #button(String, String, Runnable)}, with a value that updates while the screen is open. */
   public OptsScreen button(String label, java.util.function.Supplier<String> value, Runnable run) {
      this.rows.add(new Action(label, run) {
         @Override
         protected String value() {
            return value.get();
         }
      });
      return this;
   }

   @Override
   protected boolean canReset() {
      return true;
   }

   @Override
   protected boolean reset() {
      Opts.reset(this.feature.id);
      this.onReset.run();
      return true;
   }

   @Override
   protected void save() {
      Opts.save();
      this.onSave.run();
   }
}
