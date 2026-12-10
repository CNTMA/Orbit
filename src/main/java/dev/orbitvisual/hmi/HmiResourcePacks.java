package dev.orbitvisual.hmi;

import dev.orbitvisual.OrbitVisual;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.LoggerFactory;

public final class HmiResourcePacks {
    record Source(String pack, String file, String text) {}
    record Stage(Source replacement, List<Source> addons) {}

    private static Map<String, Stage> selected = Map.of();
    private static final int MAX_BYTES = 96 * 1024;
    private static final int MAX_ADDONS = 8;

    private HmiResourcePacks() {}

    public static void initialize() {
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(OrbitVisual.id("hmi_scripts"),
                (ResourceManagerReloadListener) HmiResourcePacks::reload);
    }

    static Stage stage(String name) { return selected.get(name); }

    static void reload(ResourceManager manager) {
        var stages = new HashMap<String, Stage>();
        for (String name : List.of("hand_pose", "hand_relative_pose", "item_pose", "item_model")) {
            String addon = name.endsWith("_pose") ? name.substring(0, name.length() - 5) + "_addon" : name + "_addon";
            var basePacks = local(manager, name);
            var addonPacks = local(manager, addon);
            var addons = new ArrayList<Source>();
            for (var pack : addonPacks.subList(Math.max(0, addonPacks.size() - MAX_ADDONS), addonPacks.size())) {
                var src = read(pack, addon);
                if (src != null) addons.add(src);
            }
            Source replacement = basePacks.isEmpty() ? null : read(basePacks.getLast(), name);
            if (replacement != null || !addons.isEmpty()) stages.put(name, new Stage(replacement, List.copyOf(addons)));
        }
        selected = Map.copyOf(stages);
        HmiLua.reset();
    }

    private static List<Resource> local(ResourceManager manager, String name) {
        var id = Identifier.withDefaultNamespace("holdmyitems/" + name + ".lua");
        return manager.getResourceStack(id).stream()
                .filter(r -> r.source().location().source() == PackSource.DEFAULT && r.sourcePackId().startsWith("file/"))
                .toList();
    }

    private static Source read(Resource resource, String name) {
        try (var stream = resource.open()) {
            byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Lua source exceeds 96 KiB");
            return new Source(resource.sourcePackId(), name, new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException e) {
            LoggerFactory.getLogger("OrbitVisual/HoldMyItems").warn("Skipping {} in {}", name, resource.sourcePackId(), e);
            return null;
        }
    }
}
