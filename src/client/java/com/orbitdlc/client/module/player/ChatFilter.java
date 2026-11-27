package com.orbitdlc.client.module.player;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;


public final class ChatFilter extends Module {
    public static final ChatFilter INSTANCE = new ChatFilter();

    private final List<String> stopWords = new CopyOnWriteArrayList<>();

    private ChatFilter() {
        super("chat_filter", Category.MISC);

        // 1. Пытаемся загрузить слова из файла ресурсов message.json
        loadFromResources();

        // 2. Если файл не найден или пуст — добавляем дефолтные слова
        if (stopWords.isEmpty()) {
            System.out.println("[ChatFilter] Using fallback default words.");
            addStopWord("чит");
            addStopWord("читы");
            addStopWord("дельта");
            addStopWord("cheat");
            addStopWord("delta");
        }
    }

    private void loadFromResources() {
        // Путь к файлу внутри jar.
        // Если файл лежит в src/client/resources/assets/orbitdlc/message.json
        String resourcePath = "/assets/orbitdlc/message.json";

        try (var stream = ChatFilter.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                System.err.println("[ChatFilter] Resource not found: " + resourcePath);
                return;
            }

            try (var reader = new InputStreamReader(stream)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();

                // Ожидаем массив с ключом "stop_words" (или можно использовать "words")
                if (json.has("stop_words") && json.get("stop_words").isJsonArray()) {
                    JsonArray array = json.getAsJsonArray("stop_words");
                    for (JsonElement el : array) {
                        if (el.isJsonPrimitive()) {
                            addStopWord(el.getAsString());
                        }
                    }
                    System.out.println("[ChatFilter] Loaded " + stopWords.size() + " words from message.json.");
                }
            }
        } catch (Exception e) {
            System.err.println("[ChatFilter] Failed to load message.json: " + e.getMessage());
        }
    }

    public void addStopWord(String word) {
        if (word == null) return;
        String normalized = word.trim().toLowerCase(Locale.ROOT);
        if (!normalized.isEmpty() && !stopWords.contains(normalized)) {
            stopWords.add(normalized);
        }
    }

    public boolean shouldBlock(String message) {
        if (!isEnabled() || message == null || stopWords.isEmpty()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        for (String word : stopWords) {
            if (lower.contains(word)) {
                notifyBlocked(word);
                return true;
            }
        }
        return false;
    }

    private void notifyBlocked(String word) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(
                    Component.literal("[ChatFilter] Сообщение не отправлено: стоп-слово «" + word + "»"));
        }
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        JsonArray words = new JsonArray();
        for (String word : stopWords) {
            words.add(word);
        }
        settings.add("stopWords", words);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        if (!settings.has("stopWords") || !settings.get("stopWords").isJsonArray()) {
            return;
        }
        for (JsonElement element : settings.getAsJsonArray("stopWords")) {
            if (element.isJsonPrimitive()) {
                addStopWord(element.getAsString());
            }
        }
    }

    @Override
    protected void onDisable() {
        // Nothing to release
    }

    @Override
    public String description() {
        return "Не даёт отправить сообщение в чат, если в нём есть стоп-слова.";
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Chat Filter", parent) {
            @Override
            protected void init() {
                // Настроек нет
            }
        };
    }
}