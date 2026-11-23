package com.orbitdlc.client.module;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;

public final class ModuleManager {
    private static ModuleManager current;

    private final Map<String, Module> modules = new LinkedHashMap<>();

    public ModuleManager() {
        current = this;
    }

    /** The manager created at startup. Used by the .bind chat command and key binds. */
    public static ModuleManager current() {
        return current;
    }

    public void register(Module module) {
        Objects.requireNonNull(module);
        if (modules.putIfAbsent(module.id(), module) != null) {
            throw new IllegalArgumentException("Duplicate module ID: " + module.id());
        }
    }

    public List<Module> modules(Category category) {
        return modules.values().stream().filter(module -> module.category() == category).toList();
    }

    public List<Module> modules() {
        return List.copyOf(modules.values());
    }
}
