package dev.orbitvisual.hmi;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;

import static dev.orbitvisual.hmi.HmiLua.method;
import static org.luaj.vm2.LuaValue.NONE;
import static org.luaj.vm2.LuaValue.userdataOf;
import static org.luaj.vm2.LuaValue.valueOf;

/** Only the explicitly registered game queries are accessible from the bundled scripts. */
public final class HmiGameApi {
    private static final TagKey<Item> RODS = tag("c", "rods");
    private static final TagKey<Item> TOOLS = tag("c", "tools");
    private static final TagKey<Item> MACES = tag("c", "tools/mace");
    private static final Map<ItemStack, Boolean> translateOverrides = new WeakHashMap<>();
    private static final Map<ItemStack, Boolean> blockOverrides = new WeakHashMap<>();
    private static final Map<ItemStack, Integer> speedOverrides = new WeakHashMap<>();
    private static ItemStack mainRender, offRender;

    private HmiGameApi() {}

    public static void install(LuaTable globals, LuaTable math) {
        translateOverrides.clear();
        blockOverrides.clear();
        speedOverrides.clear();
        resetRenderStacks();
        var players = new LuaTable();
        playerMethods(players);
        globals.set("P", players);
        var stacks = new LuaTable();
        stackMethods(stacks);
        globals.set("I", stacks);
        var items = new LuaTable();
        Map<String, LuaValue> itemCache = new HashMap<>();
        method(items, "get", a -> itemCache.computeIfAbsent(a.arg(2).checkjstring(),
                id -> userdataOf(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)))));
        globals.set("Items", items);
        var tags = new LuaTable();
        tagLookup(tags, "getVanillaTag", "minecraft");
        tagLookup(tags, "getFabricTag", "c");
        globals.set("Tags", tags);
        var sounds = new LuaTable();
        method(sounds, "playSound", a -> {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                String id = switch (a.arg(2).checkjstring()) {
                    case "custom.slashy" -> "orbitvisual:custom.slashy";
                    case "entity.context.player.attack.weak" -> "minecraft:entity.player.attack.weak";
                    case "context.item.armor.equip_leather" -> "minecraft:item.armor.equip_leather";
                    default -> a.arg(2).checkjstring();
                };
                player.playSound(SoundEvent.createVariableRangeEvent(Identifier.parse(id)), (float) a.checkdouble(3), 1);
            }
            return NONE;
        });
        globals.set("S", sounds);
        numericMethods(math);
    }

    private static void numericMethods(LuaTable math) {
        math.set("PI", valueOf((double) (float) Math.PI));
        unary(math, "sin", Math::sin);
        unary(math, "cos", Math::cos);
        unary(math, "floor", Math::floor);
        unary(math, "abs", Math::abs);
        unary(math, "ceil", Math::ceil);
        unary(math, "round", Math::round);
        method(math, "clamp", a -> valueOf(Math.clamp(a.checkdouble(2), a.checkdouble(3), a.checkdouble(4))));
        method(math, "pow", a -> valueOf(Math.pow(a.checkdouble(2), a.checkdouble(3))));
        method(math, "lerp", a -> {
            double start = a.checkdouble(3);
            return valueOf(start + a.checkdouble(2) * (a.checkdouble(4) - start));
        });
    }

    private static void unary(LuaTable math, String name, DoubleUnaryOperator operator) {
        method(math, name, a -> valueOf(operator.applyAsDouble(a.checkdouble(2))));
    }

    private static LocalPlayer player(Varargs a) { return (LocalPlayer) a.checkuserdata(2, LocalPlayer.class); }
    private static ItemStack stack(Varargs a) { return (ItemStack) a.checkuserdata(2, ItemStack.class); }
    private static Item item(Varargs a, int index) { return (Item) a.checkuserdata(index, Item.class); }

    private static void playerMethods(LuaTable p) {
        method(p, "getHealth", a -> valueOf(player(a).getHealth()));
        method(p, "isSneaking", a -> valueOf(player(a).isShiftKeyDown()));
        method(p, "isOnGround", a -> valueOf(player(a).onGround()));
        method(p, "isSwimming", a -> valueOf(player(a).isSwimming()));
        method(p, "isClimbing", a -> valueOf(player(a).onClimbable()));
        method(p, "isCrawling", a -> valueOf(player(a).isVisuallyCrawling()));
        method(p, "isSubmergedInWater", a -> valueOf(player(a).isUnderWater()));
        method(p, "isTouchingWater", a -> valueOf(player(a).isInWater()));
        method(p, "isUsingSpyglass", a -> valueOf(player(a).isScoping()));
        method(p, "isUsingRiptide", a -> valueOf(player(a).isAutoSpinAttack()));
        method(p, "getX", a -> valueOf(player(a).getX()));
        method(p, "getY", a -> valueOf(player(a).getY()));
        method(p, "getZ", a -> valueOf(player(a).getZ()));
        method(p, "getXSpeed", a -> valueOf(player(a).getDeltaMovement().x));
        method(p, "getYSpeed", a -> valueOf(player(a).getDeltaMovement().y));
        method(p, "getZSpeed", a -> valueOf(player(a).getDeltaMovement().z));
        method(p, "getSpeed", a -> valueOf(player(a).getDeltaMovement().length()));
        method(p, "isUsingItem", a -> valueOf(player(a).isUsingItem()));
        method(p, "getYaw", a -> valueOf(player(a).getYHeadRot()));
        method(p, "getPitch", a -> valueOf(player(a).getXRot()));
        method(p, "getMainItem", a -> userdataOf(player(a).getMainHandItem()));
        method(p, "getOffhandItem", a -> userdataOf(player(a).getOffhandItem()));
        method(p, "getActiveHand", a -> userdataOf(player(a).getUsedItemHand()));
        method(p, "getAge", a -> valueOf(player(a).tickCount));
        method(p, "isItemCoolingDown", a -> {
            LocalPlayer owner = (LocalPlayer) a.checkuserdata(3, LocalPlayer.class);
            return valueOf(owner.getCooldowns().isOnCooldown(stack(a)));
        });
        method(p, "getSwingCount", a -> valueOf(HmiSwing.count(player(a))));
        method(p, "getStandingBlock", a -> blockAt(player(a), player(a).blockPosition().below()));
        method(p, "getBlockBelow", a -> blockAt(player(a), player(a).blockPosition().below(1 + a.checkint(3))));
        method(p, "getBlockAbove", a -> blockAt(player(a), player(a).blockPosition().above(2 + a.checkint(3))));
        method(p, "hasVehicle", a -> valueOf(player(a).isPassenger()));
    }

    private static LuaValue blockAt(LocalPlayer player, BlockPos pos) {
        return valueOf(BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(pos).getBlock()).toString());
    }

    private static TagKey<Item> tag(String namespace, String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static void tagLookup(LuaTable tags, String name, String namespace) {
        Map<String, LuaValue> cache = new HashMap<>();
        method(tags, name, a -> cache.computeIfAbsent(a.arg(2).checkjstring(), key -> userdataOf(tag(namespace, key))));
    }

    @SuppressWarnings("unchecked")
    private static TagKey<Item> itemTag(Varargs a) { return (TagKey<Item>) a.checkuserdata(3, TagKey.class); }

    private static void stackMethods(LuaTable i) {
        method(i, "getAttackDamage", a -> valueOf(attackDamage(stack(a))));
        method(i, "isOf", a -> valueOf(stack(a).getItem() == item(a, 3)));
        method(i, "isIn", a -> valueOf(stack(a).typeHolder().is(itemTag(a))));
        method(i, "isEmpty", a -> valueOf(stack(a).isEmpty()));
        method(i, "getUseAction", a -> valueOf(stack(a).getUseAnimation().getSerializedName()));
        method(i, "getName", a -> valueOf(BuiltInRegistries.ITEM.getKey(stack(a).getItem()).toString()));
        method(i, "getActualName", a -> valueOf(stack(a).getHoverName().getString()));
        method(i, "getDefaultStack", a -> userdataOf(item(a, 2).getDefaultInstance()));
        method(i, "isChargedCrossbow", a -> valueOf(CrossbowItem.isCharged(stack(a))));
        method(i, "isBlock", a -> valueOf(Block.byItem(stack(a).getItem()) != Blocks.AIR));
        method(i, "isLantern", a -> valueOf(Block.byItem(stack(a).getItem()) instanceof LanternBlock));
        method(i, "isThrowable", a -> {
            Item item = stack(a).getItem();
            return valueOf(item instanceof SplashPotionItem || item instanceof ProjectileItem);
        });
        method(i, "isEnchanted", a -> valueOf(stack(a).hasFoil()));
        method(i, "isCustomTranslate", a -> valueOf(HmiLua.flag("translateItem", stack(a), false)));
        method(i, "shouldTranslateItem", a -> valueOf(shouldTranslate(stack(a))));
        method(i, "setTranslate", a -> { translateOverrides.put(stack(a), a.checkboolean(3)); return NONE; });
        method(i, "shouldRenderAsBlock", a -> valueOf(renderAsBlock(stack(a))));
        method(i, "setRenderAsBlock", a -> { blockOverrides.put(stack(a), a.checkboolean(3)); return NONE; });
        method(i, "setSwingSpeed", a -> { speedOverrides.put(stack(a), a.checkint(3)); return NONE; });
        method(i, "setMainStack", a -> { mainRender = item(a, 2).getDefaultInstance(); return NONE; });
        method(i, "setOffStack", a -> { offRender = item(a, 2).getDefaultInstance(); return NONE; });
        method(i, "getSpearData", a -> spearData(stack(a)));
    }

    private static float attackDamage(ItemStack item) {
        var modifiers = item.get(DataComponents.ATTRIBUTE_MODIFIERS);
        float result = 0;
        if (modifiers != null) for (var entry : modifiers.modifiers()) {
            if (entry.attribute().equals(Attributes.ATTACK_DAMAGE)) result += (float) entry.modifier().amount();
        }
        return result;
    }

    private static boolean shouldTranslate(ItemStack item) {
        if (Boolean.FALSE.equals(translateOverrides.get(item))) return false;
        var use = item.getUseAnimation();
        if (use == ItemUseAnimation.EAT || use == ItemUseAnimation.DRINK || use == ItemUseAnimation.SPYGLASS) return true;
        var holder = item.typeHolder();
        return use != ItemUseAnimation.BLOCK && !(item.getItem() instanceof FishingRodItem)
                && !holder.is(RODS) && !holder.is(TOOLS) && !holder.is(ItemTags.SWORDS) && !holder.is(MACES)
                && attackDamage(item) <= 0;
    }

    public static boolean renderAsBlock(ItemStack item) {
        if (Block.byItem(item.getItem()) == Blocks.AIR) return false;
        Boolean override = blockOverrides.get(item);
        return override != null ? override : HmiLua.flag("renderAsBlock", item, true);
    }

    public static ItemStack renderStack(boolean mainHand, ItemStack fallback) {
        ItemStack override = mainHand ? mainRender : offRender;
        return override == null || override.isEmpty() ? fallback : override;
    }

    public static void resetRenderStacks() { mainRender = offRender = null; }

    static int swingDuration(ItemStack item) {
        Integer override = speedOverrides.get(item);
        return Math.max(1, override == null ? HmiLua.integer("itemSwingSpeed", item, 10) : override);
    }

    private static LuaTable spearData(ItemStack stack) {
        var result = new LuaTable();
        LocalPlayer player = Minecraft.getInstance().player;
        var weapon = stack.get(DataComponents.KINETIC_WEAPON);
        int elapsed = player == null ? 0 : stack.getUseDuration(player) - (player.getUseItemRemainingTicks() + 1);
        int afterDelay = weapon == null ? 0 : elapsed - weapon.delayTicks();
        result.set("canDamage", valueOf(weapon != null && inWindow(afterDelay, weapon.damageConditions())));
        result.set("canKnockback", valueOf(weapon != null && inWindow(afterDelay, weapon.knockbackConditions())));
        result.set("canDismount", valueOf(weapon != null && inWindow(afterDelay, weapon.dismountConditions())));
        result.set("hitImpact", valueOf(player != null && player.getTicksSinceLastKineticHitFeedback(0) == 1));
        return result;
    }

    private static boolean inWindow(int elapsed, Optional<KineticWeapon.Condition> condition) {
        return elapsed < condition.map(KineticWeapon.Condition::maxDurationTicks).orElse(0);
    }
}
