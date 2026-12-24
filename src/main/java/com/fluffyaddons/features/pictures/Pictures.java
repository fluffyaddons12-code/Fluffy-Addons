package com.fluffyaddons.features.pictures;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.opts.Opts;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.FilePicker;
import com.fluffyaddons.core.util.Guard;
import com.fluffyaddons.features.cape.CapeLoader;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/**
 * The player's own pictures and GIFs (config/fluffyaddons/pictures/), shared by GIF HUD, Menu Backgrounds and Inventory
 * Backgrounds. Decoded off the game thread, shrunk to a size and pixel budget, and dropped when nothing draws them.
 */
public final class Pictures {
   public static final String[] QUALITY = {"Low (weak PCs)", "Normal", "High"};
   private static final int[] SIDE = {480, 854, 1280};
   /** Most pixels all frames of one GIF may hold together (4 bytes each). */
   private static final long[] BUDGET = {6_000_000L, 14_000_000L, 28_000_000L};
   private static final int MAX_FRAMES = 200;
   private static final long MAX_BYTES = 60L * 1024 * 1024;
   private static final long UNUSED_MS = 120_000L;

   private static final Map<String, Picture> LOADED = new HashMap<>();
   private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "Fluffy-Addons pictures");
      t.setDaemon(true);
      t.setPriority(Thread.MIN_PRIORITY);
      return t;
   });
   private static List<String> library = List.of();
   private static long listedAt;
   private static boolean started;

   private Pictures() {
   }

   /** One loaded picture; no frames until it is ready. */
   public static final class Picture {
      private Identifier[] ids = new Identifier[0];
      private int[] ends = new int[0];
      private int width = 1;
      private int height = 1;
      private boolean dropped;
      private long lastUsed = System.currentTimeMillis();

      public boolean ready() {
         return this.ids.length > 0;
      }

      public int width() {
         return this.width;
      }

      public int height() {
         return this.height;
      }

      /** The frame to show now; only call when ready. speed 0 holds the first frame. */
      Identifier frame(float speed) {
         if (this.ids.length == 1 || speed <= 0.0F) {
            return this.ids[0];
         }
         long t = (long)(System.currentTimeMillis() * (double)speed) % Math.max(1, this.ends[this.ends.length - 1]);
         int lo = 0;
         int hi = this.ends.length - 1;
         while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (t < this.ends[mid]) {
               hi = mid;
            } else {
               lo = mid + 1;
            }
         }
         return this.ids[lo];
      }
   }

   public static Path folder() {
      return FeatureConfig.dir().resolve("pictures");
   }

   /** Frees pictures nothing has drawn for a while. Called from each module's init. */
   static void start() {
      if (started) {
         return;
      }
      started = true;
      Guard.endTick(mc -> {
         if (LOADED.isEmpty() || mc.player != null && mc.player.tickCount % 100 != 0) {
            return;
         }
         long now = System.currentTimeMillis();
         for (Iterator<Picture> it = LOADED.values().iterator(); it.hasNext();) {
            Picture p = it.next();
            if (now - p.lastUsed > UNUSED_MS) {
               release(p);
               it.remove();
            }
         }
      });
   }

   private static void release(Picture p) {
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      for (Identifier id : p.ids) {
         tm.release(id);
      }
      p.ids = new Identifier[0];
      p.dropped = true;
   }

   /** The picture for a file of the library, loading it if needed. Null when no file is set. blur 0-10. */
   public static Picture get(String file, int blur) {
      if (file == null || file.isEmpty()) {
         return null;
      }
      int q = Math.max(0, Math.min(2, Opts.i("pictures", "quality", 1)));
      String key = q + "|" + blur + "|" + file;
      Picture p = LOADED.get(key);
      if (p == null) {
         p = new Picture();
         LOADED.put(key, p);
         Picture target = p;
         Path path = folder().resolve(file);
         POOL.execute(() -> load(path, q, blur, target));
      }
      p.lastUsed = System.currentTimeMillis();
      return p;
   }

   private static void load(Path path, int quality, int blur, Picture into) {
      try {
         if (!Files.isRegularFile(path)) {
            throw new IOException("file not found");
         }
         if (Files.size(path) > MAX_BYTES) {
            throw new IOException("file is over 60 MB");
         }
         CapeLoader.Decoded d = CapeLoader.decode(Files.readAllBytes(path), SIDE[quality], MAX_FRAMES, BUDGET[quality]);
         if (blur > 0) {
            int radius = Math.max(1, blur * Math.max(d.w(), d.h()) / 500);
            for (int[] frame : d.frames()) {
               blur(frame, d.w(), d.h(), radius);
            }
         }
         Minecraft.getInstance().execute(() -> upload(d, into));
      } catch (Throwable e) {
         LoggerFactory.getLogger("fluffyaddons").warn("Pictures: couldn't load {}", path, e);
         String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
         Minecraft.getInstance().execute(() -> Chat.mod("§cCouldn't show " + path.getFileName() + ": " + why));
      }
   }

   private static int uploads;

   private static void upload(CapeLoader.Decoded d, Picture into) {
      if (into.dropped) {
         return;
      }
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      int n = uploads++;
      Identifier[] ids = new Identifier[d.frames().size()];
      int[] ends = new int[ids.length];
      int total = 0;
      for (int i = 0; i < ids.length; i++) {
         DynamicTexture tex = new DynamicTexture(() -> "fluffyaddons picture", d.w(), d.h(), false);
         NativeImage image = tex.getPixels();
         int[] px = d.frames().get(i);
         for (int y = 0; y < d.h(); y++) {
            for (int x = 0; x < d.w(); x++) {
               int c = px[y * d.w() + x];
               image.setPixelABGR(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
            }
         }
         tex.upload();
         ids[i] = FluffyAddons.id("picture/" + n + "/" + i);
         tm.register(ids[i], tex);
         total += Math.max(20, d.delays().get(i));
         ends[i] = total;
      }
      into.width = d.w();
      into.height = d.h();
      into.ends = ends;
      into.ids = ids;
   }

   /** Two passes of a box blur, done once at load so drawing costs nothing extra. */
   private static void blur(int[] px, int w, int h, int r) {
      int[] tmp = new int[px.length];
      for (int pass = 0; pass < 2; pass++) {
         line(px, tmp, w, h, 1, w, r);
         line(tmp, px, h, w, w, 1, r);
      }
   }

   private static void line(int[] in, int[] out, int len, int lines, int step, int lineStep, int r) {
      int size = r * 2 + 1;
      for (int l = 0; l < lines; l++) {
         int at = l * lineStep;
         int a = 0;
         int red = 0;
         int g = 0;
         int b = 0;
         for (int i = -r; i <= r; i++) {
            int c = in[at + Math.max(0, Math.min(len - 1, i)) * step];
            a += c >>> 24;
            red += c >> 16 & 255;
            g += c >> 8 & 255;
            b += c & 255;
         }
         for (int i = 0; i < len; i++) {
            out[at + i * step] = a / size << 24 | red / size << 16 | g / size << 8 | b / size;
            int add = in[at + Math.min(len - 1, i + r + 1) * step];
            int gone = in[at + Math.max(0, i - r) * step];
            a += (add >>> 24) - (gone >>> 24);
            red += (add >> 16 & 255) - (gone >> 16 & 255);
            g += (add >> 8 & 255) - (gone >> 8 & 255);
            b += (add & 255) - (gone & 255);
         }
      }
   }

   private static boolean picture(String name) {
      String n = name.toLowerCase(Locale.ROOT);
      return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif");
   }

   /** File names in the pictures folder, listed again at most once a second. */
   public static List<String> library() {
      long now = System.currentTimeMillis();
      if (now - listedAt > 1000L) {
         listedAt = now;
         List<String> out = new ArrayList<>();
         if (Files.isDirectory(folder())) {
            try (Stream<Path> files = Files.list(folder())) {
               files.map(p -> p.getFileName().toString()).filter(Pictures::picture).sorted(String.CASE_INSENSITIVE_ORDER).forEach(out::add);
            } catch (IOException ignored) {
            }
         }
         library = out;
      }
      return library;
   }

   /** Choices for a settings dropdown: "None" then every file. */
   static String[] choices() {
      List<String> out = new ArrayList<>();
      out.add("None");
      out.addAll(library());
      return out.toArray(String[]::new);
   }

   static int choiceOf(String file) {
      return library().indexOf(file) + 1;
   }

   static String choice(int index) {
      List<String> l = library();
      return index <= 0 || index > l.size() ? "" : l.get(index - 1);
   }

   /** Draws a small still of a file of the library, for the picture choices. Nothing for "None". */
   static void still(net.minecraft.client.gui.GuiGraphicsExtractor g, String file, int x, int y, int w, int h) {
      if (file.isEmpty()) {
         com.fluffyaddons.core.ui.PixelIcons.BAN.centered(g, x, y, w, h, com.fluffyaddons.core.ui.FluffyScreen.TEXT_MUTED);
         return;
      }
      Path path = folder().resolve(file);
      com.fluffyaddons.core.ui.Thumbs.draw(g, "picture " + file, x, y, w, h, () -> {
         try {
            if (Files.size(path) > MAX_BYTES) {
               return null;
            }
            CapeLoader.Decoded d = CapeLoader.decode(Files.readAllBytes(path), 160, 1, BUDGET[0]);
            return new com.fluffyaddons.core.ui.Thumbs.Pixels(d.frames().getFirst(), d.w(), d.h());
         } catch (Exception e) {
            return null;
         }
      });
   }

   /** Opens the file window, copies the picture into the folder and hands its name to chosen. */
   static void add(Consumer<String> chosen) {
      FilePicker.picture(path -> POOL.execute(() -> {
         try {
            Path src = Path.of(path);
            String name = src.getFileName().toString();
            if (!picture(name)) {
               throw new IOException("only .png, .jpg and .gif work");
            }
            if (Files.size(src) > MAX_BYTES) {
               throw new IOException("file is over 60 MB");
            }
            Files.createDirectories(folder());
            Path to = folder().resolve(name);
            for (int i = 2; Files.exists(to) && Files.mismatch(src, to) != -1L; i++) {
               to = folder().resolve(i + "-" + name);
            }
            if (!Files.exists(to)) {
               Files.copy(src, to);
            }
            String stored = to.getFileName().toString();
            Minecraft.getInstance().execute(() -> {
               listedAt = 0L;
               chosen.accept(stored);
               Chat.mod("§aPicture added: " + stored);
            });
         } catch (Exception e) {
            Minecraft.getInstance().execute(() -> Chat.mod("§cCouldn't add that picture: " + e.getMessage()));
         }
      }), () -> Chat.mod("§cCouldn't open the file window. Use \"Open folder\" and drop the picture in."));
   }

   static void openFolder() {
      try {
         Files.createDirectories(folder());
         com.mojang.blaze3d.Blaze3D.openPath(folder());
      } catch (Exception e) {
         Chat.mod("§cThe folder is " + folder());
      }
   }
}
