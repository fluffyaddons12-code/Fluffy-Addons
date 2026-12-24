package com.fluffyaddons.features.cape;

import com.fluffyaddons.core.Api;
import com.fluffyaddons.core.FeatureConfig;
import com.fluffyaddons.core.License;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * Capes picked from the player's computer. A copy is kept in config/fluffyaddons/capes/local/ and the cape's "link" is
 * "file:<hash>.<png|gif>". To let others see it, the copy is sent to the Fluffy server, which answers with a link.
 */
public final class CapeFiles {
   private static final String PREFIX = "file:";
   /** Only names we made ourselves are ever read, so a link can't point anywhere else on the disk. */
   private static final Pattern REF = Pattern.compile("file:[0-9a-f]{40}\\.(png|gif)");
   private static final int MAX_BYTES = 28 * 1024 * 1024;
   /** Biggest file the server takes. Still pictures are shrunk far below this; a bigger GIF is sent as a still. */
   private static final int MAX_SHARED = 5 * 1024 * 1024;

   private CapeFiles() {
   }

   public static boolean local(String url) {
      return url.startsWith(PREFIX);
   }

   /** Start of the links the server hands out for uploaded capes. */
   static String serverPrefix() {
      return Api.base() + "/v1/cape/file/";
   }

   private static Path path(String ref) throws IOException {
      if (!REF.matcher(ref).matches()) {
         throw new IOException("not a cape file");
      }
      return FeatureConfig.dir().resolve("capes").resolve("local").resolve(ref.substring(PREFIX.length()));
   }

   static byte[] read(String ref) throws IOException {
      Path f = path(ref);
      if (!Files.isRegularFile(f)) {
         throw new IOException("the picture was deleted, add it again");
      }
      return Files.readAllBytes(f);
   }

   /** Copies a picked picture into the cape folder and returns its "file:" link. Blocking. */
   static String add(Path picked) throws Exception {
      if (Files.size(picked) > MAX_BYTES) {
         throw new IOException("file is over 28 MB");
      }
      byte[] data = Files.readAllBytes(picked);
      boolean gif = data.length > 6 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F';
      if (gif) {
         // Kept as it is (re-saving would lose the animation); this only checks that it opens.
         CapeLoader.decode(data, 16, 1);
      } else {
         // A cape never shows more than 256 pixels, so keep a small copy.
         data = still(data);
      }
      String ref = PREFIX + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data)) + (gif ? ".gif" : ".png");
      Path to = path(ref);
      Files.createDirectories(to.getParent());
      Files.write(to, data);
      return ref;
   }

   /** The picture, or a GIF's first frame, as a small PNG. */
   private static byte[] still(byte[] data) throws Exception {
      CapeLoader.Decoded d = CapeLoader.decode(data, 256, 1);
      BufferedImage img = new BufferedImage(d.w(), d.h(), BufferedImage.TYPE_INT_ARGB);
      img.setRGB(0, 0, d.w(), d.h(), d.frames().get(0), 0, d.w());
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(img, "png", out);
      return out.toByteArray();
   }

   /** Whether only a still picture of this cape can be sent to others. */
   static boolean tooBigToAnimate(String ref) {
      try {
         return Files.size(path(ref)) > MAX_SHARED;
      } catch (IOException e) {
         return false;
      }
   }

   static void delete(String ref) {
      try {
         Files.deleteIfExists(path(ref));
      } catch (IOException ignored) {
      }
   }

   /** Sends the file to the server and returns the link others load it from. Blocking; the message says why not. */
   static String upload(String ref, UUID player) throws Exception {
      byte[] data = read(ref);
      if (data.length > MAX_SHARED) {
         // Only a GIF gets this big: others get its first frame, the player keeps the animation.
         data = still(data);
      }
      HttpRequest req = HttpRequest.newBuilder(Api.uri("/v1/cape/file")).timeout(Duration.ofSeconds(60))
         .header("Content-Type", "application/octet-stream")
         .header("X-Fluffy-Key", License.key().replaceAll("[^A-Z0-9-]", ""))
         .header("X-Fluffy-Uuid", player.toString())
         .POST(HttpRequest.BodyPublishers.ofByteArray(data)).build();
      HttpResponse<String> res = com.fluffyaddons.core.util.Http.CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
      JsonObject o;
      try {
         o = JsonParser.parseString(res.body()).getAsJsonObject();
      } catch (Exception e) {
         throw new IOException("the server answered HTTP " + res.statusCode());
      }
      if (res.statusCode() == 404 || res.statusCode() == 503) {
         throw new IOException("the server doesn't take uploads yet");
      }
      if (res.statusCode() != 200 || !o.has("path")) {
         throw new IOException(o.has("error") ? o.get("error").getAsString().replace('_', ' ') : "HTTP " + res.statusCode());
      }
      return Api.base() + o.get("path").getAsString();
   }
}
