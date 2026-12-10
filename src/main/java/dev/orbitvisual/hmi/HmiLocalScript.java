package dev.orbitvisual.hmi;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;
import org.luaj.vm2.Globals;
import org.luaj.vm2.Lua;
import org.luaj.vm2.LuaClosure;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaFunction;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Prototype;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.lib.DebugLib;
import org.slf4j.LoggerFactory;

/** Restricted pose programs from explicitly selected local packs. The bundled scripts run separately. */
final class HmiLocalScript {
    private final String label;
    private final Globals env = new Globals(); // Deliberately empty: no base, package, IO, Java, OS, debug or coroutine library.
    private final Limits limits = new Limits();
    private final LuaClosure chunk;
    private final Map<String, LuaValue> state;
    private final Map<String, LuaValue> pending = new HashMap<>();
    private final LuaTable context = new LuaTable(), modelContext = new LuaTable();
    private HmiModelPose pendingModel;
    private int quadCost;
    private boolean disabled;

    static HmiLocalScript compile(HmiResourcePacks.Source source, Globals builtin, Map<String, LuaValue> state) {
        try {
            return new HmiLocalScript(source, builtin, state);
        } catch (IOException | RuntimeException | StackOverflowError e) {
            warn(source.pack() + "/" + source.file(), e.getMessage());
            return null;
        }
    }

    private HmiLocalScript(HmiResourcePacks.Source source, Globals builtin, Map<String, LuaValue> state) throws IOException {
        label = source.pack() + "/" + source.file();
        this.state = state;
        Prototype program = builtin.compilePrototype(new StringReader(HmiLua.preprocess(source.text())), label);
        validate(program);
        chunk = new LuaClosure(program, env);
        env.debuglib = limits;
        env.set("context", context);
        env.set("data", modelContext);
        env.set("inspectKeybind", builtin.get("inspectKeybind"));
        expose(builtin, "KeyBindManager", "isKeyPressed");
        expose(builtin, "M", "PI abs ceil clamp cos floor lerp pow round sin");
        HmiTransforms.install(env, env.get("M").checktable(), () -> pendingModel);
        expose(builtin, "math", "abs acos asin atan atan2 ceil cos deg exp floor fmod log max min pi pow rad sin sqrt tan");
        expose(builtin, "P", "getHealth getSpeed getXSpeed getYSpeed getZSpeed getYaw getPitch getAge getSwingCount "
                + "getMainItem getOffhandItem getActiveHand isSneaking isOnGround isSwimming isClimbing isCrawling "
                + "isSubmergedInWater isTouchingWater isUsingSpyglass isUsingRiptide isUsingItem isItemCoolingDown hasVehicle");
        expose(builtin, "I", "getName getUseAction getAttackDamage isOf isIn isEmpty isChargedCrossbow isBlock isLantern "
                + "isThrowable isEnchanted isCustomTranslate shouldTranslateItem shouldRenderAsBlock getSpearData");
        identifiers(builtin, "Items", "get");
        identifiers(builtin, "Tags", "getVanillaTag", "getFabricTag");
        var registry = new LuaTable();
        HmiLua.method(registry, "getOrDefault", a -> {
            String key = key(a.arg(2));
            LuaValue old = pending.get(key);
            if (old == null) old = state.get(key);
            if (old == null) old = builtin.get("registry").rawget(key);
            return scalar(old) ? old : a.arg(3);
        });
        HmiLua.method(registry, "put", a -> {
            String key = key(a.arg(2));
            LuaValue value = a.arg(3);
            if (!scalar(value) || !state.containsKey(key) && !pending.containsKey(key)
                    && state.size() + pending.size() >= 256) throw new LuaError("state limit");
            pending.put(key, value);
            return LuaValue.NONE;
        });
        env.set("registry", registry);
        var animator = new LuaTable();
        for (String name : new String[] {"moveX", "moveY", "moveZ", "rotateX", "rotateY", "rotateZ", "scale"}) {
            var original = env.get("animator").get(name);
            HmiLua.method(animator, name, a -> {
                if (pendingModel == null) throw new LuaError("animator requires a model stage");
                int first = a.checkint(2), last = a.checkint(3);
                if (first < 0 || last < first || last >= 256 || (quadCost += last - first + 1) > 1024) throw new LuaError("quad limit");
                for (int i = 4; i <= a.narg(); i++) {
                    if (!(Math.abs(a.checkdouble(i)) < 10000)) throw new LuaError("invalid quad transform");
                }
                return original.invoke(a);
            });
        }
        env.set("animator", animator);
    }

    private void expose(Globals builtin, String name, String names) {
        var table = new LuaTable();
        for (String field : names.split(" ")) table.set(field, builtin.get(name).get(field));
        env.set(name, table);
    }

    private void identifiers(Globals builtin, String name, String... methods) {
        var table = new LuaTable();
        for (String field : methods) {
            var original = builtin.get(name).get(field);
            HmiLua.method(table, field, a -> {
                key(a.arg(2));
                return original.invoke(a);
            });
        }
        env.set(name, table);
    }

    private static String key(LuaValue value) {
        if (value.type() != LuaValue.TSTRING || value.length() > 160) throw new LuaError("expected a short string key");
        return value.checkjstring();
    }

    private static boolean scalar(LuaValue value) {
        return value.isboolean() || value.type() == LuaValue.TNUMBER && Double.isFinite(value.todouble());
    }

    private static void validate(Prototype p) {
        if (p.code.length > 20000 || p.p.length != 0) throw new LuaError("only a single pose chunk is supported");
        for (int instruction : p.code) {
            switch (Lua.GET_OPCODE(instruction)) {
                // Locals, numbers, conditional branches and budgeted numeric loops. No new tables, global writes,
                // nested functions, concatenation, vararg expansion or user-defined metamethods.
                case Lua.OP_MOVE, Lua.OP_LOADK, Lua.OP_LOADKX, Lua.OP_EXTRAARG, Lua.OP_LOADBOOL, Lua.OP_LOADNIL,
                     Lua.OP_GETTABUP, Lua.OP_GETTABLE, Lua.OP_SELF, Lua.OP_ADD, Lua.OP_SUB, Lua.OP_MUL, Lua.OP_DIV,
                     Lua.OP_MOD, Lua.OP_POW, Lua.OP_UNM, Lua.OP_NOT, Lua.OP_EQ, Lua.OP_LT, Lua.OP_LE, Lua.OP_TEST,
                     Lua.OP_TESTSET, Lua.OP_JMP, Lua.OP_CALL, Lua.OP_RETURN, Lua.OP_FORPREP, Lua.OP_FORLOOP -> { }
                default -> throw new LuaError("unsupported operation in local pose script");
            }
        }
    }

    boolean apply(Globals builtin, PoseStack target, HmiModelPose model) {
        if (disabled) return false;
        var temp = target == null ? null : new PoseStack();
        copyFrame(builtin.get("context"), context);
        copyFrame(builtin.get("data"), modelContext);
        pendingModel = model == null ? null : new HmiModelPose();
        if (temp != null) {
            temp.last().set(target.last());
            context.set("matrices", LuaValue.userdataOf(temp));
        } else context.set("matrices", LuaValue.NIL);
        try {
            for (String key : OFFSETS) env.set(key, builtin.get(key));
            quadCost = 0;
            limits.reset();
            chunk.call();
            if (temp != null) {
                if (!temp.last().pose().isFinite() || !temp.last().normal().isFinite()) throw new LuaError("invalid hand pose");
                target.last().set(temp.last());
            }
            if (model != null) model.append(pendingModel);
            state.putAll(pending);
            return true;
        } catch (RuntimeException e) {
            disabled = true;
            warn(label, e.getMessage());
            return false;
        } finally {
            context.set("matrices", LuaValue.NIL);
            pendingModel = null;
            pending.clear();
        }
    }

    private static final String[] OFFSETS = {"xOffset", "yOffset", "zOffset"};
    private static final String[] FRAME_FIELDS = {
            "player", "item", "hand", "bl", "mainHand", "swingProgress", "deltaTime", "equipProgress",
            "mainHandSwingProgress", "offHandSwingProgress", "mainHandSwitchEvent", "offHandSwitchEvent",
            "swingMHand", "swingOHand", "interact", "blockBreaking"
    };

    private static void copyFrame(LuaValue source, LuaTable target) {
        for (String field : FRAME_FIELDS) target.set(field, source.get(field));
    }

    private static void warn(String label, String reason) {
        LoggerFactory.getLogger("OrbitVisual/HoldMyItems").warn("Skipping local HMI script {}: {}", label, reason);
    }

    private static final class Limits extends DebugLib {
        private int remaining;
        private LuaValue[] registers;
        private int[] code;

        void reset() { remaining = 12000; }
        @Override public void onCall(LuaFunction function) {}
        @Override public void onCall(LuaClosure closure, Varargs args, LuaValue[] stack) { registers = stack; code = closure.p.code; }
        @Override public void onReturn() {}
        @Override public String traceback(int level) { return ""; }

        @Override public void onInstruction(int pc, Varargs args, int top) {
            if (--remaining < 0) throw new LuaError("instruction limit");
            int op = Lua.GET_OPCODE(code[pc]);
            // LuaJ strings have a process-wide metatable. Index only explicit tables in this environment.
            if ((op == Lua.OP_GETTABLE || op == Lua.OP_SELF) && !registers[Lua.GETARG_B(code[pc])].istable()) {
                throw new LuaError("only HMI tables can be indexed");
            }
        }
    }
}
