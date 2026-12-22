package com.fluffyaddons.features.fun;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.ByteChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** The Discord app's local connection (named pipe on Windows, socket elsewhere). Blocking: use it off the game thread. */
final class DiscordIpc implements Closeable {
   private static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2, PING = 3, PONG = 4;
   private static final String[] SUBFOLDERS = {"", "app/com.discordapp.Discord", "snap.discord"};
   private static final int ANSWER_SECONDS = 8;
   private final ByteChannel channel;

   private DiscordIpc(ByteChannel channel) {
      this.channel = channel;
   }

   /** Why there is no connection, short enough for the settings screen. */
   static final class Problem extends IOException {
      Problem(String shown, Throwable cause) {
         super(shown, cause);
      }
   }

   /** Connects to a running Discord, or throws. Another program can hold one of the ten places, so each is tried. */
   static DiscordIpc open(String clientId) throws IOException {
      IOException last = null;
      for (int i = 0; i < 10; i++) {
         int place = i;
         CompletableFuture<DiscordIpc> answer = new CompletableFuture<>();
         // A read can't be cancelled, so a place that never answers keeps its own thread instead of ours.
         Thread t = new Thread(() -> {
            try {
               DiscordIpc ipc = greet(place, clientId);
               if (!answer.complete(ipc) && ipc != null) ipc.close();
            } catch (Throwable e) {
               answer.completeExceptionally(e);
            }
         }, "Fluffy-Addons Discord connect");
         t.setDaemon(true);
         t.start();
         try {
            DiscordIpc ipc = answer.get(ANSWER_SECONDS, TimeUnit.SECONDS);
            if (ipc != null) return ipc;
         } catch (TimeoutException e) {
            // It can have connected in this very moment.
            if (!answer.cancel(false) && !answer.isCompletedExceptionally()) return answer.join();
            last = new Problem("Discord doesn't answer", e);
         } catch (ExecutionException e) {
            last = e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
         } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
         }
      }
      throw last != null ? last : new Problem("Discord app not found", null);
   }

   /** Connects to one place and says hello; null if nothing is there. */
   private static DiscordIpc greet(int place, String clientId) throws IOException {
      ByteChannel channel = connect(place);
      if (channel == null) return null;
      DiscordIpc ipc = new DiscordIpc(channel);
      try {
         JsonObject hello = new JsonObject();
         hello.addProperty("v", 1);
         hello.addProperty("client_id", clientId);
         ipc.send(HANDSHAKE, hello.toString());
         JsonObject ready = ipc.reply();
         if (failed(ready)) throw new Problem("Discord refused: " + message(ready), null);
         return ipc;
      } catch (Throwable t) {
         ipc.close();
         throw t;
      }
   }

   private static ByteChannel connect(int place) throws IOException {
      String name = "discord-ipc-" + place;
      if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
         String pipe = "\\\\.\\pipe\\" + name;
         try {
            return new RandomAccessFile(pipe, "rw").getChannel();
         } catch (IOException e) {
            // Windows words this in the player's language, so ask for the list of pipes instead of reading the text.
            String[] pipes = new File("\\\\.\\pipe\\").list();
            if (pipes == null || !Arrays.asList(pipes).contains(name)) return null;
            throw new Problem("Windows blocks it (Discord run as admin?)", e);
         }
      }
      Set<String> folders = new LinkedHashSet<>();
      for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
         String v = System.getenv(env);
         if (v != null && !v.isBlank()) folders.add(v);
      }
      folders.add("/tmp");
      for (String folder : folders) {
         for (String sub : SUBFOLDERS) {
            Path p = Path.of(folder, sub, name);
            if (!Files.exists(p)) continue;
            SocketChannel c = SocketChannel.open(StandardProtocolFamily.UNIX);
            try {
               c.connect(UnixDomainSocketAddress.of(p));
               return c;
            } catch (IOException e) {
               c.close();
            }
         }
      }
      return null;
   }

   /** Shows this activity, or nothing when it is null. Returns Discord's complaint, or null when it was accepted. */
   String activity(JsonObject activity) throws IOException {
      JsonObject args = new JsonObject();
      args.addProperty("pid", ProcessHandle.current().pid());
      if (activity != null) args.add("activity", activity);
      JsonObject o = new JsonObject();
      o.addProperty("cmd", "SET_ACTIVITY");
      o.add("args", args);
      o.addProperty("nonce", UUID.randomUUID().toString());
      this.send(FRAME, o.toString());
      JsonObject answer = this.reply();
      return failed(answer) ? message(answer) : null;
   }

   private static String message(JsonObject o) {
      JsonObject from = o.has("data") && o.get("data").isJsonObject() ? o.getAsJsonObject("data") : o;
      return from.has("message") && from.get("message").isJsonPrimitive() ? from.get("message").getAsString() : from.toString();
   }

   private static boolean failed(JsonObject o) {
      return o.has("evt") && !o.get("evt").isJsonNull() && "ERROR".equals(o.get("evt").getAsString());
   }

   private void send(int op, String json) throws IOException {
      byte[] body = json.getBytes(StandardCharsets.UTF_8);
      ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN).putInt(op).putInt(body.length).put(body).flip();
      while (b.hasRemaining()) this.channel.write(b);
   }

   private JsonObject reply() throws IOException {
      while (true) {
         ByteBuffer head = this.read(8).order(ByteOrder.LITTLE_ENDIAN);
         int op = head.getInt(), length = head.getInt();
         if (length < 0 || length > 1 << 20) throw new IOException("bad frame");
         String body = StandardCharsets.UTF_8.decode(this.read(length)).toString();
         if (op == PING) this.send(PONG, body);
         else {
            try {
               JsonObject o = JsonParser.parseString(body).getAsJsonObject();
               if (op == CLOSE) throw new Problem("Discord refused: " + message(o), null);
               return o;
            } catch (RuntimeException e) {
               throw new IOException("bad answer", e);
            }
         }
      }
   }

   private ByteBuffer read(int n) throws IOException {
      ByteBuffer b = ByteBuffer.allocate(n);
      while (b.hasRemaining()) {
         if (this.channel.read(b) < 0) throw new Problem("Discord hung up", null);
      }
      return b.flip();
   }

   @Override
   public void close() {
      try {
         this.channel.close();
      } catch (IOException ignored) {
      }
   }
}
