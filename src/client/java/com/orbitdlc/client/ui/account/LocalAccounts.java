package com.orbitdlc.client.ui.account;

import com.orbitdlc.client.config.OrbitProfiles;
import net.minecraft.client.User;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class LocalAccounts {
    private static final Path SAVED = OrbitProfiles.ROOT.resolve("local-accounts.txt");
    private static User active;
    private static User launcher;

    private LocalAccounts() {}

    public static User active() { return active; }

    public static void load(User launcherUser) {
        launcher = launcherUser;
        var path = OrbitProfiles.ROOT.resolve("local-account.txt");
        try {
            if (Files.isRegularFile(path) && Files.size(path) <= 64) {
                String name = Files.readString(path).strip();
                if (valid(name)) active = create(name);
            }
        } catch (IOException error) {
            com.orbitdlc.OrbitDLC.LOGGER.warn("Could not read local account", error);
        }
    }

    public static boolean valid(String name) { return name.matches("[A-Za-z0-9_]{3,16}"); }

    static void select(String name) throws IOException {
        var path = OrbitProfiles.ROOT.resolve("local-account.txt");
        if (name == null) {
            Files.deleteIfExists(path);
            active = null;
            return;
        }
        if (!valid(name)) throw new IllegalArgumentException("Invalid Minecraft username");
        Files.createDirectories(path.getParent());
        Files.writeString(path, name);
        active = create(name);
    }

    static User launcher() {
        return launcher;
    }

    static List<String> saved() throws IOException {
        var names = new ArrayList<String>();
        if (active != null) names.add(active.getName());
        if (Files.isRegularFile(SAVED)) {
            Files.readAllLines(SAVED).stream().filter(LocalAccounts::valid).distinct()
                    .filter(name -> active == null || !name.equals(active.getName()))
                    .forEachOrdered(names::add);
        }
        return names;
    }

    static void save(List<String> names) throws IOException {
        Files.createDirectories(SAVED.getParent());
        var temp = Files.createTempFile(SAVED.getParent(), "local-accounts-", ".tmp");
        try {
            Files.write(temp, names, StandardCharsets.UTF_8);
            Files.move(temp, SAVED, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static User create(String name) {
        var id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        return new User(name, id, "", Optional.empty(), Optional.empty());
    }
}
