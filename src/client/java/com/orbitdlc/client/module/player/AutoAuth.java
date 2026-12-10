package com.orbitdlc.client.module.player;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Auto-login for servers with /login plugins.
 *
 * <p>Configure with the chat commands (they are handled locally and never reach the server):
 * <pre>
 *   .auth name &lt;nick&gt;      sets the account nick that is allowed to auto-login
 *   .auth password &lt;pass&gt;  sets the password
 *   .auth status           shows the current configuration (the password is masked)
 *   .auth clear            forgets both values
 * </pre>
 *
 * <p>When a chat line looks like a login prompt, the module checks that the player's current
 * nick matches the configured one and only then sends {@code /login <password>}. The nickname
 * check is what keeps the password from leaking on an alt or on a server where the account was
 * already switched.
 */
public final class AutoAuth extends Module {
    public static final AutoAuth INSTANCE = new AutoAuth();

    private static final Pattern LOGIN_PROMPT = Pattern.compile(
            "login|log\\s*in|авториз|войдите|вход в аккаунт",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Chat command prefix, e.g. ".auth name Biwer". */
    private static final String COMMAND = ".auth";

    /** Do not re-send more often than this (servers repeat their prompt every few seconds). */
    private static final long RESEND_DELAY_MS = 8_000L;
    private static final long NOTICE_DELAY_MS = 30_000L;

    private String name = "";
    private String password = "";
    private boolean checkName = true;
    /** Human-like delay before the password is sent, in ticks (20 ticks = 1 second). */
    private int delayTicks = 20;

    private int pendingTicks = -1;
    private long lastSentAt;
    private long lastNoticeAt;

    private AutoAuth() {
        super("auto_auth", Category.PLAYER);
    }

    @Override
    public String description() {
        return "Automatically sends /login <password> when the server asks for a login.";
    }

    /** Wires the chat listeners. Call once from the client initializer. */
    public void register() {
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, receptionTime) -> onChat(message));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                onChat(message);
            }
        });
    }

    private void onChat(Component message) {
        if (!isEnabled() || message == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.connection == null) {
            return;
        }
        String text = message.getString();
        if (text.isEmpty() || !LOGIN_PROMPT.matcher(text).find()) {
            return;
        }
        if (password.isEmpty()) {
            notice(mc, "Пароль не задан: .auth password <пароль>");
            return;
        }
        if (!nickMatches(mc, player)) {
            notice(mc, "Ник не совпадает с .auth name (" + player.getGameProfile().name() + ") — пароль не отправлен.");
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastSentAt < RESEND_DELAY_MS || pendingTicks >= 0) {
            return;
        }
        pendingTicks = Math.max(0, delayTicks);
    }

    /** Called every client tick; counts down the "human" delay before the command is sent. */
    public void tick(Minecraft mc) {
        if (pendingTicks < 0) {
            return;
        }
        LocalPlayer player = mc.player;
        if (!isEnabled() || player == null || player.connection == null) {
            pendingTicks = -1;
            return;
        }
        if (--pendingTicks > 0) {
            return;
        }
        pendingTicks = -1;
        if (!nickMatches(mc, player)) {
            return;
        }
        player.connection.sendCommand("login " + password);
        lastSentAt = System.currentTimeMillis();
        notice(mc, "Пароль отправлен.");
    }

    private boolean nickMatches(Minecraft mc, LocalPlayer player) {
        if (!checkName) {
            return true;
        }
        if (name.isEmpty()) {
            notice(mc, "Ник не задан: .auth name <ник>");
            return false;
        }
        String current = player.getGameProfile().name();
        if (current == null || current.isEmpty()) {
            current = mc.getUser().getName();
        }
        return current != null && current.equalsIgnoreCase(name);
    }

    private void notice(Minecraft mc, String text) {
        long now = System.currentTimeMillis();
        if (now - lastNoticeAt < NOTICE_DELAY_MS) {
            return;
        }
        lastNoticeAt = now;
        reply(text);
    }

    private static void reply(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("[AutoAuth] " + text));
        }
    }

    // ------------------------------------------------------------------ chat command

    /** Called from the sendChat mixin. Returns true if the message was a .auth command. */
    public boolean handleChat(String message) {
        if (message == null) {
            return false;
        }
        String text = message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.equals(COMMAND) && !lower.startsWith(COMMAND + " ")) {
            return false;
        }
        String rest = text.length() > COMMAND.length() ? text.substring(COMMAND.length()).strip() : "";
        if (rest.isEmpty()) {
            usage();
            return true;
        }
        String[] parts = rest.split("\\s+", 2);
        String value = parts.length > 1 ? parts[1].strip() : "";
        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "name", "nick" -> {
                if (value.isEmpty()) {
                    reply("Использование: .auth name <ник>");
                } else {
                    name = value;
                    reply("Ник для авто-логина: " + name);
                }
            }
            case "password", "pass" -> {
                if (value.isEmpty()) {
                    reply("Использование: .auth password <пароль>");
                } else {
                    password = value;
                    reply("Пароль сохранён (" + password.length() + " символов).");
                }
            }
            case "status" -> status();
            case "clear" -> {
                name = "";
                password = "";
                reply("Ник и пароль удалены.");
            }
            default -> usage();
        }
        return true;
    }

    private void status() {
        reply("Ник: " + (name.isEmpty() ? "не задан" : name)
                + " | Пароль: " + (password.isEmpty() ? "не задан" : "*".repeat(Math.min(8, password.length())))
                + " | Проверка ника: " + (checkName ? "вкл" : "выкл")
                + " | Задержка: " + (delayTicks / 20.0) + "с");
    }

    private static void usage() {
        reply("Команды: .auth name <ник>, .auth password <пароль>, .auth status, .auth clear");
    }

    // ------------------------------------------------------------------ persistence

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("name", name);
        settings.addProperty("password", password);
        settings.addProperty("checkName", checkName);
        settings.addProperty("delayTicks", delayTicks);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        name = settings.has("name") ? settings.get("name").getAsString() : "";
        password = settings.has("password") ? settings.get("password").getAsString() : "";
        checkName = !settings.has("checkName") || settings.get("checkName").getAsBoolean();
        delayTicks = settings.has("delayTicks") ? Math.clamp(settings.get("delayTicks").getAsInt(), 0, 60) : 20;
    }

    @Override
    protected void onEnable() {
        pendingTicks = -1;
    }

    @Override
    protected void onDisable() {
        pendingTicks = -1;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("AutoAuth", parent) {
            @Override
            protected void init() {
                toggleAt("Check nickname", 0, () -> checkName, () -> checkName = !checkName);
                slider("Delay", " ticks", 24, 0, 60, () -> delayTicks, value -> delayTicks = value);
                chip(".auth name <ник>", 48, button -> reply("Введи в чат: .auth name <ник>"));
                chip(".auth password <пароль>", 72, button -> reply("Введи в чат: .auth password <пароль>"));
            }
        };
    }
}
