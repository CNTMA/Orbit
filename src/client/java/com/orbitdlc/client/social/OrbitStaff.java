package com.orbitdlc.client.social;

import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.config.OrbitProfiles;
import com.orbitdlc.client.ui.account.LocalAccounts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

public final class OrbitStaff {
    private static final java.nio.file.Path FILE = OrbitProfiles.ROOT.resolve("staff.txt");
    private static final TreeSet<String> NAMES = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private static final List<String> STAFF_TOKENS = List.of(
            "admin", "adm", "mod", "moderator", "helper", "staff", "owner",
            "curator", "cur", "sr-mod", "srmod", "jr-mod", "jrmod", "dev", "builder",
            "админ", "модер", "хелпер", "куратор", "ст.модер", "ст.хелпер", "разраб"
    );

    public record Entry(String name, String role, boolean online) {}

    private OrbitStaff() {}

    public static void register() {
        try {
            if (Files.isRegularFile(FILE)) {
                for (String line : Files.readAllLines(FILE)) {
                    String trimmed = line.strip();
                    if (LocalAccounts.valid(trimmed)) NAMES.add(trimmed);
                }
            }
        } catch (IOException error) {
            OrbitDLC.LOGGER.warn("Could not read staff list", error);
        }
    }

    public static List<String> names() {
        return List.copyOf(NAMES);
    }

    public static boolean contains(String name) {
        return name != null && NAMES.contains(name);
    }

    public static void add(String name) throws IOException {
        String trimmed = name == null ? "" : name.strip();
        if (!LocalAccounts.valid(trimmed)) throw new IllegalArgumentException("Enter a Minecraft username");
        var updated = new TreeSet<>(NAMES);
        if (!updated.add(trimmed)) throw new IllegalArgumentException("Already on your staff list");
        save(updated);
    }

    public static void remove(String name) throws IOException {
        var updated = new TreeSet<>(NAMES);
        updated.remove(name);
        save(updated);
    }

    public static List<Entry> collectEntries(Minecraft client) {
        Map<String, Entry> result = new LinkedHashMap<>();
        TreeSet<String> onlineLower = new TreeSet<>();

        if (client.getConnection() != null) {
            for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                if (info.getProfile() == null || info.getProfile().name() == null || info.getProfile().name().isBlank()) {
                    continue;
                }
                String playerName = info.getProfile().name();
                String lower = playerName.toLowerCase(Locale.ROOT);
                onlineLower.add(lower);

                String rawCombined = buildDebugText(client, info, playerName);
                String detectedRole = matchRole(rawCombined.toLowerCase(Locale.ROOT));

                OrbitDLC.LOGGER.info("[OrbitStaff] player={} role={} raw='{}'", playerName, detectedRole, rawCombined.strip());

                if (detectedRole != null || contains(playerName)) {
                    String role = detectedRole != null ? detectedRole : "Staff";
                    result.putIfAbsent(lower, new Entry(playerName, role, true));
                }
            }
        }

        for (String savedName : NAMES) {
            String lower = savedName.toLowerCase(Locale.ROOT);
            result.putIfAbsent(lower, new Entry(savedName, "Saved", onlineLower.contains(lower)));
        }

        return List.copyOf(result.values());
    }

    private static String buildDebugText(Minecraft client, PlayerInfo info, String playerName) {
        StringBuilder sb = new StringBuilder();
        if (info.getTabListDisplayName() != null) {
            sb.append("tab=").append(info.getTabListDisplayName().getString()).append(" ");
        }
        if (info.getTeam() != null) {
            sb.append("infoTeam=").append(info.getTeam().getName())
                    .append("[").append(info.getTeam().getPlayerPrefix().getString())
                    .append("|").append(info.getTeam().getPlayerSuffix().getString()).append("] ");
        }
        if (client.level != null) {
            var boardTeam = client.level.getScoreboard().getPlayersTeam(playerName);
            if (boardTeam != null) {
                sb.append("boardTeam=").append(boardTeam.getName())
                        .append("[").append(boardTeam.getPlayerPrefix().getString())
                        .append("|").append(boardTeam.getPlayerSuffix().getString()).append("] ");
            }
            for (var player : client.level.players()) {
                if (player.getGameProfile().name().equalsIgnoreCase(playerName)) {
                    sb.append("entity=").append(player.getDisplayName().getString()).append(" ");
                    break;
                }
            }
        }
        return sb.toString();
    }

    private static String matchRole(String lowerText) {
        if (lowerText.isBlank()) return null;
        for (String token : STAFF_TOKENS) {
            if (lowerText.contains(token)) {
                return token.toUpperCase(Locale.ROOT);
            }
        }
        return null;
    }

    private static String detectRole(Minecraft client, PlayerInfo info, String playerName) {
        StringBuilder combined = new StringBuilder();
        if (info.getTabListDisplayName() != null) {
            combined.append(info.getTabListDisplayName().getString()).append(' ');
        }
        if (info.getTeam() != null) {
            combined.append(info.getTeam().getName()).append(' ');
            combined.append(info.getTeam().getPlayerPrefix().getString()).append(' ');
            combined.append(info.getTeam().getPlayerSuffix().getString()).append(' ');
        }
        if (client.level != null) {
            var boardTeam = client.level.getScoreboard().getPlayersTeam(playerName);
            if (boardTeam != null) {
                combined.append(boardTeam.getName()).append(' ');
                combined.append(boardTeam.getPlayerPrefix().getString()).append(' ');
                combined.append(boardTeam.getPlayerSuffix().getString()).append(' ');
            }
            for (var player : client.level.players()) {
                if (player.getGameProfile().name().equalsIgnoreCase(playerName)) {
                    combined.append(player.getDisplayName().getString()).append(' ');
                    break;
                }
            }
        }
        String text = combined.toString().toLowerCase(Locale.ROOT);
        if (text.isBlank()) return null;

        for (String token : STAFF_TOKENS) {
            if (text.contains(token)) {
                return token.toUpperCase(Locale.ROOT);
            }
        }
        return null;
    }

    private static void save(TreeSet<String> updated) throws IOException {
        Files.createDirectories(FILE.getParent());
        var temporary = Files.createTempFile(FILE.getParent(), "staff-", ".tmp");
        try {
            Files.write(temporary, updated);
            Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            NAMES.clear();
            NAMES.addAll(updated);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}