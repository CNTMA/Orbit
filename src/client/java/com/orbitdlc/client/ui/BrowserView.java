package com.orbitdlc.client.ui;

import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.orbitdlc.OrbitDLC;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * A real browser inside the GUI. It starts a Chromium-based browser (Chromium, Chrome, Brave, Edge,
 * Yandex...) that is already installed, without a window, and talks to it with the Chrome DevTools
 * Protocol over a local WebSocket: the browser sends screenshots of the page, we draw them as a
 * texture and send back mouse and keyboard input. Nothing is bundled into the mod.
 *
 * The browser path can be set in config/orbitdlc-browser.txt (one line).
 */
final class BrowserView {
    static final BrowserView INSTANCE = new BrowserView();

    private static final int SCALE = 2; // page pixels per GUI unit
    private static final String HOME = "https://duckduckgo.com/";
    private static final Identifier TEXTURE = OrbitDLC.id("browser_frame");
    private static final String[] NAMES = {"chromium", "chromium-browser", "google-chrome-stable", "google-chrome",
            "chrome", "brave", "brave-browser", "yandex-browser", "yandex-browser-beta", "microsoft-edge-stable",
            "microsoft-edge", "msedge", "vivaldi", "opera"};
    private static final String[][] WINDOWS = {
            {"ProgramFiles", "Google\\Chrome\\Application\\chrome.exe"},
            {"ProgramFiles(x86)", "Google\\Chrome\\Application\\chrome.exe"},
            {"LOCALAPPDATA", "Google\\Chrome\\Application\\chrome.exe"},
            {"ProgramFiles(x86)", "Microsoft\\Edge\\Application\\msedge.exe"},
            {"ProgramFiles", "Microsoft\\Edge\\Application\\msedge.exe"},
            {"LOCALAPPDATA", "Yandex\\YandexBrowser\\Application\\browser.exe"},
            {"ProgramFiles", "BraveSoftware\\Brave-Browser\\Application\\brave.exe"}};

    private final HttpClient http = HttpClient.newHttpClient();
    private final ExecutorService sender = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "OrbitDLC browser");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicInteger ids = new AtomicInteger();
    private final StringBuilder incoming = new StringBuilder();

    private volatile WebSocket socket;
    private volatile boolean connected;
    private volatile boolean visible;
    private volatile byte[] frame;
    private volatile String status = "Starting browser…";
    private volatile String pageUrl = "";
    private boolean started;

    // render thread only
    private byte[] uploaded;
    private boolean hasTexture;
    private String shownUrl = "";
    private int viewX, viewY, viewW, viewH;
    private int pageW = 800, pageH = 500;
    private OrbitInput address;
    private double lastX = -1, lastY = -1;

    private BrowserView() {
    }

    // ------------------------------------------------------------------ lifecycle

    /** The browser starts the first time it is shown and then stays alive until the game closes. */
    void setVisible(boolean value) {
        visible = value;
        if (value && !started) {
            start();
        } else if (connected) {
            if (value) {
                startScreencast();
            } else {
                send("Page.stopScreencast", new JsonObject());
            }
        }
    }

    private synchronized void start() {
        started = true;
        Thread.ofVirtual().start(() -> {
            try {
                launch();
            } catch (Exception error) {
                started = false;
                status = "Browser failed: " + error.getMessage();
                OrbitDLC.LOGGER.warn("Browser could not start", error);
            }
        });
    }

    private void launch() throws Exception {
        String executable = findBrowser();
        if (executable == null) {
            throw new IOException("no Chromium-based browser found (install Chromium or Chrome, or put its path "
                    + "into config/orbitdlc-browser.txt)");
        }
        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        Path profile = Files.createDirectories(FabricLoader.getInstance().getConfigDir().resolve("orbitdlc-browser"));
        ProcessBuilder builder = new ProcessBuilder(executable, "--headless=new", "--remote-debugging-port=" + port,
                "--remote-allow-origins=*", "--user-data-dir=" + profile.toAbsolutePath(), "--no-first-run",
                "--no-default-browser-check", "--hide-scrollbars", "about:blank");
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process process = builder.start();
        Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));

        String endpoint = waitForPage(port);
        socket = http.newWebSocketBuilder().buildAsync(URI.create(endpoint), new Listener()).join();
        connected = true;
        send("Page.enable", new JsonObject());
        // headless Chrome announces itself and many sites refuse it; links with target=_blank would open a hidden tab
        send("Emulation.setUserAgentOverride", params("userAgent",
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"));
        send("Page.addScriptToEvaluateOnNewDocument", params("source",
                "window.open=function(u){if(u)location.href=u;return window;};"
                        + "document.addEventListener('click',function(e){var a=e.target.closest&&e.target.closest('a[target]');"
                        + "if(a)a.target='_self';},true);"));
        applyViewport();
        send("Page.navigate", params("url", HOME));
        if (visible) {
            startScreencast();
        }
        status = "";
    }

    private String waitForPage(int port) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/list")).build();
        for (int attempt = 0; attempt < 50; attempt++) {
            try {
                String body = http.send(request, HttpResponse.BodyHandlers.ofString()).body();
                JsonArray targets = JsonParser.parseString(body).getAsJsonArray();
                for (var element : targets) {
                    JsonObject target = element.getAsJsonObject();
                    if ("page".equals(target.get("type").getAsString()) && target.has("webSocketDebuggerUrl")) {
                        return target.get("webSocketDebuggerUrl").getAsString();
                    }
                }
            } catch (IOException | RuntimeException notReady) {
                // the browser is still starting
            }
            Thread.sleep(200);
        }
        throw new IOException("the browser did not answer");
    }

    private static String findBrowser() {
        try {
            Path override = FabricLoader.getInstance().getConfigDir().resolve("orbitdlc-browser.txt");
            if (Files.isRegularFile(override)) {
                String path = Files.readString(override, StandardCharsets.UTF_8).strip();
                if (!path.isEmpty()) {
                    return path;
                }
            }
        } catch (IOException ignored) {
            // fall back to searching
        }
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String path = System.getenv("PATH");
        if (path != null) {
            for (String directory : path.split(File.pathSeparator)) {
                for (String name : NAMES) {
                    try {
                        Path candidate = Path.of(directory, windows ? name + ".exe" : name);
                        if (Files.isExecutable(candidate)) {
                            return candidate.toString();
                        }
                    } catch (RuntimeException invalid) {
                        // bad PATH entry
                    }
                }
            }
        }
        if (windows) {
            for (String[] known : WINDOWS) {
                String base = System.getenv(known[0]);
                if (base != null && Files.isRegularFile(Path.of(base, known[1]))) {
                    return Path.of(base, known[1]).toString();
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ protocol

    private final class Listener implements WebSocket.Listener {
        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            incoming.append(data);
            if (last) {
                String message = incoming.toString();
                incoming.setLength(0);
                try {
                    handle(message);
                } catch (RuntimeException ignored) {
                    // a malformed event must not stop the stream
                }
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            OrbitDLC.LOGGER.warn("Browser socket error", error);
            connected = false;
            status = "Browser connection lost";
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int code, String reason) {
            OrbitDLC.LOGGER.warn("Browser socket closed: {} {}", code, reason);
            connected = false;
            status = "Browser closed";
            return null;
        }
    }

    private void handle(String message) {
        JsonObject root = JsonParser.parseString(message).getAsJsonObject();
        if (!root.has("method")) {
            if (root.has("error") || message.contains("errorText")) {
                OrbitDLC.LOGGER.warn("Browser command failed: {}", message);
            }
            return;
        }
        JsonObject params = root.has("params") ? root.getAsJsonObject("params") : new JsonObject();
        switch (root.get("method").getAsString()) {
            case "Page.screencastFrame" -> {
                send("Page.screencastFrameAck", params("sessionId", params.get("sessionId").getAsInt()));
                frame = Base64.getDecoder().decode(params.get("data").getAsString());
            }
            case "Page.frameNavigated" -> {
                JsonObject page = params.getAsJsonObject("frame");
                if (!page.has("parentId")) {
                    pageUrl = page.get("url").getAsString();
                }
            }
            default -> {
            }
        }
    }

    private void send(String method, JsonObject params) {
        WebSocket target = socket;
        if (target == null) {
            return;
        }
        JsonObject command = new JsonObject();
        command.addProperty("id", ids.incrementAndGet());
        command.addProperty("method", method);
        command.add("params", params);
        String text = command.toString();
        // one sender thread: the WebSocket does not allow two sends at the same time
        sender.execute(() -> {
            try {
                target.sendText(text, true).join();
            } catch (RuntimeException error) {
                connected = false;
                status = "Browser connection lost";
                OrbitDLC.LOGGER.warn("Browser send failed: {}", method, error);
            }
        });
    }

    private static JsonObject params(Object... pairs) {
        JsonObject object = new JsonObject();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object value = pairs[i + 1];
            if (value instanceof Number number) {
                object.addProperty(key, number);
            } else if (value instanceof Boolean flag) {
                object.addProperty(key, flag);
            } else {
                object.addProperty(key, String.valueOf(value));
            }
        }
        return object;
    }

    private void applyViewport() {
        send("Emulation.setDeviceMetricsOverride",
                params("width", pageW, "height", pageH, "deviceScaleFactor", 1, "mobile", false));
    }

    private void startScreencast() {
        send("Page.startScreencast", params("format", "png", "maxWidth", 3840, "maxHeight", 2160, "everyNthFrame", 1));
    }

    // ------------------------------------------------------------------ layout and drawing

    /** Creates the address bar and buttons in the body rectangle and remembers where the page goes. */
    void layout(Font font, int x, int y, int w, int h, Consumer<AbstractWidget> add) {
        int bar = 18;
        viewX = x;
        viewY = y + bar + 4;
        viewW = w;
        viewH = Math.max(20, h - bar - 4);
        int newW = Math.max(100, viewW * SCALE);
        int newH = Math.max(100, viewH * SCALE);
        if (newW != pageW || newH != pageH) {
            pageW = newW;
            pageH = newH;
            if (connected) {
                applyViewport();
            }
        }
        add.accept(new OrbitButton(Component.literal("<"), x, y, 18, bar, button -> script("history.back()")));
        add.accept(new OrbitButton(Component.literal(">"), x + 20, y, 18, bar, button -> script("history.forward()")));
        add.accept(new OrbitButton(Component.literal("R"), x + 40, y, 18, bar, button -> send("Page.reload", new JsonObject())));
        address = new OrbitInput(font, x + 62, y, w - 62, bar, "Search or enter address");
        address.setMaxLength(2048);
        address.setValue(shownUrl);
        add.accept(address);
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        RoundedRectRenderState.submit(graphics, viewX, viewY, viewW, viewH, 5, 0xFF0B0B0B);
        byte[] latest = frame;
        if (latest != null && latest != uploaded) {
            uploaded = latest;
            try {
                NativeImage image = NativeImage.read(latest);
                Minecraft.getInstance().getTextureManager().register(TEXTURE,
                        new DynamicTexture(() -> "OrbitDLC browser", image));
                hasTexture = true;
            } catch (IOException | RuntimeException error) {
                OrbitDLC.LOGGER.warn("Browser frame could not be shown", error);
            }
        }
        if (hasTexture) {
            graphics.blit(TEXTURE, viewX, viewY, viewX + viewW, viewY + viewH, 0f, 1f, 0f, 1f);
        } else {
            String text = status.isEmpty() ? "Loading…" : status;
            graphics.centeredText(Minecraft.getInstance().font, Component.literal(text),
                    viewX + viewW / 2, viewY + viewH / 2 - 4, OrbitTheme.foreground());
        }
        String current = pageUrl;
        if (address != null && !address.isFocused() && !current.equals(shownUrl)) {
            shownUrl = current;
            address.setValue(current);
        }
    }

    // ------------------------------------------------------------------ input

    boolean contains(double x, double y) {
        return x >= viewX && x < viewX + viewW && y >= viewY && y < viewY + viewH;
    }

    void blurAddress() {
        if (address != null) {
            address.setFocused(false);
        }
    }

    boolean addressHit(double x, double y) {
        return address != null && x >= address.getX() && x < address.getX() + address.getWidth()
                && y >= address.getY() && y < address.getY() + address.getHeight();
    }

    void focusAddress() {
        if (address != null) {
            address.setFocused(true);
        }
    }

    /** Keys and text go straight to the address field, not through the screen's focus system. */
    boolean addressKey(KeyEvent event) {
        return address != null && address.keyPressed(event);
    }

    boolean addressChar(CharacterEvent event) {
        return address != null && address.charTyped(event);
    }

    boolean addressFocused() {
        return address != null && address.isFocused();
    }

    void submitAddress() {
        if (address != null) {
            navigate(address.getValue());
            address.setFocused(false);
        }
    }

    boolean button(boolean pressed, double x, double y, int button) {
        if (!connected || (pressed && !contains(x, y))) {
            return false;
        }
        String name = button == 1 ? "right" : button == 2 ? "middle" : "left";
        send("Input.dispatchMouseEvent", params("type", pressed ? "mousePressed" : "mouseReleased",
                "x", (x - viewX) * SCALE, "y", (y - viewY) * SCALE, "button", name, "clickCount", 1));
        return true;
    }

    void move(double x, double y, boolean dragging) {
        if (!connected || (!dragging && !contains(x, y)) || (x == lastX && y == lastY)) {
            return;
        }
        lastX = x;
        lastY = y;
        send("Input.dispatchMouseEvent", params("type", "mouseMoved", "x", (x - viewX) * SCALE,
                "y", (y - viewY) * SCALE, "buttons", dragging ? 1 : 0));
    }

    boolean scroll(double x, double y, double vertical) {
        if (!connected || !contains(x, y)) {
            return false;
        }
        send("Input.dispatchMouseEvent", params("type", "mouseWheel", "x", (x - viewX) * SCALE,
                "y", (y - viewY) * SCALE, "deltaX", 0, "deltaY", -vertical * 100));
        return true;
    }

    /** Typed text (any layout): inserted as text. */
    boolean typed(String text) {
        if (!connected || text.isEmpty()) {
            return false;
        }
        send("Input.insertText", params("text", text));
        return true;
    }

    /** Special keys (Enter, arrows...) and Ctrl+V. Returns true if the key was handled. */
    boolean key(int key, boolean ctrl) {
        if (!connected) {
            return false;
        }
        if (ctrl && key == 86) { // V
            return typed(Minecraft.getInstance().keyboardHandler.getClipboard());
        }
        String name = switch (key) {
            case 257, 335 -> "Enter";
            case 259 -> "Backspace";
            case 258 -> "Tab";
            case 261 -> "Delete";
            case 262 -> "ArrowRight";
            case 263 -> "ArrowLeft";
            case 264 -> "ArrowDown";
            case 265 -> "ArrowUp";
            case 268 -> "Home";
            case 269 -> "End";
            case 266 -> "PageUp";
            case 267 -> "PageDown";
            default -> null;
        };
        if (name == null) {
            return false;
        }
        int code = switch (name) {
            case "Enter" -> 13;
            case "Backspace" -> 8;
            case "Tab" -> 9;
            case "Delete" -> 46;
            case "ArrowRight" -> 39;
            case "ArrowLeft" -> 37;
            case "ArrowDown" -> 40;
            case "ArrowUp" -> 38;
            case "Home" -> 36;
            case "End" -> 35;
            case "PageUp" -> 33;
            default -> 34;
        };
        JsonObject down = params("type", "keyDown", "key", name, "code", name,
                "windowsVirtualKeyCode", code, "nativeVirtualKeyCode", code);
        if (name.equals("Enter")) {
            down.addProperty("text", "\r");
        }
        send("Input.dispatchKeyEvent", down);
        send("Input.dispatchKeyEvent", params("type", "keyUp", "key", name, "code", name,
                "windowsVirtualKeyCode", code, "nativeVirtualKeyCode", code));
        return true;
    }

    // ------------------------------------------------------------------ navigation

    private void navigate(String input) {
        OrbitDLC.LOGGER.info("Browser navigate: {} (connected={})", normalize(input), connected);
        send("Page.navigate", params("url", normalize(input)));
    }

    private void script(String expression) {
        send("Runtime.evaluate", params("expression", expression));
    }

    static String normalize(String input) {
        String text = input.strip();
        if (text.isEmpty()) {
            return "about:blank";
        }
        if (text.matches("(?i)^[a-z][a-z0-9+.-]*://.*") || text.startsWith("about:")) {
            return text;
        }
        if (!text.contains(" ") && text.contains(".")) {
            return "https://" + text;
        }
        return "https://duckduckgo.com/?q=" + URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}