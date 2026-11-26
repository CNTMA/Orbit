package com.orbitdlc.client.module.utility.reallyworld;

import com.google.gson.JsonObject;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.mixin.server.RWHelperBossBars;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class RWHelper extends Module {
    private enum Option {
        CLOSE_MENU("Close server menu"),
        CHAT_FILTER("Filter prohibited words"),
        ANTI_FISHING("Anti-rod at spawn"),
        MENTION_SOUND("Nickname mention sound"),
        ITEM_COOLDOWNS("Special item cooldowns"),
        TRAP_TIMER("Trap action bar timer"),
        ITEM_RADIUS("Show item range"),
        IN_WALL_OVERLAY("Hide in-wall overlay");

        final String label;

        Option(String label) { this.label = label; }
    }

    public static final RWHelper INSTANCE = new RWHelper();
    static final String TRAP = "trapka";
    private static final String MENU_MARKER = "ꈁꀀꈂꌁꈂꀁ§0ꈃꄀ";
    private static final SoundEvent MENTION = SoundEvent.createVariableRangeEvent(OrbitDLC.id("rw.chat_mention"));
    private static final SystemToast.SystemToastId COOLDOWN_TOAST = new SystemToast.SystemToastId(2500);
    private static final Map<String, Integer> DURATIONS = Map.ofEntries(
            Map.entry("sphere_order", 60), Map.entry("sphere_air", 90), Map.entry("sphere_chaos", 120),
            Map.entry("sphere_dirt", 90), Map.entry("sphere_light", 120), Map.entry("sphere_water", 120),
            Map.entry("ogorodnik", 30), Map.entry("ogorod_skull", 30), Map.entry("god_skull", 90),
            Map.entry("pegas_head", 180), Map.entry("anti_elytra", 1800), Map.entry("dark_pulse", 180),
            Map.entry(TRAP, 60));

    private final EnumSet<Option> options = EnumSet.complementOf(EnumSet.of(Option.MENTION_SOUND));
    private final Map<String, Long> cooldowns = new HashMap<>();
    private ClientLevel level;
    private LocalPlayer player;
    private boolean wasCrouching;
    private int previousTrapCount = -1;
    private Component previousTrapName;
    private long lastInventoryAction;
    private long lastScreen;
    private int displayedTrapSeconds;
    private String lastOutgoing;
    private long lastOutgoingAt;
    private long lastMention;

    private RWHelper() { super("rw_helper", Category.UTILITIES); }

    public static void registerChat() {
        ClientSendMessageEvents.ALLOW_CHAT.register(INSTANCE::allowMessage);
        ClientSendMessageEvents.ALLOW_COMMAND.register(INSTANCE::allowMessage);
        ClientSendMessageEvents.CHAT.register(INSTANCE::rememberMessage);
        ClientSendMessageEvents.COMMAND.register(INSTANCE::rememberMessage);
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, receptionTime) -> {
            var client = Minecraft.getInstance();
            if (sender == null || !sender.id().equals(client.getUser().getProfileId())) {
                INSTANCE.onMention(client, message);
            }
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) INSTANCE.onMention(Minecraft.getInstance(), message);
        });
    }

    @Override
    public String description() { return "Adds ReallyWorld chat, cooldown and item range utilities."; }

    @Override
    public JsonObject saveSettings() {
        var settings = super.saveSettings();
        for (var option : Option.values()) settings.addProperty(option.name(), options.contains(option));
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        for (var option : Option.values()) {
            boolean enabled = settings.has(option.name()) ? settings.get(option.name()).getAsBoolean()
                    : option != Option.MENTION_SOUND;
            if (enabled) options.add(option);
            else options.remove(option);
        }
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("RW Helper", parent) {
            @Override
            protected void init() {
                var choices = Option.values();
                choices(Arrays.stream(choices).map(option -> option.label).toList(),
                        index -> options.contains(choices[index]), index -> {
                            if (!options.remove(choices[index])) options.add(choices[index]);
                        });
            }
        };
    }

    public static boolean hidesInWallOverlay() { return INSTANCE.active(Option.IN_WALL_OVERLAY); }

    public static boolean closesMenu(Minecraft client, Component title) {
        if (!INSTANCE.active(Option.CLOSE_MENU) || client.player == null || client.player.tickCount >= 100) {
            return false;
        }
        String text = title.getString();
        return text.contains(MENU_MARKER) || text.contains(ChatFormatting.stripFormatting(MENU_MARKER));
    }

    public static boolean blocksFishingPull(Minecraft client) {
        if (!INSTANCE.active(Option.ANTI_FISHING) || client.player == null || client.level == null
                || !client.level.dimension().identifier().toString().equals("minecraft:world_spawn")) {
            return false;
        }
        return ((RWHelperBossBars) client.gui.hud.getBossOverlay())
                .orbitdlc$bossEvents().values().stream().noneMatch(event -> {
                    String name = event.getName().getString().toLowerCase(Locale.ROOT);
                    return name.contains("pvp") || name.contains("пвп") || name.contains("дуэль");
                });
    }

    public static void trackInventoryPacket(Packet<?> packet) {
        if (!INSTANCE.active(Option.ITEM_COOLDOWNS)) return;
        if (packet instanceof ServerboundPlayerActionPacket action) {
            switch (action.getAction()) {
                case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> { }
                default -> { return; }
            }
        } else if (!(packet instanceof ServerboundContainerClickPacket
                || packet instanceof ServerboundSetCreativeModeSlotPacket)) {
            return;
        }
        INSTANCE.lastInventoryAction = System.currentTimeMillis();
    }

    private boolean active(Option option) { return isEnabled() && options.contains(option); }

    private boolean allowMessage(String message) {
        if (!active(Option.CHAT_FILTER) || !RWHelperChat.containsProhibitedWord(message)) return true;
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(
                Component.literal("RW Helper: Заблокировано сообщение с упоминанием запрещенных слов"));
        return false;
    }

    private void rememberMessage(String message) {
        if (!active(Option.MENTION_SOUND)) return;
        lastOutgoing = message.toLowerCase(Locale.ROOT).strip();
        lastOutgoingAt = System.currentTimeMillis();
    }

    private void onMention(Minecraft client, Component message) {
        if (!active(Option.MENTION_SOUND) || client.player == null) return;
        String text = message.getString().toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (lastOutgoing != null && !lastOutgoing.isEmpty() && now - lastOutgoingAt < 3000
                && text.contains(lastOutgoing)) {
            lastOutgoing = null;
            return;
        }
        if (now - lastMention < 400 || !text.contains(client.getUser().getName().toLowerCase(Locale.ROOT))) return;
        lastMention = now;
        client.getSoundManager().play(SimpleSoundInstance.forUI(MENTION, 1.0f));
    }

    static String itemId(ItemStack stack) {
        var custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return "";
        var tag = custom.copyTag();
        return tag.getString("rw_unicitem:id").orElseGet(() -> tag.getStringOr("rw_item:id", ""));
    }

    boolean showsRange() { return active(Option.ITEM_RADIUS); }

    boolean onCooldown(String id) {
        return active(Option.ITEM_COOLDOWNS) && cooldowns.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    public void tick(Minecraft client) {
        if (!isEnabled()) return;
        if (level != client.level || player != client.player) {
            reset();
            level = client.level;
            player = client.player;
        }
        if (player == null || level == null) return;
        boolean crouching = player.isShiftKeyDown();
        if (!active(Option.ITEM_COOLDOWNS)) {
            wasCrouching = crouching;
            previousTrapCount = -1;
            displayedTrapSeconds = 0;
            return;
        }
        long now = System.currentTimeMillis();
        if (crouching && !wasCrouching) {
            var item = player.getOffhandItem();
            String id = itemId(item);
            if (!TRAP.equals(id) && DURATIONS.containsKey(id) && !onCooldown(id)) {
                startCooldown(client, id, item.getHoverName(), now);
            }
        }
        wasCrouching = crouching;
        trackTrap(client, now);
    }

    private void trackTrap(Minecraft client, long now) {
        var inventory = player.getInventory();
        int traps = 0;
        Component trapName = null;
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            var item = inventory.getItem(index);
            if (!TRAP.equals(itemId(item))) continue;
            traps += item.getCount();
            if (trapName == null) trapName = item.getHoverName();
        }
        if (client.gui.screen() != null) lastScreen = now;
        // A consumed trap looks like an inventory decrement. Exclude recent clicks and drops.
        if (previousTrapCount > traps && now - lastScreen >= 500 && now - lastInventoryAction >= 500
                && !onCooldown(TRAP)) {
            startCooldown(client, TRAP, trapName != null ? trapName : previousTrapName, now);
        }
        previousTrapCount = traps;
        previousTrapName = trapName;

        long remaining = Math.max(0L, cooldowns.getOrDefault(TRAP, 0L) - now);
        int seconds = (int) ((remaining + 999) / 1000);
        if (active(Option.TRAP_TIMER) && seconds > 0 && seconds != displayedTrapSeconds) {
            client.gui.hud.setOverlayMessage(Component.literal("✦ Ловушка • ")
                    .append(Component.literal(durationText(seconds)).withColor(0x82C882)), false);
        }
        displayedTrapSeconds = active(Option.TRAP_TIMER) ? seconds : 0;
    }

    private void startCooldown(Minecraft client, String id, Component item, long now) {
        int seconds = DURATIONS.get(id);
        cooldowns.put(id, now + seconds * 1000L);
        SystemToast.add(client.gui.toastManager(), COOLDOWN_TOAST,
                item == null ? Component.literal(id) : item,
                Component.literal("⏱ " + durationText(seconds)).withColor(0x82C882));
    }

    private static String durationText(int seconds) {
        if (seconds < 60) return seconds + "с";
        int remainder = seconds % 60;
        return seconds / 60 + "м" + (remainder == 0 ? "" : " " + remainder + "с");
    }

    @Override
    protected void onDisable() { reset(); }

    private void reset() {
        level = null;
        player = null;
        wasCrouching = false;
        previousTrapCount = -1;
        previousTrapName = null;
        lastInventoryAction = 0;
        lastScreen = 0;
        displayedTrapSeconds = 0;
        lastOutgoing = null;
        lastOutgoingAt = 0;
        lastMention = 0;
        cooldowns.clear();
    }
}
