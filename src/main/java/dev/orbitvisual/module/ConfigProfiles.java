package dev.orbitvisual.module;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

public final class ConfigProfiles {
    private static final String FORMAT = "orbitvisual.profile.format";
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{M}\\p{N} _.\\-]{1,64}");
    private static final Pattern DEVICE = Pattern.compile("(?i)(CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³])(\\..*)?");
    private final Path directory;
    private final List<VisualModule> modules;
    private String current;

    public ConfigProfiles(Path directory, List<VisualModule> modules) {
        this.directory = directory.toAbsolutePath().normalize();
        this.modules = List.copyOf(modules);
    }

    public Path folder() throws IOException { return Files.createDirectories(directory); }
    public String current() { return current; }

    public List<String> names() throws IOException {
        if (Files.notExists(directory)) return List.of();
        try (var files = Files.list(directory)) {
            return files.filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    .map(file -> file.getFileName().toString()).filter(file -> file.endsWith(".cfg"))
                    .map(file -> file.substring(0, file.length() - 4)).filter(ConfigProfiles::valid)
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
    }

    public void save(String name) throws IOException {
        Path file = resolve(name);
        var profile = snapshot();
        profile.setProperty(FORMAT, "1");
        VisualModule.store(file, profile);
        current = name;
    }

    public void load(String name) throws IOException {
        Path file = existing(name);
        var profile = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            profile.load(reader);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Повреждён файл конфига «" + name + "».", ex);
        }
        if (!"1".equals(profile.getProperty(FORMAT))) throw new IOException("Неизвестный формат конфига «" + name + "».");
        replace(profile);
        current = name;
    }

    public void reset() throws IOException {
        replace(new Properties());
        current = null;
    }

    public void delete(String name) throws IOException {
        Files.delete(existing(name));
        if (name.equalsIgnoreCase(current)) current = null;
    }

    private Properties snapshot() {
        var state = new Properties();
        for (var module : modules) module.writeState(state);
        return state;
    }

    private void replace(Properties profile) throws IOException {
        var previous = snapshot();
        try {
            for (var module : modules) module.applyProfile(profile);
            for (var module : modules) module.persist();
        } catch (IOException | RuntimeException error) {
            for (var module : modules) module.applyProfile(previous);
            for (var module : modules) {
                try { module.persist(); }
                catch (IOException rollback) { error.addSuppressed(rollback); }
            }
            throw error;
        }
    }

    private Path existing(String name) throws IOException {
        Path file = resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Конфиг «" + name + "» не найден.");
        return file;
    }

    private Path resolve(String name) throws IOException {
        if (!valid(name)) throw new IOException("Укажи название до 64 знаков без пути к файлу.");
        return directory.resolve(name + ".cfg");
    }

    private static boolean valid(String name) {
        return NAME.matcher(name).matches() && !name.isBlank() && name.equals(name.strip())
                && !name.startsWith(".") && !name.endsWith(".") && !DEVICE.matcher(name).matches();
    }
}
