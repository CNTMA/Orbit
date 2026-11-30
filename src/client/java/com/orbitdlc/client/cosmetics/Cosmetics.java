package com.orbitdlc.client.cosmetics;

import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.config.OrbitProfiles;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

public final class Cosmetics {
    public record Placement(boolean head, boolean mesh, float scale, float x, float y, float z,
                            float yaw, float pitch, float roll, int frames, float frameTime) {
        float textureOffset(double seconds) {
            if (frames <= 1) return 0f;
            long elapsedFrames = (long) (seconds * 20.0 / Math.max(.01f, frameTime));
            return Math.floorMod(elapsedFrames, frames) / (float) frames;
        }
    }

    public record Entry(String id, String name, String category, Placement placement) {}
    private static final java.nio.file.Path EQUIPPED_FILE = OrbitProfiles.ROOT.resolve("cosmetics.txt");
    private static final List<Entry> CATALOG = readCatalog();
    private static final LinkedHashMap<String, Entry> EQUIPPED = new LinkedHashMap<>();

    static {
        try {
            if (Files.isRegularFile(EQUIPPED_FILE)) {
                var saved = Files.readAllLines(EQUIPPED_FILE);
                for (var entry : catalog()) {
                    if (saved.contains(entry.id())) EQUIPPED.put(slot(entry), entry);
                }
            }
        } catch (IOException error) {
            OrbitDLC.LOGGER.warn("Could not read equipped cosmetics", error);
        }
    }

    private static String slot(Entry entry) {
        return switch (entry.category()) {
            case "Wings", "Backpacks", "Capes" -> "Back";
            default -> entry.category();
        };
    }

    public static boolean equipped(Entry entry) { return entry.equals(EQUIPPED.get(slot(entry))); }

    static Entry equippedIn(String category) {
        return EQUIPPED.get(category);
    }

    public static List<Entry> equipped() { return List.copyOf(EQUIPPED.values()); }

    public static void toggle(Entry entry) throws IOException {
        var next = new LinkedHashMap<>(EQUIPPED);
        if (equipped(entry)) next.remove(slot(entry));
        else next.put(slot(entry), entry);
        Files.createDirectories(EQUIPPED_FILE.getParent());
        var temp = Files.createTempFile(EQUIPPED_FILE.getParent(), "cosmetics-", ".tmp");
        try {
            Files.write(temp, next.values().stream().map(Entry::id).toList());
            Files.move(temp, EQUIPPED_FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            EQUIPPED.clear();
            EQUIPPED.putAll(next);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private Cosmetics() {}

    public static List<Entry> catalog() { return CATALOG; }

    public static List<Entry> resolve(List<String> ids) {
        var slots = new LinkedHashMap<String, Entry>();
        for (var entry : CATALOG) {
            if (ids.contains(entry.id())) slots.putIfAbsent(slot(entry), entry);
        }
        return List.copyOf(slots.values());
    }

    private static List<Entry> readCatalog() {
        var source = Cosmetics.class.getResourceAsStream("/assets/orbitdlc/cosmetics.txt");
        if (source == null) return List.of();
        try (var reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            return reader.lines().map(Cosmetics::parse).filter(java.util.Objects::nonNull).toList();
        } catch (IOException error) {
            OrbitDLC.LOGGER.warn("Could not load cosmetics catalog", error);
            return List.of();
        }
    }

    private static Entry parse(String line) {
        String[] fields = line.split("\t", -1);
        String id = fields[0];
        if (!id.matches("cosmetics/[a-z_]+/[a-z0-9_]+/[a-z0-9_.-]+")) return null;
        String[] parts = id.split("/");
        if (fields.length == 1) return new Entry(id, title(parts[3]), title(parts[1]), null);
        if (fields.length != 13) return null;
        Placement placement = fields[3].equals("item") ? null : new Placement(
                fields[2].equals("head"), fields[3].equals("mesh"), Float.parseFloat(fields[4]),
                Float.parseFloat(fields[5]), Float.parseFloat(fields[6]), Float.parseFloat(fields[7]),
                Float.parseFloat(fields[8]), Float.parseFloat(fields[9]), Float.parseFloat(fields[10]),
                Integer.parseInt(fields[11]), Float.parseFloat(fields[12]));
        return new Entry(id, fields[1], title(parts[1]), placement);
    }

    private static String title(String name) {
        return Arrays.stream(name.split("_"))
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }
}
