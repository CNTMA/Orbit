package com.orbitdlc.client.module.world;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.OrbitDLC;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;

/**
 * Macros: a chat message or command that is sent when a key is pressed.
 * <pre>
 *   .macros &lt;command or message&gt; &lt;key&gt;     e.g. .macros /spawn r
 *   .macros remove &lt;key&gt;
 *   .macros list
 * </pre>
 * Text that starts with "/" is sent as a command, anything else as a chat message
 * (so a macro can also run another client command, e.g. ".bind list").
 * Macros are saved to config/orbitdlc-macros.json.
 */
public final class Macros {
    public static final Macros INSTANCE = new Macros();

    private static final class Macro {
        final String keyName;
        final int code;
        final String command;
        boolean wasDown;

        Macro(String keyName, int code, String command) {
            this.keyName = keyName;
            this.code = code;
            this.command = command;
        }
    }

    /** Key code -> macro (one macro per key). */
    private final Map<Integer, Macro> macros = new LinkedHashMap<>();
    private boolean loaded;

    private Macros() {
    }

    // ------------------------------------------------------------------ key presses

    /** Called every client tick from the Minecraft.tick mixin. */
    public void tick(Minecraft mc) {
        ensureLoaded();
        if (macros.isEmpty()) {
            return;
        }
        // Only react while playing: no screen open, not typing in chat.
        boolean canRun = mc.player != null && mc.mouseHandler.isMouseGrabbed();
        for (Macro macro : macros.values()) {
            boolean down = InputConstants.isKeyDown(macro.code);
            if (down && !macro.wasDown && canRun) {
                run(mc, macro.command);
            }
            macro.wasDown = down;
        }
    }

    private static void run(Minecraft mc, String text) {
        ClientPacketListener connection = mc.getConnection();
        if (connection == null) {
            return;
        }
        if (text.startsWith("/")) {
            if (text.length() > 1) {
                connection.sendCommand(text.substring(1));
            }
        } else {
            connection.sendChat(text);
        }
    }

    // ------------------------------------------------------------------ chat command

    /** Called from the sendChat mixin. Returns true if the message was a .macros command (do not send it). */
    public boolean handleChat(String message) {
        if (message == null) {
            return false;
        }
        String text = message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.equals(".macros") && !lower.startsWith(".macros ")) {
            return false;
        }
        ensureLoaded();

        String[] args = text.split("\\s+");
        if (args.length < 2) {
            usage();
            return true;
        }
        String first = args[1].toLowerCase(Locale.ROOT);
        if (first.equals("list") && args.length == 2) {
            list();
        } else if (first.equals("remove")) {
            remove(args);
        } else {
            add(args);
        }
        return true;
    }

    private void add(String[] args) {
        if (args.length < 3) {
            usage();
            return;
        }
        String command = String.join(" ", Arrays.copyOfRange(args, 1, args.length - 1));
        String keyToken = args[args.length - 1];
        String keyName = ModuleBinds.normalizeKey(keyToken);
        Integer code = ModuleBinds.parseKey(keyName);
        if (code == null) {
            reply("Неизвестная клавиша «" + keyToken + "». Примеры: r, g, f6, space, left_alt.");
            return;
        }
        Macro old = macros.put(code, new Macro(keyName, code, command));
        save();
        if (old == null) {
            reply("Макрос добавлен: " + keyName.toUpperCase(Locale.ROOT) + " → " + command);
        } else {
            reply("Макрос изменён: " + keyName.toUpperCase(Locale.ROOT) + " → " + command
                    + " (было: " + old.command + ")");
        }
    }

    private void remove(String[] args) {
        if (args.length != 3) {
            reply("Использование: .macros remove <клавиша>");
            return;
        }
        String keyName = ModuleBinds.normalizeKey(args[2]);
        Integer code = ModuleBinds.parseKey(keyName);
        if (code == null) {
            reply("Неизвестная клавиша «" + args[2] + "».");
            return;
        }
        if (macros.remove(code) == null) {
            reply("На клавише " + keyName.toUpperCase(Locale.ROOT) + " нет макроса.");
            return;
        }
        save();
        reply("Макрос удалён: " + keyName.toUpperCase(Locale.ROOT));
    }

    private void list() {
        if (macros.isEmpty()) {
            reply("Макросов пока нет. Пример: .macros /spawn r");
            return;
        }
        for (Macro macro : macros.values()) {
            reply(macro.keyName.toUpperCase(Locale.ROOT) + " → " + macro.command);
        }
    }

    private void usage() {
        reply("Использование: .macros <команда или сообщение> <клавиша> | .macros remove <клавиша> | .macros list");
    }

    // ------------------------------------------------------------------ save / load

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("orbitdlc-macros.json");
    }

    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path file = file();
        if (!Files.exists(file)) {
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                String keyName = ModuleBinds.normalizeKey(entry.getKey());
                Integer code = ModuleBinds.parseKey(keyName);
                if (code != null) {
                    macros.put(code, new Macro(keyName, code, entry.getValue().getAsString()));
                }
            }
        } catch (IOException | RuntimeException error) {
            OrbitDLC.LOGGER.warn("Could not load macros", error);
        }
    }

    private void save() {
        JsonObject root = new JsonObject();
        for (Macro macro : macros.values()) {
            root.addProperty(macro.keyName, macro.command);
        }
        try {
            Path file = file();
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
        } catch (IOException error) {
            OrbitDLC.LOGGER.warn("Could not save macros", error);
        }
    }

    private static void reply(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("[Macros] " + text));
        }
    }
}
