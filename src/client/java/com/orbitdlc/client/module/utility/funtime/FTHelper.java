package com.orbitdlc.client.module.utility.funtime;

import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.google.gson.JsonObject;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.mixin.server.FTHelperTabAccess;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.utility.funtime.FTStructureSounds.Kind;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.ui.OrbitTheme;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class FTHelper extends Module {
    enum Option {
        TRAP("Трапка"), PLAST("Пласт"), DISORIENTATION("Дезориентация"), DUST("Явная пыль"),
        SNOWBALL("Снежок заморозки"), DRILL("Бур"), TRAP_TIMER("Таймер трапки"),
        DRAGON_ZONE("Драконья зона"), PLAST_TIMER("Таймер пласта"), STRUCTURE_CARD("Карточка на структуре"),
        ANARCHY_WARNING("Предупреждения анархии"), THEME_COLOR("Цвет темы");

        final String label;

        Option(String label) { this.label = label; }
    }

    public static final FTHelper INSTANCE = new FTHelper();
    private static final int DEFAULT_TRAP_COLOR = 0xFFFF5555;
    private static final int DEFAULT_PLAST_COLOR = 0xFF55FF55;
    private static final int WHITE = 0xFFFFFFFF;
    private static final Pattern ANARCHY = Pattern.compile("Анархия\\s*-\\s*([0-9]{1,3})(?![0-9])");
    private static final Set<String> FUNTIME_DOMAINS = Set.of("funtime.su", "funtime.sh", "funtime.me", "funtime.dev");
    private static final Set<Integer> RESTRICTED_ANARCHIES = Set.of(106, 107, 212, 213, 214, 308, 309);
    private static final SystemToast.SystemToastId WARNING = new SystemToast.SystemToastId(5000);

    private final EnumSet<Option> options = EnumSet.complementOf(EnumSet.of(Option.DRAGON_ZONE));
    private final FTStructureSounds sounds = new FTStructureSounds();
    private final UseTracker trap = new UseTracker(Kind.TRAP, Items.NETHERITE_SCRAP);
    private final UseTracker plast = new UseTracker(Kind.PLAST, Items.DRIED_KELP);
    private final List<Timer> timers = new ArrayList<>();
    private final Matrix4f projection = new Matrix4f();
    private final Vector4f clip = new Vector4f();
    private ClientLevel level;
    private LocalPlayer player;
    private int notifiedAnarchy = -1;
    private int timerDistance = 32;
    private int lineWidthHalves = 5;
    private int trapColor = DEFAULT_TRAP_COLOR;
    private int plastColor = DEFAULT_PLAST_COLOR;
    private int previewColor = WHITE;

    private FTHelper() { super("ft_helper", Category.UTILITIES); }

    public static void registerRendering() {
        LevelRenderEvents.COLLECT_SUBMITS.register(FTHelperRender::submit);
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, OrbitDLC.id("ft_helper"),
                (graphics, delta) -> INSTANCE.drawTimers(graphics));
    }

    @Override
    public String description() { return "Previews FunTime item effects and tracks trap and plast timers."; }

    boolean shows(Option option) { return isEnabled() && options.contains(option); }

    int previewColor() { return shows(Option.THEME_COLOR) ? OrbitTheme.accent() : previewColor; }
    float lineWidth() { return lineWidthHalves / 2f; }

    @Override
    public JsonObject saveSettings() {
        var settings = super.saveSettings();
        for (var option : Option.values()) settings.addProperty(option.name(), options.contains(option));
        settings.addProperty("timerDistance", timerDistance);
        settings.addProperty("lineWidthHalves", lineWidthHalves);
        settings.addProperty("trapColor", trapColor);
        settings.addProperty("plastColor", plastColor);
        settings.addProperty("previewColor", previewColor);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        for (var option : Option.values()) {
            options.remove(option);
            if (settings.has(option.name()) ? settings.get(option.name()).getAsBoolean() : option != Option.DRAGON_ZONE) {
                options.add(option);
            }
        }
        timerDistance = Math.clamp(setting(settings, "timerDistance", 32), 8, 64);
        lineWidthHalves = Math.clamp(setting(settings, "lineWidthHalves", 5), 1, 20);
        trapColor = setting(settings, "trapColor", DEFAULT_TRAP_COLOR) | 0xFF000000;
        plastColor = setting(settings, "plastColor", DEFAULT_PLAST_COLOR) | 0xFF000000;
        previewColor = setting(settings, "previewColor", WHITE) | 0xFF000000;
    }

    private static int setting(JsonObject settings, String name, int fallback) {
        return settings.has(name) ? settings.get(name).getAsInt() : fallback;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("FT Helper", parent) {
            @Override
            protected void init() {
                var choices = Option.values();
                int offset = choicesAt(Arrays.stream(choices).map(option -> option.label).toList(),
                        index -> options.contains(choices[index]), index -> {
                            if (!options.remove(choices[index])) options.add(choices[index]);
                        }, 0);
                slider("Дальность карточек", " бл.", offset, 8, 64,
                        () -> timerDistance, value -> timerDistance = value);
                slider("Толщина траектории", offset + 24, 1, 20,
                        () -> lineWidthHalves, value -> lineWidthHalves = value,
                        value -> String.format(Locale.ROOT, "%.1f px", value / 2.0));
                color("Трапка", offset + 48, () -> trapColor, value -> trapColor = value);
                color("Пласт", offset + 120, () -> plastColor, value -> plastColor = value);
                color("Зона", offset + 192, () -> previewColor, value -> previewColor = value);
            }

            private void color(String name, int offset, java.util.function.IntSupplier get,
                               java.util.function.IntConsumer set) {
                String[] channels = {"R", "G", "B"};
                for (int channel = 0; channel < channels.length; channel++) {
                    int shift = (2 - channel) * 8;
                    slider(name + " " + channels[channel], "", offset + channel * 24, 0, 255,
                            () -> (get.getAsInt() >>> shift) & 255,
                            value -> set.accept((get.getAsInt() & ~(255 << shift)) | (value << shift)));
                }
            }
        };
    }

    public static void onSound(ClientboundSoundPacket packet) {
        var helper = INSTANCE;
        var client = Minecraft.getInstance();
        if (client.player == null || !(helper.shows(Option.TRAP_TIMER) || helper.shows(Option.PLAST_TIMER))) return;
        helper.updateWorld(client);
        helper.sounds.hear(packet, client.player.position(), System.currentTimeMillis());
    }

    public void tick(Minecraft client) {
        if (!isEnabled()) return;
        updateWorld(client);
        if (level == null || player == null) return;
        warnAnarchy(client);
        long now = System.currentTimeMillis();
        boolean trapTimer = shows(Option.TRAP_TIMER);
        boolean plastTimer = shows(Option.PLAST_TIMER);
        if (trapTimer) trap.tick(player, now);
        else trap.reset();
        if (plastTimer) plast.tick(player, now);
        else plast.reset();
        timers.removeIf(timer -> timer.end <= now || (timer.kind == Kind.TRAP ? !trapTimer : !plastTimer));
        if (!trapTimer && !plastTimer) {
            sounds.clear();
            return;
        }
        sounds.tick(now, level.players());
        for (var timer : timers) {
            if (timer.anchor != null || now - timer.started > 1200) continue;
            var placement = sounds.takePlacement(timer.kind, timer.origin, timer.started, now);
            if (placement == null) continue;
            timer.anchor(placement);
        }
    }

    private void updateWorld(Minecraft client) {
        if (level == client.level && player == client.player) return;
        reset();
        level = client.level;
        player = client.player;
    }

    private void warnAnarchy(Minecraft client) {
        if (!shows(Option.ANARCHY_WARNING)) {
            notifiedAnarchy = -1;
            return;
        }
        var server = client.getCurrentServer();
        if (server == null) return;
        String host = server.ip.split(":", 2)[0].strip().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        if (FUNTIME_DOMAINS.stream().noneMatch(domain -> host.equals(domain) || host.endsWith("." + domain))) return;
        var header = ((FTHelperTabAccess) client.gui.hud.getTabList()).orbitdlc$header();
        if (header == null) return;
        var match = ANARCHY.matcher(ChatFormatting.stripFormatting(header.getString()));
        int anarchy = match.find() ? Integer.parseInt(match.group(1)) : -1;
        if (anarchy == notifiedAnarchy) return;
        notifiedAnarchy = anarchy;
        if (!RESTRICTED_ANARCHIES.contains(anarchy)) return;
        var text = Component.literal("На этой анархии не работают спец. предметы");
        SystemToast.add(client.gui.toastManager(), WARNING, Component.literal("FT Helper"), text);
        client.gui.hud.getChat().addClientSystemMessage(text);
    }

    private void drawTimers(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (!isEnabled() || client.player == null || client.level == null || timers.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (shows(Option.STRUCTURE_CARD)) drawCards(graphics, client, now);
        int y = graphics.guiHeight() - 68;
        for (var timer : timers) {
            if (timer.end <= now) continue;
            var line = Component.literal(timer.name + " закончится через ")
                    .append(Component.literal(timeText(timer.end - now)).withColor(0x55FFFF));
            graphics.centeredText(client.font, line, graphics.guiWidth() / 2, y, WHITE);
            y -= 11;
        }
    }

    private void drawCards(GuiGraphicsExtractor graphics, Minecraft client, long now) {
        var camera = client.gameRenderer.mainCamera();
        camera.getViewRotationProjectionMatrix(projection);
        var position = client.player.position();
        double limit = timerDistance * timerDistance;
        var inRange = timers.stream().filter(timer -> timer.anchor != null && timer.end > now
                        && timer.anchor.distanceToSqr(position) <= limit)
                .sorted(Comparator.comparingDouble((Timer timer) -> timer.anchor.distanceToSqr(position)).reversed())
                .toList();
        for (var timer : inRange) {
            var offset = timer.anchor.subtract(camera.position());
            projection.transform(clip.set((float) offset.x, (float) offset.y, (float) offset.z, 1));
            if (clip.w <= 0.001f || Math.abs(clip.x) >= clip.w || Math.abs(clip.y) >= clip.w) continue;
            int x = Math.round((0.5f + 0.5f * clip.x / clip.w) * graphics.guiWidth());
            int y = Math.round((0.5f - 0.5f * clip.y / clip.w) * graphics.guiHeight());
            String remaining = timeText(timer.end - now);
            int color = timer.kind == Kind.TRAP ? trapColor : plastColor;
            int width = Math.max(client.font.width(timer.name), client.font.width(remaining)) + 14;
            int left = x - width / 2;
            RoundedRectRenderState.submit(graphics, left, y - 13, width, 27, 5, 0xDD19171D);
            graphics.centeredText(client.font, timer.name, x, y - 10, WHITE);
            graphics.centeredText(client.font, remaining, x, y, color);
            int progress = (int) ((width - 10) * (timer.end - now) / (timer.end - timer.started));
            graphics.fill(left + 5, y + 10, left + 5 + progress, y + 11, color);
        }
    }

    private static String timeText(long remaining) {
        return String.format(Locale.ROOT, "%.1f сек.", remaining / 1000.0);
    }

    @Override
    protected void onDisable() { reset(); }

    private void reset() {
        level = null;
        player = null;
        notifiedAnarchy = -1;
        timers.clear();
        sounds.clear();
        trap.reset();
        plast.reset();
    }

    private static final class Timer {
        final Kind kind;
        final long started;
        final Vec3 origin;
        final float yaw;
        final float pitch;
        long end;
        String name;
        Vec3 anchor;

        Timer(Kind kind, LocalPlayer player, long started, boolean dragon) {
            this.kind = kind;
            this.started = started;
            origin = player.position();
            yaw = player.getYRot();
            pitch = player.getXRot();
            int seconds = kind == Kind.TRAP ? (dragon ? 30 : 15) : (Math.abs(pitch) > 45 ? 60 : 20);
            end = started + seconds * 1000L;
            name = kind == Kind.TRAP ? (dragon ? "Драконья трапка" : "Трапка")
                    : (Math.abs(pitch) > 45 ? "Горизонтальный пласт" : "Вертикальный пласт");
        }

        void anchor(FTStructureSounds.Placement placement) {
            anchor = Vec3.atBottomCenterOf(placement.block()).add(0, 0.4, 0);
            if (kind == Kind.PLAST) {
                if (Math.abs(pitch) > 45) anchor = anchor.add(0, pitch < 0 ? 4 : -2, 0);
                else anchor = anchor.add(Vec3.directionFromRotation(0, yaw).scale(2));
            } else if (placement.kind() == Kind.TRAP && placement.seconds() == 30) {
                name = "Драконья трапка";
                end = started + 30_000;
            }
        }
    }

    private final class UseTracker {
        private static final int CONFIRMATION_TICKS = 4;
        private final Kind kind;
        private final Item item;
        private int previousCount = -1;
        private int ticksSinceConsumption = CONFIRMATION_TICKS + 1;
        private int pendingTicks;
        private boolean wasCooling;
        private Timer pending;
        private ItemStack cooldownStack = ItemStack.EMPTY;

        UseTracker(Kind kind, Item item) {
            this.kind = kind;
            this.item = item;
        }

        void tick(LocalPlayer player, long now) {
            int count = 0;
            var inventory = player.getInventory();
            var cooldowns = player.getCooldowns();
            boolean cooling = cooldowns.isOnCooldown(item.getDefaultInstance())
                    || (!cooldownStack.isEmpty() && cooldowns.isOnCooldown(cooldownStack));
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                var stack = inventory.getItem(slot);
                if (!stack.is(item)) continue;
                count += stack.getCount();
                cooling |= cooldowns.isOnCooldown(stack);
            }
            var held = player.getMainHandItem().is(item) ? player.getMainHandItem() : player.getOffhandItem();
            if (held.is(item) && !ItemStack.isSameItemSameComponents(held, cooldownStack)) {
                cooldownStack = held.copyWithCount(1);
            }
            boolean consumed = previousCount > 0 && count == previousCount - 1;
            ticksSinceConsumption = consumed ? 0 : Math.min(ticksSinceConsumption + 1, CONFIRMATION_TICKS + 1);
            // The server can apply its cooldown before or after the item count changes.
            if (previousCount >= 0 && cooling && !wasCooling) {
                pending = new Timer(kind, player, now, sounds.recentGrowl(now));
                pendingTicks = CONFIRMATION_TICKS + 1;
            }
            if (pending != null && ticksSinceConsumption <= CONFIRMATION_TICKS) {
                timers.add(pending);
                pending = null;
            } else if (pending != null && --pendingTicks == 0) {
                pending = null;
            }
            previousCount = count;
            wasCooling = cooling;
        }

        void reset() {
            previousCount = -1;
            ticksSinceConsumption = CONFIRMATION_TICKS + 1;
            pendingTicks = 0;
            wasCooling = false;
            pending = null;
            cooldownStack = ItemStack.EMPTY;
        }
    }
}
