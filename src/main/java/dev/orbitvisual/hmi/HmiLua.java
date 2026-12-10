package dev.orbitvisual.hmi;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbitvisual.OrbitVisual;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LoadState;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.PackageLib;
import org.luaj.vm2.lib.StringLib;
import org.luaj.vm2.lib.TableLib;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.jse.JseBaseLib;
import org.luaj.vm2.lib.jse.JseMathLib;
import org.slf4j.LoggerFactory;

public final class HmiLua {
    public record Frame(LocalPlayer player, ItemStack item, InteractionHand hand, boolean bl, boolean mainHand,
                        float swingProgress, float deltaTime, float equipProgress, float mainHandSwingProgress,
                        float offHandSwingProgress, boolean mainHandSwitchEvent, boolean offHandSwitchEvent,
                        boolean swingMHand, boolean swingOHand, boolean interact, boolean blockBreaking) {}

    private static final Pattern GLOBAL = Pattern.compile("global\\.(\\w+)\\s*=\\s*([^;]+);");
    private static final String[] MAPS = {"registry", "renderAsBlock", "translateItem", "itemSwingSpeed",
            "useDuration", "usingItem", "applyBlockRotation"};
    private static HmiLua instance;
    private static boolean failed;
    private final Globals globals = new Globals();
    private final LuaTable context = new LuaTable();
    private final LuaTable modelContext = new LuaTable();
    private final LuaValue hand, relative, item, model;
    private record LocalStage(HmiLocalScript replacement, List<HmiLocalScript> addons) {}
    private final Map<LuaValue, LocalStage> localStages = new HashMap<>();
    private final Map<String, Map<String, LuaValue>> packStates = new HashMap<>();
    private HmiModelPose animator;

    private HmiLua() {
        globals.load(new JseBaseLib());
        globals.load(new PackageLib());
        globals.load(new TableLib());
        globals.load(new StringLib());
        globals.load(new JseMathLib());
        LoadState.install(globals);
        LuaC.install(globals);
        for (String name : MAPS) globals.set(name, map());
        globals.set("context", context);
        globals.set("data", modelContext);
        globals.set("swingSpeed", 9);
        var matrices = new LuaTable();
        globals.set("M", matrices);
        HmiGameApi.install(globals, matrices);
        HmiTransforms.install(globals, matrices, () -> animator);
        HmiParticles.install(globals);
        var keys = new LuaTable();
        method(keys, "isKeyPressed", a -> LuaValue.valueOf(OrbitVisual.inspectKey().isDown()));
        globals.set("KeyBindManager", keys);
        globals.set("inspectKeybind", InputConstants.KEY_J);
        hand = load("hand_pose");
        relative = load("hand_relative_pose");
        item = load("item_pose");
        model = load("item_model");
    }

    private static HmiLua runtime() {
        if (instance == null) instance = new HmiLua();
        return instance;
    }

    public static boolean ready() {
        if (failed) return false;
        try {
            runtime();
            return true;
        } catch (RuntimeException error) {
            fail(error);
            return false;
        }
    }

    private static void fail(RuntimeException error) {
        if (!failed) LoggerFactory.getLogger("OrbitVisual/HoldMyItems").error("Could not run bundled HMI animations", error);
        failed = true;
    }

    public static void reset() {
        instance = null;
        failed = false;
        HmiParticles.clear();
    }

    private LuaValue load(String name) {
        String path = "/assets/orbitvisual/hmi/" + name + ".lua";
        try (var stream = HmiLua.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing HoldMyItems script " + path);
            var source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            var chunk = globals.load(preprocess(source), "@" + path);
            var stage = HmiResourcePacks.stage(name);
            if (stage != null) {
                var override = stage.replacement();
                var replacement = override == null || override.text().equals(source) ? null : local(override);
                var addons = new ArrayList<HmiLocalScript>();
                for (var entry : stage.addons()) {
                    var addon = local(entry);
                    if (addon != null) addons.add(addon);
                }
                if (replacement != null || !addons.isEmpty()) localStages.put(chunk, new LocalStage(replacement, List.copyOf(addons)));
            }
            return chunk;
        } catch (IOException e) {
            throw new IllegalStateException("Reading " + path, e);
        }
    }

    private HmiLocalScript local(HmiResourcePacks.Source source) {
        return HmiLocalScript.compile(source, globals, packStates.computeIfAbsent(source.pack(), ignored -> new HashMap<>()));
    }

    // HMI's resource processor makes each global declaration a local backed by a shared registry.
    static String preprocess(String source) {
        var names = new LinkedHashSet<String>();
        StringBuilder out = new StringBuilder(source.length());
        for (String line : source.split("\\r?\\n")) {
            String expanded = line.replaceAll("\\$\\{(\\w+)}", "$1");
            out.append(GLOBAL.matcher(expanded).replaceAll(m -> {
                String key = m.group(1);
                names.add(key);
                return "local " + key + " = registry:getOrDefault('" + key + "', " + m.group(2).trim() + ")";
            })).append('\n');
        }
        for (String key : names) out.append("registry:put('").append(key).append("', ").append(key).append(")\n");
        return out.toString();
    }

    public static void handPose(Frame frame, PoseStack pose) {
        var lua = runtime();
        var settings = OrbitVisual.holdMyItems();
        lua.globals.set("xOffset", LuaValue.valueOf(settings.offsetX()));
        lua.globals.set("yOffset", LuaValue.valueOf(settings.offsetY()));
        lua.globals.set("zOffset", LuaValue.valueOf(settings.offsetZ()));
        lua.run(lua.hand, frame, pose);
    }

    public static void relativePose(Frame frame, PoseStack pose) {
        var lua = runtime();
        lua.run(lua.relative, frame, pose);
    }

    public static void itemPose(Frame frame, PoseStack pose) {
        var lua = runtime();
        lua.run(lua.item, frame, pose);
    }

    public static HmiModelPose modelPose(Frame frame) {
        var lua = runtime();
        var result = new HmiModelPose();
        lua.animator = result;
        try {
            populate(lua.modelContext, frame);
            lua.call(lua.model, null);
        } finally {
            lua.animator = null;
        }
        return result;
    }

    private void run(LuaValue script, Frame frame, PoseStack pose) {
        populate(context, frame);
        context.set("matrices", LuaValue.userdataOf(pose));
        context.set("particles", HmiParticles.token());
        call(script, pose);
    }

    private void call(LuaValue script, PoseStack pose) {
        if (failed) return;
        try {
            var stage = localStages.get(script);
            if (stage == null) script.call();
            else {
                if (stage.replacement == null || !stage.replacement.apply(globals, pose, animator)) script.call();
                for (var addon : stage.addons) addon.apply(globals, pose, animator);
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    private static void populate(LuaTable table, Frame f) {
        table.set("player", LuaValue.userdataOf(f.player));
        table.set("item", LuaValue.userdataOf(f.item));
        table.set("hand", LuaValue.userdataOf(f.hand));
        table.set("bl", LuaValue.valueOf(f.bl));
        table.set("mainHand", LuaValue.valueOf(f.mainHand));
        table.set("swingProgress", LuaValue.valueOf(f.swingProgress));
        table.set("deltaTime", LuaValue.valueOf(f.deltaTime));
        table.set("equipProgress", LuaValue.valueOf(f.equipProgress));
        table.set("mainHandSwingProgress", LuaValue.valueOf(f.mainHandSwingProgress));
        table.set("offHandSwingProgress", LuaValue.valueOf(f.offHandSwingProgress));
        table.set("mainHandSwitchEvent", LuaValue.valueOf(f.mainHandSwitchEvent));
        table.set("offHandSwitchEvent", LuaValue.valueOf(f.offHandSwitchEvent));
        table.set("swingMHand", LuaValue.valueOf(f.swingMHand));
        table.set("swingOHand", LuaValue.valueOf(f.swingOHand));
        table.set("interact", LuaValue.valueOf(f.interact));
        table.set("blockBreaking", LuaValue.valueOf(f.blockBreaking));
    }

    public static boolean flag(String name, ItemStack stack, boolean fallback) {
        return value(name, stack).optboolean(fallback);
    }

    public static int integer(String name, ItemStack stack, int fallback) {
        return value(name, stack).optint(fallback);
    }

    public static float decimal(String name, ItemStack stack, float fallback) {
        return (float) value(name, stack).optdouble(fallback);
    }

    private static LuaValue value(String name, ItemStack stack) {
        if (instance == null) return LuaValue.NIL;
        return instance.globals.get(name).get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    private static LuaTable map() {
        var values = new LuaTable();
        method(values, "getOrDefault", a -> {
            var old = values.get(a.arg(2));
            return old.isnil() ? a.arg(3) : old;
        });
        method(values, "put", a -> {
            values.set(a.arg(2), a.arg(3));
            return LuaValue.NONE;
        });
        return values;
    }

    interface Function {
        Varargs invoke(Varargs args);
    }

    static void method(LuaTable table, String name, Function fn) {
        table.set(name, new VarArgFunction() {
            @Override public Varargs invoke(Varargs args) { return fn.invoke(args); }
        });
    }
}
