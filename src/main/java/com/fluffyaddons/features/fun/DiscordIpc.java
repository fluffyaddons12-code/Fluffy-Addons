package com.fluffyaddons.features.fun;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Closeable;
import java.io.EOFException;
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
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** The Discord app's local connection (named pipe on Windows, socket elsewhere). Blocking: use it off the game thread. */
final class DiscordIpc implements Closeable {
   private static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2, PING = 3, PONG = 4;
   private static final String[] SUBFOLDERS = {"", "app/com.discordapp.Discord", "snap.discord"};
   private final ByteChannel channel;

   private DiscordIpc(ByteChannel channel) {
      this.channel = channel;
   }

   /** Connects to a running Discord, or throws. */
   static DiscordIpc open(String clientId) throws IOException {
      DiscordIpc ipc = new DiscordIpc(connect());
      try {
         JsonObject hello = new JsonObject();
         hello.addProperty("v", 1);
         hello.addProperty("client_id", clientId);
         ipc.send(HANDSHAKE, hello.toString());
         JsonObject ready = ipc.reply();
         if (failed(ready)) throw new IOException("Discord refused the connection: " + ready);
         return ipc;
      } catch (Throwable t) {
         ipc.close();
         throw t;
      }
   }

   private static ByteChannel connect() throws IOException {
      boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
      Set<String> folders = new LinkedHashSet<>();
      if (!windows) {
         for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
            String v = System.getenv(env);
            if (v != null && !v.isBlank()) folders.add(v);
         }
         folders.add("/tmp");
      }
      for (int i = 0; i < 10; i++) {
         if (windows) {
            try {
               return new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw").getChannel();
            } catch (IOException ignored) {
            }
            continue;
         }
         for (String folder : folders) {
            for (String sub : SUBFOLDERS) {
               Path p = Path.of(folder, sub, "discord-ipc-" + i);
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
      }
      throw new IOException("Discord isn't running");
   }

   /** Shows this activity, or nothing when it is null. False = Discord didn't accept it. */
   boolean activity(JsonObject activity) throws IOException {
      JsonObject args = new JsonObject();
      args.addProperty("pid", ProcessHandle.current().pid());
      if (activity != null) args.add("activity", activity);
      JsonObject o = new JsonObject();
      o.addProperty("cmd", "SET_ACTIVITY");
      o.add("args", args);
      o.addProperty("nonce", UUID.randomUUID().toString());
      this.send(FRAME, o.toString());
      return !failed(this.reply());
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
         else if (op == CLOSE) throw new IOException("Discord closed the connection: " + body);
         else {
            try {
               return JsonParser.parseString(body).getAsJsonObject();
            } catch (RuntimeException e) {
               throw new IOException("bad answer", e);
            }
         }
      }
   }

   private ByteBuffer read(int n) throws IOException {
      ByteBuffer b = ByteBuffer.allocate(n);
      while (b.hasRemaining()) {
         if (this.channel.read(b) < 0) throw new EOFException("Discord closed the connection");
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
