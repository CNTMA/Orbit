package dev.orbitvisual.module;

import dev.orbitvisual.discord.DiscordPresence;
import net.minecraft.client.Minecraft;
import java.nio.file.Path;
import java.util.Properties;
import java.util.regex.Pattern;

public final class DiscordRpcModule extends VisualModule {
    private static final String DEFAULT_APPLICATION_ID = "1546944376708796507";
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{16,19}");
    private final DiscordPresence presence = new DiscordPresence();
    private String applicationId = DEFAULT_APPLICATION_ID;

    public DiscordRpcModule(Path config) {
        super(config, "discordrpc", "DiscordRPC");
        load();
    }

    public static boolean validId(String value) { return ID.matcher(value).matches(); }
    public String applicationId() { return applicationId; }
    public void setApplicationId(String value) {
        String id = value.strip();
        if (id.isEmpty()) id = DEFAULT_APPLICATION_ID;
        if (validId(id) && !id.equals(applicationId)) {
            applicationId = id;
            changed();
        }
    }

    public String status() {
        return enabled() ? presence.status() : "Модуль выключен";
    }

    public void tick(Minecraft client) {
        if (!enabled()) {
            presence.update("", "", "");
            return;
        }
        String nickname = client.player == null ? client.getGameProfile().name() : client.player.getGameProfile().name();
        var server = client.getCurrentServer();
        String location = "Главное меню";
        if (client.level != null) {
            if (client.hasSingleplayerServer()) location = "Одиночная игра";
            else if (server == null) location = "Сетевая игра";
            else location = server.isRealm() || server.ip.isBlank() ? server.name : server.ip;
        }
        // Keep the whole state within Discord's field limit, including its label.
        if (location.codePointCount(0, location.length()) > 117)
            location = location.substring(0, location.offsetByCodePoints(0, 117)) + "…";
        presence.update(applicationId, "Логин >> " + nickname, "Сервер >> " + location);
    }

    public void close() { presence.close(); }
    @Override protected void readOptions(Properties p) {
        String value = read(p, "applicationId", "").strip();
        applicationId = validId(value) ? value : DEFAULT_APPLICATION_ID;
    }
    @Override protected void writeOptions(Properties p) { put(p, "applicationId", applicationId); }
}
