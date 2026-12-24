package com.fluffyaddons.features.fun;

import com.fluffyaddons.FluffyAddons;
import com.fluffyaddons.core.Category;
import com.fluffyaddons.core.Feature;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.JsonConfig;
import com.fluffyaddons.core.opts.OptsScreen;
import com.fluffyaddons.core.util.Chat;
import com.fluffyaddons.core.util.FilePicker;
import com.fluffyaddons.core.util.Skyblock;
import com.fluffyaddons.features.cape.CapeLoader;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Display;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/**
 * A picture or GIF in place of the big map in the SkyBlock Hub: the mod's own art until you choose yours. The map is a text display drawn with the server
 * pack's "hypixel_skyblock:map" font; finding it and its size come from NoammAddons' Hub Map (CC0-1.0).
 */
public final class HubMapPicture extends Feature {
   public static final HubMapPicture INSTANCE = new HubMapPicture();
   private static final FontDescription MAP_FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("hypixel_skyblock", "map"));
   private static final int LINE_HEIGHT = 10, GLYPH_ASCENT = 208, GLYPH_HEIGHT = 210;
   /** A GIF keeps every frame in video memory, so it is kept smaller than a still picture. */
   private static final int MAX_SIDE = 1024, MAX_GIF_SIDE = 384, MAX_FRAMES = 60, MAX_BYTES = 40 * 1024 * 1024;

   private static final String DEFAULT_PICTURE = "/assets/fluffyaddons/textures/fun/hub_map_default.jpg";

   private RenderType[] frames = new RenderType[0];
   private Identifier[] ids = new Identifier[0];
   private int[] ends = new int[0];
   private float aspect = 1F;
   /** The saved file that is loaded, loading or failed to load; "" = the default picture, null = none. */
   private String loaded;
   private volatile boolean loading;
   private String linkBefore = "";

   private HubMapPicture() {
      super("hubmappicture", "Hub Map Picture", "Puts a picture or GIF on the big map in the SkyBlock Hub: Fluffy-Addons art, or your own. Only you see it", Category.FUN, false);
   }

   @Override
   public String icon() {
      return "🖼";
   }

   @Override
   public int iconColor() {
      return 0xFF6BD6FF;
   }

   @Override
   public void init() {
      Cfg.get();
   }

   @Override
   protected void onToggle(boolean enabled) {
      if (!enabled) this.unload();
   }

   // ---------- drawing ----------

   private static FontDescription firstFont(FormattedCharSequence line) {
      FontDescription[] font = new FontDescription[1];
      line.accept((i, style, codePoint) -> {
         font[0] = style.getFont();
         return false;
      });
      return font[0];
   }

   /** Called for every text display before it is drawn. True = this was the map and the picture was drawn instead. */
   public boolean submit(TextDisplayEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, int light) {
      if (state.textRenderState == null || state.cachedInfo == null || !this.isEnabled()) return false;
      List<Display.TextDisplay.CachedLine> lines = state.cachedInfo.lines();
      int first = -1, last = -1;
      for (int i = 0; i < lines.size(); i++) {
         FontDescription font = firstFont(lines.get(i).contents());
         if (font == null) continue;
         if (first < 0) {
            if (!MAP_FONT.equals(font)) return false;
            first = i;
         }
         last = i;
      }
      if (first < 0 || !Skyblock.inSkyblock()) return false;
      this.ensureLoaded();
      if (this.frames.length == 0) return false;
      int width = state.cachedInfo.width();
      float lineWidth = lines.get(first).width();
      float x0 = switch (Display.TextDisplay.getAlign(state.textRenderState.flags())) {
         case LEFT -> 0F;
         case RIGHT -> width - lineWidth;
         case CENTER -> width / 2F - lineWidth / 2F;
      };
      float x1 = x0 + lineWidth;
      float y0 = first * LINE_HEIGHT + 7F - GLYPH_ASCENT;
      float y1 = last * LINE_HEIGHT + 7F - GLYPH_ASCENT + GLYPH_HEIGHT;
      float u0 = 0F, u1 = 1F, v0 = 0F, v1 = 1F;
      float ratio = this.aspect / ((x1 - x0) / (y1 - y0));
      switch (Cfg.get().fit) {
         case 1 -> {
         }
         case 2 -> {
            if (ratio > 1F) {
               float cut = (y1 - y0) * (1F - 1F / ratio) / 2F;
               y0 += cut;
               y1 -= cut;
            } else {
               float cut = (x1 - x0) * (1F - ratio) / 2F;
               x0 += cut;
               x1 -= cut;
            }
         }
         default -> {
            if (ratio > 1F) {
               u0 = (1F - 1F / ratio) / 2F;
               u1 = 1F - u0;
            } else {
               v0 = (1F - ratio) / 2F;
               v1 = 1F - v0;
            }
         }
      }
      // The same transform the game uses for the text itself.
      Matrix4f m = poseStack.last().pose();
      m.rotate((float) Math.PI, 0F, 1F, 0F);
      m.scale(-0.025F, -0.025F, -0.025F);
      m.translate(1F - width / 2F, -(lines.size() * LINE_HEIGHT - 1F), 0F);
      float ax = x0, bx = x1, ay = y0, by = y1, au = u0, bu = u1, av = v0, bv = v1;
      collector.submitCustomGeometry(poseStack, this.frame(), (pose, b) -> {
         b.addVertex(pose, ax, ay, 0.1F).setColor(-1).setUv(au, av).setLight(light);
         b.addVertex(pose, ax, by, 0.1F).setColor(-1).setUv(au, bv).setLight(light);
         b.addVertex(pose, bx, by, 0.1F).setColor(-1).setUv(bu, bv).setLight(light);
         b.addVertex(pose, bx, ay, 0.1F).setColor(-1).setUv(bu, av).setLight(light);
      });
      return true;
   }

   private RenderType frame() {
      if (this.frames.length == 1) return this.frames[0];
      long t = System.currentTimeMillis() % Math.max(1, this.ends[this.ends.length - 1]);
      for (int i = 0; i < this.ends.length; i++) {
         if (t < this.ends[i]) return this.frames[i];
      }
      return this.frames[0];
   }

   // ---------- loading ----------

   private void ensureLoaded() {
      String f = Cfg.get().file;
      if (f.equals(this.loaded) || this.loading) return;
      this.loaded = f;
      this.run(f.isEmpty() ? HubMapPicture::defaultPicture : () -> Files.readAllBytes(FeatureConfig.dir().resolve(f)), false);
   }

   private static byte[] defaultPicture() throws Exception {
      try (InputStream in = HubMapPicture.class.getResourceAsStream(DEFAULT_PICTURE)) {
         return in.readAllBytes();
      }
   }

   private interface Source {
      byte[] read() throws Exception;
   }

   /** Reads and decodes off the game thread. save: keep it in the config folder as the new picture. */
   private void run(Source source, boolean save) {
      if (this.loading) return;
      this.loading = true;
      Thread t = new Thread(() -> {
         try {
            byte[] data = source.read();
            boolean gif = data.length > 3 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F';
            CapeLoader.Decoded d = CapeLoader.decode(data, gif ? MAX_GIF_SIDE : MAX_SIDE, MAX_FRAMES);
            String name = null;
            if (save) {
               name = "hub-map-" + System.currentTimeMillis() + (gif ? ".gif" : ".img");
               Files.createDirectories(FeatureConfig.dir());
               Files.write(FeatureConfig.dir().resolve(name), data);
            }
            String saved = name;
            Minecraft.getInstance().execute(() -> {
               this.loading = false;
               if (saved != null) {
                  Cfg c = Cfg.get();
                  String old = c.file;
                  c.file = saved;
                  c.save();
                  delete(old);
                  this.loaded = saved;
                  Chat.mod("§aHub map picture set.");
               }
               // Turned off meanwhile: it loads again when it's needed.
               if (this.isEnabled()) this.upload(d);
               else this.loaded = null;
            });
         } catch (Throwable e) {
            LoggerFactory.getLogger("fluffyaddons").warn("Hub map picture failed", e);
            String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            Minecraft.getInstance().execute(() -> {
               this.loading = false;
               Chat.mod("§cCouldn't use that hub map picture: " + why);
            });
         }
      }, "Fluffy-Addons hub map picture");
      t.setDaemon(true);
      t.start();
   }

   private static void delete(String file) {
      if (!file.startsWith("hub-map-")) return;
      try {
         Files.deleteIfExists(FeatureConfig.dir().resolve(file));
      } catch (Exception ignored) {
      }
   }

   private void upload(CapeLoader.Decoded d) {
      this.release();
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      String tag = Long.toHexString(System.nanoTime());
      int n = d.frames().size();
      Identifier[] newIds = new Identifier[n];
      RenderType[] types = new RenderType[n];
      int[] newEnds = new int[n];
      int total = 0;
      for (int i = 0; i < n; i++) {
         DynamicTexture tex = new DynamicTexture(() -> "fluffyaddons hub map", d.w(), d.h(), false);
         NativeImage img = tex.getPixels();
         int[] px = d.frames().get(i);
         for (int y = 0; y < d.h(); y++) {
            for (int x = 0; x < d.w(); x++) {
               int c = px[y * d.w() + x];
               img.setPixelABGR(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | (c >> 16) & 0xFF);
            }
         }
         tex.upload();
         newIds[i] = FluffyAddons.id("hub_map/" + tag + "/" + i);
         tm.register(newIds[i], tex);
         types[i] = RenderTypes.textPolygonOffset(newIds[i]);
         total += Math.max(20, d.delays().get(i));
         newEnds[i] = total;
      }
      this.aspect = (float) d.w() / d.h();
      this.ends = newEnds;
      this.ids = newIds;
      this.frames = types;
   }

   private void release() {
      TextureManager tm = Minecraft.getInstance().getTextureManager();
      for (Identifier id : this.ids) tm.release(id);
      this.ids = new Identifier[0];
      this.frames = new RenderType[0];
   }

   private void unload() {
      this.release();
      this.loaded = null;
   }

   private void pick(String path) {
      this.run(() -> {
         Path p = Path.of(path);
         if (Files.size(p) > MAX_BYTES) throw new Exception("file is over 40 MB");
         return Files.readAllBytes(p);
      }, true);
   }

   private void remove() {
      Cfg c = Cfg.get();
      delete(c.file);
      c.file = "";
      c.link = "";
      this.linkBefore = "";
      c.save();
      this.unload();
   }

   private String status() {
      return this.loading ? "Loading..." : Cfg.get().file.isEmpty() ? "Choose file" : "Picture set";
   }

   @Override
   public Screen createSettingsScreen(Screen parent) {
      Cfg c = Cfg.get();
      this.linkBefore = c.link;
      return new OptsScreen(parent, this, s -> s
         .button("Picture or GIF", this::status, () -> FilePicker.picture(this::pick, () -> Chat.mod("§cCouldn't open the file picker. Paste a link to the picture instead.")))
         .text("Or a link", "https://...", 500, () -> c.link, v -> c.link = v)
         .dropdown("How it fits", () -> new String[]{"Fill (crop)", "Stretch", "Fit"}, () -> c.fit, v -> c.fit = v)
         .button("Back to the default picture", "Reset", this::remove)
         .onSave(() -> {
            c.link = c.link.trim();
            c.save();
            String link = c.link;
            if (!link.isEmpty() && !link.equals(this.linkBefore)) this.run(() -> CapeLoader.download(link), true);
            this.linkBefore = link;
         })
         .onReset(() -> c.fit = 0));
   }

   public static final class Cfg {
      private static Cfg instance;
      public String file = "";
      public String link = "";
      public int fit;

      static Cfg get() {
         if (instance == null) {
            instance = JsonConfig.load("hubmappicture", Cfg.class, Cfg::new);
            if (instance.file == null) instance.file = "";
            if (instance.link == null) instance.link = "";
         }
         return instance;
      }

      void save() {
         JsonConfig.save("hubmappicture", this);
      }
   }
}
