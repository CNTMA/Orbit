package com.orbitdlc.client.module.world;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.ModuleManager;
import com.orbitdlc.client.module.PlannedModule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.module.ModuleManager;


/**
 * Key binds for modules, set from chat:
 * <pre>
 *   .bind add &lt;module&gt; &lt;key&gt;
 *   .bind remove &lt;module&gt;
 *   .bind list
 * </pre>
 * A bound key toggles the module (press = on, press again = off).
 * Binds are saved to config/orbitdlc-binds.json.
 */
public final class ModuleBinds {
    public static final ModuleBinds INSTANCE = new ModuleBinds();

    private static final Map<String, Integer> SPECIAL_KEYS = Map.ofEntries(
            Map.entry("space", 32),
            Map.entry("tab", 258),
            Map.entry("caps_lock", 280),
            Map.entry("left_shift", 340),
            Map.entry("lshift", 340),
            Map.entry("right_shift", 344),
            Map.entry("rshift", 344),
            Map.entry("left_control", 341),
            Map.entry("lctrl", 341),
            Map.entry("right_control", 345),
            Map.entry("rctrl", 345),
            Map.entry("left_alt", 342),
            Map.entry("lalt", 342),
            Map.entry("right_alt", 346),
            Map.entry("ralt", 346),
            Map.entry("insert", 260),
            Map.entry("delete", 261),
            Map.entry("right", 262),
            Map.entry("left", 263),
            Map.entry("down", 264),
            Map.entry("up", 265),
            Map.entry("page_up", 266),
            Map.entry("page_down", 267),
            Map.entry("home", 268),
            Map.entry("end", 269),
            Map.entry("grave", 96),
            Map.entry("minus", 45),
            Map.entry("equals", 61),
            Map.entry("comma", 44),
            Map.entry("period", 46),
            Map.entry("slash", 47),
            Map.entry("semicolon", 59),
            Map.entry("apostrophe", 39),
            Map.entry("backslash", 92),
            Map.entry("left_bracket", 91),
            Map.entry("right_bracket", 93));

    private static final class Bind {
        final Module module;
        final String keyName;
        final int code;
        boolean wasDown;

        Bind(Module module, String keyName, int code) {
            this.module = module;
            this.keyName = keyName;
            this.code = code;
        }
    }

    /** Module id -> bind. */
    private final Map<String, Bind> binds = new LinkedHashMap<>();
    private boolean loaded;

    private ModuleBinds() {
    }

    // ------------------------------------------------------------------ key presses

    /** Called every client tick from the Minecraft.tick mixin. */
    public void tick(Minecraft mc) {
        ensureLoaded();
        if (binds.isEmpty()) {
            return;
        }
        // Only react while playing: no screen open, not typing in chat.
        boolean canToggle = mc.player != null && mc.mouseHandler.isMouseGrabbed();
        for (Bind bind : binds.values()) {
            boolean down = InputConstants.isKeyDown(bind.code);
            if (down && !bind.wasDown && canToggle) {
                bind.module.setEnabled(!bind.module.isEnabled());
            }
            bind.wasDown = down;
        }
    }

    // ------------------------------------------------------------------ chat command

    /** Called from the sendChat mixin. Returns true if the message was a .bind command (do not send it). */
    public boolean handleChat(String message) {
        if (message == null) {
            return false;
        }
        String text = message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.equals(".bind") && !lower.startsWith(".bind ")) {
            return false;
        }
        ModuleManager manager = ModuleManager.current();
        if (manager == null) {
            reply("Список модулей ещё не готов, попробуйте позже.");
            return true;
        }
        ensureLoaded();

        String[] args = text.split("\\s+");
        if (args.length < 2) {
            usage();
            return true;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "add" -> add(manager, args);
            case "remove" -> remove(manager, args);
            case "list" -> list();
            default -> usage();
        }
        return true;
    }

    private void add(ModuleManager manager, String[] args) {
        if (args.length < 4) {
            reply("Использование: .bind add <модуль> <клавиша>");
            return;
        }
        String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length - 1));
        String keyToken = args[args.length - 1];

        Module module = findModule(manager, name);
        if (module == null) {
            moduleNotFound(manager, name);
            return;
        }
        String keyName = normalizeKey(keyToken);
        Integer code = parseKey(keyName);
        if (code == null) {
            reply("Неизвестная клавиша «" + keyToken + "». Примеры: r, g, f6, space, left_shift, left_alt.");
            return;
        }
        for (Bind other : binds.values()) {
            if (other.code == code && other.module != module) {
                reply("Клавиша " + keyName.toUpperCase(Locale.ROOT) + " уже занята модулем " + other.module.id()
                        + ". Сначала: .bind remove " + other.module.id());
                return;
            }
        }
        Bind old = binds.put(module.id(), new Bind(module, keyName, code));
        save();
        if (old == null) {
            reply("Бинд добавлен: " + module.id() + " → " + keyName.toUpperCase(Locale.ROOT));
        } else {
            reply("Бинд изменён: " + module.id() + " " + old.keyName.toUpperCase(Locale.ROOT)
                    + " → " + keyName.toUpperCase(Locale.ROOT));
        }
    }

    private void remove(ModuleManager manager, String[] args) {
        if (args.length < 3) {
            reply("Использование: .bind remove <модуль>");
            return;
        }
        String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        Module module = findModule(manager, name);
        if (module == null) {
            moduleNotFound(manager, name);
            return;
        }
        if (binds.remove(module.id()) == null) {
            reply("У модуля " + module.id() + " нет бинда.");
            return;
        }
        save();
        reply("Бинд удалён: " + module.id());
    }

    private void list() {
        if (binds.isEmpty()) {
            reply("Биндов пока нет. Пример: .bind add freecam r");
            return;
        }
        for (Bind bind : binds.values()) {
            reply(bind.module.id() + " → " + bind.keyName.toUpperCase(Locale.ROOT));
        }
    }

    private void usage() {
        reply("Использование: .bind add <модуль> <клавиша> | .bind remove <модуль> | .bind list");
    }

    private void moduleNotFound(ModuleManager manager, String name) {
        List<String> similar = new ArrayList<>();
        String wanted = normalize(name);
        if (!wanted.isEmpty()) {
            for (Module module : manager.modules()) {
                if (module instanceof PlannedModule) {
                    continue;
                }
                String id = normalize(module.id());
                if ((id.contains(wanted) || wanted.contains(id)) && similar.size() < 5) {
                    similar.add(module.id());
                }
            }
        }
        if (similar.isEmpty()) {
            reply("Модуль «" + name + "» не найден.");
        } else {
            reply("Модуль «" + name + "» не найден. Возможно: " + String.join(", ", similar));
        }
    }

    // ------------------------------------------------------------------ lookup and keys

    private static Module findModule(ModuleManager manager, String input) {
        String wanted = normalize(input);
        if (wanted.isEmpty()) {
            return null;
        }
        for (Module module : manager.modules()) {
            if (!(module instanceof PlannedModule) && normalize(module.id()).equals(wanted)) {
                return module;
            }
        }
        return null;
    }

    /** "Chat Filter", "chat_filter" and "chatfilter" all mean the same module. */
    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]", "");
    }

    static String normalizeKey(String raw) {
        return raw.strip().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    static Integer parseKey(String name) {
        if (name.length() == 1) {
            char c = name.charAt(0);
            if (c >= 'a' && c <= 'z') {
                return InputConstants.KEY_A + (c - 'a');
            }
            if (c >= '0' && c <= '9') {
                return InputConstants.KEY_0 + (c - '0');
            }
        }
        if (name.matches("f([1-9]|1[0-2])")) {
            return InputConstants.KEY_F1 + Integer.parseInt(name.substring(1)) - 1;
        }
        return SPECIAL_KEYS.get(name);
    }

    // ------------------------------------------------------------------ save / load

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("orbitdlc-binds.json");
    }

    private void ensureLoaded() {
        if (loaded) {
            return;
        }
        ModuleManager manager = ModuleManager.current();
        if (manager == null) {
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
                Module module = findModule(manager, entry.getKey());
                String keyName = normalizeKey(entry.getValue().getAsString());
                Integer code = parseKey(keyName);
                if (module != null && code != null) {
                    binds.put(module.id(), new Bind(module, keyName, code));
                }
            }
        } catch (IOException | RuntimeException error) {
            OrbitDLC.LOGGER.warn("Could not load module binds", error);
        }
    }

    private void save() {
        JsonObject root = new JsonObject();
        for (Bind bind : binds.values()) {
            root.addProperty(bind.module.id(), bind.keyName);
        }
        try {
            Path file = file();
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
        } catch (IOException error) {
            OrbitDLC.LOGGER.warn("Could not save module binds", error);
        }
    }

    private static void reply(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("[Bind] " + text));
        }
    }
}
