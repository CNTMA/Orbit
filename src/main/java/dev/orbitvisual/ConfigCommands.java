package dev.orbitvisual;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.orbitvisual.module.ConfigProfiles;
import dev.orbitvisual.module.ThemeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.Locale;

public final class ConfigCommands {
    private static final String ROOT = ".cfg", NAME = "Название";
    private static final String HELP = ".cfg save <Название> · load <Название> · del [Название] · reset · folder";
    private final ConfigProfiles profiles;
    private final CommandDispatcher<ClientSuggestionProvider> dispatcher = new CommandDispatcher<>();

    public ConfigCommands(ConfigProfiles profiles) {
        this.profiles = profiles;
        var root = literal(ROOT).executes(ctx -> message(HELP));
        root.then(named("save", name -> {
            profiles.save(name);
            return "Сохранён конфиг «" + name + "».";
        }));
        root.then(named("load", name -> {
            profiles.load(name);
            return "Загружен конфиг «" + name + "».";
        }));
        root.then(named("del", this::delete).executes(ctx -> run(() -> {
            String name = profiles.current();
            return name == null ? "Выбери конфиг: .cfg del <Название>" : delete(name);
        })));
        root.then(literal("folder").executes(ctx -> run(() -> {
            var folder = profiles.folder();
            Blaze3D.openPath(folder);
            return folder.toString();
        })));
        root.then(literal("reset").executes(ctx -> run(() -> {
            profiles.reset();
            return "Восстановлены стандартные настройки клиента.";
        })));
        dispatcher.register(root);
    }

    public CommandDispatcher<ClientSuggestionProvider> dispatcher() { return dispatcher; }

    public static boolean matches(String input) {
        return input.equals(ROOT) || input.startsWith(ROOT + " ");
    }

    public static boolean suggests(String input) {
        return !input.isEmpty() && (ROOT.startsWith(input) || matches(input));
    }

    public void execute(String input, ClientSuggestionProvider source) {
        try {
            dispatcher.execute(input, source);
        } catch (CommandSyntaxException e) {
            message(HELP);
        }
    }

    private LiteralArgumentBuilder<ClientSuggestionProvider> named(String verb, NamedAction action) {
        var name = RequiredArgumentBuilder.<ClientSuggestionProvider, String>argument(NAME, StringArgumentType.greedyString());
        name.suggests((ctx, builder) -> {
            try {
                String prefix = builder.getRemainingLowerCase();
                for (String saved : profiles.names()) {
                    if (saved.toLowerCase(Locale.ROOT).startsWith(prefix)) builder.suggest(saved);
                }
            } catch (IOException ignored) { /* Commands report file access errors on submission. */ }
            return builder.buildFuture();
        });
        return literal(verb).then(name.executes(ctx -> run(() -> action.apply(StringArgumentType.getString(ctx, NAME)))));
    }

    private String delete(String name) throws IOException {
        profiles.delete(name);
        return "Удалён конфиг «" + name + "».";
    }

    private static LiteralArgumentBuilder<ClientSuggestionProvider> literal(String value) {
        return LiteralArgumentBuilder.literal(value);
    }

    private static int run(Action action) {
        try {
            return message(action.apply());
        } catch (IOException e) {
            message("Ошибка конфига: " + e.getMessage());
            return 0;
        }
    }

    private static int message(String text) {
        var prefix = Component.literal("OrbitVisual ").withColor(ThemeModule.active().accent);
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(prefix.append(Component.literal(text).withColor(0xe4ecf1)));
        return Command.SINGLE_SUCCESS;
    }

    @FunctionalInterface private interface NamedAction { String apply(String name) throws IOException; }
    @FunctionalInterface private interface Action { String apply() throws IOException; }
}
