package dev.orbitvisual.discord;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class DiscordPresence implements AutoCloseable {
    @FunctionalInterface
    interface Connector { DiscordPipe open() throws IOException; }

    private static final int HANDSHAKE = 0, FRAME = 1, CLOSE = 2, PING = 3, PONG = 4;
    private static final int MAX_PAYLOAD = 64 * 1024;
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(12);
    private final long started = Instant.now().getEpochSecond();
    private final Connector connector;
    private final byte[] chunk = new byte[4096];
    private final ByteBuffer incoming = ByteBuffer.allocate(MAX_PAYLOAD + 8 + chunk.length).order(ByteOrder.LITTLE_ENDIAN);
    private final java.util.concurrent.ScheduledExecutorService worker =
            Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("OrbitVisual Discord RPC").factory());
    private record Activity(String details, String state) {}
    private volatile Activity desired = new Activity("", "");
    private volatile String status = "Ожидание Discord";
    // The client thread manages the schedule. Only the worker touches the pipe and protocol state.
    private String application = "";
    private ScheduledFuture<?> task;
    private DiscordPipe pipe;
    private boolean ready;
    private Activity sent;
    private String pendingNonce;
    private long retryAt, deadline, nextUpdate;

    public DiscordPresence() { this(DiscordPipe::connect); }
    DiscordPresence(Connector connector) { this.connector = connector; }

    public void update(String id, String details) {
        update(id, details, "Minecraft 26.3");
    }

    public void update(String id, String details, String state) {
        if (!details.equals(desired.details) || !state.equals(desired.state)) desired = new Activity(details, state);
        if (application.equals(id) || worker.isShutdown()) return;
        application = id;
        if (task != null) task.cancel(false);
        worker.execute(() -> {
            disconnect(true);
            retryAt = 0;
            status = "Ожидание Discord";
        });
        if (!id.isEmpty()) task = worker.scheduleWithFixedDelay(() -> poll(id), 0, 400, TimeUnit.MILLISECONDS);
    }

    public String status() { return status; }

    private void poll(String id) {
        long now = System.nanoTime();
        try {
            if (pipe == null) {
                if (retryAt != 0 && now - retryAt < 0) return;
                pipe = connector.open();
                var handshake = new JsonObject();
                handshake.addProperty("v", 1);
                handshake.addProperty("client_id", id);
                write(HANDSHAKE, handshake);
                status = "Подключение к Discord";
                deadline = now + TIMEOUT;
            }
            readFrames();
            if ((!ready || pendingNonce != null) && now - deadline >= 0) throw new IOException("Discord timed out");
            Activity current = desired;
            if (ready && pendingNonce == null && !current.equals(sent) && (sent == null || now - nextUpdate >= 0)) {
                pendingNonce = activity(current);
                sent = current;
                deadline = now + TIMEOUT;
                nextUpdate = now + TimeUnit.SECONDS.toNanos(5);
            }
        } catch (IOException | RuntimeException e) {
            status = e instanceof Rejected ? "Discord отклонил запрос" : "Ожидание Discord";
            disconnect(false);
            retryAt = now + TIMEOUT;
        }
    }

    private void readFrames() throws IOException {
        for (int batch = 0; batch < 16; batch++) {
            int count = pipe.read(chunk);
            if (count < 0) throw new IOException("Discord disconnected");
            if (count == 0) return;
            incoming.put(chunk, 0, count).flip();
            while (incoming.remaining() >= 8) {
                incoming.mark();
                int op = incoming.getInt();
                int size = incoming.getInt();
                if (size < 0 || size > MAX_PAYLOAD) throw new IOException("Invalid Discord frame size");
                if (incoming.remaining() < size) {
                    incoming.reset();
                    break;
                }
                byte[] payload = new byte[size];
                incoming.get(payload);
                if (op == CLOSE) throw new Rejected();
                var message = JsonParser.parseString(new String(payload, StandardCharsets.UTF_8));
                if (!message.isJsonObject()) throw new JsonParseException("Invalid Discord message");
                var json = message.getAsJsonObject();
                if (op == PING) write(PONG, json);
                if (op != FRAME) continue;
                String event = string(json, "evt");
                if ("ERROR".equals(event)) throw new Rejected();
                if ("READY".equals(event) && "DISPATCH".equals(string(json, "cmd"))) ready = true;
                if (pendingNonce != null && pendingNonce.equals(string(json, "nonce"))
                        && "SET_ACTIVITY".equals(string(json, "cmd"))) {
                    pendingNonce = null;
                    status = "Активность опубликована";
                }
            }
            incoming.compact();
        }
    }

    private static String string(JsonObject json, String key) {
        var value = json.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private String activity(Activity text) throws IOException {
        var args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        if (text == null) {
            args.add("activity", JsonNull.INSTANCE);
        } else {
            var activity = new JsonObject();
            activity.addProperty("details", text.details);
            activity.addProperty("state", text.state);
            var time = new JsonObject();
            time.addProperty("start", started);
            activity.add("timestamps", time);
            var assets = new JsonObject();
            assets.addProperty("large_image", "black_hole");
            assets.addProperty("large_text", "OrbitVisual");
            activity.add("assets", assets);
            args.add("activity", activity);
        }
        String nonce = UUID.randomUUID().toString();
        var command = new JsonObject();
        command.addProperty("cmd", "SET_ACTIVITY");
        command.addProperty("nonce", nonce);
        command.add("args", args);
        write(FRAME, command);
        return nonce;
    }

    private void write(int op, JsonObject message) throws IOException {
        byte[] json = message.toString().getBytes(StandardCharsets.UTF_8);
        pipe.write(ByteBuffer.allocate(8 + json.length).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(op).putInt(json.length).put(json).array());
    }

    private void disconnect(boolean clear) {
        if (pipe != null) {
            try {
                if (clear && ready) activity(null);
            } catch (IOException ignored) {
            } finally {
                try { pipe.close(); } catch (IOException ignored) { }
            }
        }
        pipe = null;
        ready = false;
        sent = null;
        pendingNonce = null;
        incoming.clear();
    }

    @Override public void close() {
        if (worker.isShutdown()) return;
        if (task != null) task.cancel(false);
        if (!application.isEmpty()) worker.execute(() -> disconnect(true));
        worker.shutdown();
        try { worker.awaitTermination(500, TimeUnit.MILLISECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private static final class Rejected extends IOException {}
}
