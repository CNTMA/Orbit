package dev.orbitvisual;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.Minecraft;
import dev.orbitvisual.cosmetic.CosmeticsRenderer;
import dev.orbitvisual.hmi.HmiResourcePacks;
import dev.orbitvisual.gui.ClickGui;
import dev.orbitvisual.gui.FrozenClickGui;
import dev.orbitvisual.gui.HudOverlay;
import dev.orbitvisual.gui.OrbitGraphics;
import dev.orbitvisual.module.AmbienceModule;
import dev.orbitvisual.module.AnimationsModule;
import dev.orbitvisual.module.BeautifulModule;
import dev.orbitvisual.module.BeautifulRenderer;
import dev.orbitvisual.module.Cosmetics;
import dev.orbitvisual.module.ConfigProfiles;
import dev.orbitvisual.module.HudModule;
import dev.orbitvisual.module.HoldMyItemsModule;
import dev.orbitvisual.module.JumCirclesModule;
import dev.orbitvisual.module.OptimizationModule;
import dev.orbitvisual.module.PvPTweaksModule;
import dev.orbitvisual.module.RainModule;
import dev.orbitvisual.module.RainRenderer;
import dev.orbitvisual.module.ShaderHandsModule;
import dev.orbitvisual.module.ShaderHandsRenderer;
import dev.orbitvisual.module.ShaderSkyModule;
import dev.orbitvisual.module.ShaderSkyRenderer;
import dev.orbitvisual.module.SnowModule;
import dev.orbitvisual.module.SnowRenderer;
import dev.orbitvisual.module.TargetHudModule;
import dev.orbitvisual.module.TargetHudRenderer;
import dev.orbitvisual.module.HitboxesModule;
import dev.orbitvisual.module.HitboxesRenderer;
import dev.orbitvisual.module.NameTagsModule;
import dev.orbitvisual.module.NameTagsRenderer;
import dev.orbitvisual.module.ThemeModule;
import dev.orbitvisual.module.TrailsModule;
import dev.orbitvisual.module.TrailsRenderer;
import dev.orbitvisual.module.CubesModule;
import dev.orbitvisual.module.CubesRenderer;
import dev.orbitvisual.module.KillEffectModule;
import dev.orbitvisual.module.SwingAnimationsModule;
import dev.orbitvisual.module.KillEffectRenderer;
import dev.orbitvisual.module.TotemEffectModule;
import dev.orbitvisual.module.TotemEffectRenderer;
import dev.orbitvisual.module.VisualModule;
import dev.orbitvisual.module.ViewmodelModule;
import dev.orbitvisual.module.VolumetricFog;
import dev.orbitvisual.module.WetWorldModule;
import dev.orbitvisual.module.WetWorldRenderer;
import dev.orbitvisual.module.WorldParticlesModule;
import dev.orbitvisual.module.WorldParticlesRenderer;
import dev.orbitvisual.module.FTHelperModule;
import dev.orbitvisual.module.CheaterRadarModule;
import dev.orbitvisual.module.DiscordRpcModule;
import dev.orbitvisual.module.WorldLyricsModule;
import dev.orbitvisual.lyrics.WorldLyricsRenderer;
import dev.orbitvisual.module.FTHelperRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class OrbitVisual implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("OrbitVisual");
    private static KeyMapping menu;
    private static KeyMapping inspect;
    private static AmbienceModule ambience;
    private static AnimationsModule animations;
    private static RainModule rain;
    private static HudModule hud;
    private static ShaderHandsModule shaderHands;
    private static HoldMyItemsModule holdMyItems;
    private static ShaderSkyModule shaderSky;
    private static WetWorldModule wetWorld;
    private static SnowModule snow;
    private static TargetHudModule targetHud;
    private static HitboxesModule hitboxes;
    private static NameTagsModule nameTags;
    private static JumCirclesModule jumCircles;
    private static WorldParticlesModule worldParticles;
    private static TrailsModule trails;
    private static CubesModule cubes;
    private static KillEffectModule killEffect;
    private static SwingAnimationsModule swingAnimations;
    private static TotemEffectModule totemEffect;
    private static ViewmodelModule viewmodel;
    private static BeautifulModule beautiful;
    private static PvPTweaksModule pvpTweaks;
    private static FTHelperModule ftHelper;
    private static CheaterRadarModule cheaterRadar;
    private static OptimizationModule optimization;
    private static DiscordRpcModule discordRpc;
    private static WorldLyricsModule worldLyrics;
    private static Cosmetics cosmetics;
    private static ConfigCommands configCommands;
    private static ThemeModule theme;
    private static List<VisualModule> modules = List.of();

    @Override
    public void onInitializeClient() {
        HmiResourcePacks.initialize();
        OrbitGraphics.initialize();
        FrozenClickGui.initialize();
        VolumetricFog.initialize();
        RainRenderer.initialize();
        ShaderHandsRenderer.initialize();
        ShaderSkyRenderer.initialize();
        WetWorldRenderer.initialize();
        SnowRenderer.initialize();
        TargetHudRenderer.initialize();
        WorldParticlesRenderer.initialize();
        FTHelperRenderer.initialize();
        BeautifulRenderer.initialize();
        var config = FabricLoader.getInstance().getConfigDir();
        ambience = new AmbienceModule(config.resolve("orbitvisual.properties"));
        animations = new AnimationsModule(config.resolve("orbitvisual-animations.properties"));
        rain = new RainModule(config.resolve("orbitvisual-rain.properties"));
        hud = new HudModule(config.resolve("orbitvisual-hud.properties"));
        theme = new ThemeModule(config.resolve("orbitvisual-theme.properties"));
        shaderHands = new ShaderHandsModule(config.resolve("orbitvisual-shader-hands.properties"));
        holdMyItems = new HoldMyItemsModule(config.resolve("orbitvisual-hold-my-items.properties"));
        shaderSky = new ShaderSkyModule(config.resolve("orbitvisual-shader-sky.properties"));
        wetWorld = new WetWorldModule(config.resolve("orbitvisual-wet-world.properties"));
        snow = new SnowModule(config.resolve("orbitvisual-snow.properties"));
        targetHud = new TargetHudModule(config.resolve("orbitvisual-target-hud.properties"));
        hitboxes = new HitboxesModule(config.resolve("orbitvisual-hitboxes.properties"));
        HitboxesRenderer.initialize(hitboxes);
        nameTags = new NameTagsModule(config.resolve("orbitvisual-name-tags.properties"));
        NameTagsRenderer.initialize();
        jumCircles = new JumCirclesModule(config.resolve("orbitvisual-jum-circles.properties"));
        worldParticles = new WorldParticlesModule(config.resolve("orbitvisual-world-particles.properties"));
        trails = new TrailsModule(config.resolve("orbitvisual-trails.properties"));
        TrailsRenderer.initialize(trails);
        cubes = new CubesModule(config.resolve("orbitvisual-cubes.properties"));
        CubesRenderer.initialize(cubes);
        killEffect = new KillEffectModule(config.resolve("orbitvisual-kill-effect.properties"));
        KillEffectRenderer.initialize(killEffect);
        swingAnimations = new SwingAnimationsModule(config.resolve("orbitvisual-swing-animations.properties"));
        totemEffect = new TotemEffectModule(config.resolve("orbitvisual-totem-effect.properties"));
        TotemEffectRenderer.initialize(totemEffect);
        viewmodel = new ViewmodelModule(config.resolve("orbitvisual-viewmodel.properties"));
        beautiful = new BeautifulModule(config.resolve("orbitvisual-beautiful.properties"));
        pvpTweaks = new PvPTweaksModule(config.resolve("orbitvisual-pvp-tweaks.properties"));
        ftHelper = new FTHelperModule(config.resolve("orbitvisual-ft-helper.properties"));
        cheaterRadar = new CheaterRadarModule(config.resolve("orbitvisual-cheater-radar.properties"));
        optimization = new OptimizationModule(config.resolve("orbitvisual-optimization.properties"));
        discordRpc = new DiscordRpcModule(config.resolve("orbitvisual-discord.properties"));
        worldLyrics = new WorldLyricsModule(config.resolve("orbitvisual-world-lyrics.properties"));
        WorldLyricsRenderer.initialize(worldLyrics);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> worldLyrics.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> discordRpc.close());
        cosmetics = new Cosmetics(config.resolve("orbitvisual-cosmetics.properties"));
        CosmeticsRenderer.initialize();
        modules = List.of(ambience, animations, rain, hud, shaderHands, shaderSky, wetWorld, snow, targetHud, hitboxes, nameTags, jumCircles,
                holdMyItems, worldParticles, trails, cubes, killEffect, swingAnimations, totemEffect, viewmodel, beautiful, pvpTweaks, ftHelper, cheaterRadar, optimization, theme, discordRpc, worldLyrics);
        var profileModules = new ArrayList<>(modules);
        profileModules.add(cosmetics);
        Path profiles = net.minecraft.util.Util.getPlatform() == net.minecraft.util.Util.OS.WINDOWS
                ? Path.of("C:/Orbit/config") : FabricLoader.getInstance().getGameDir().resolve("Orbit/config");
        configCommands = new ConfigCommands(new ConfigProfiles(profiles, profileModules));
        var controls = KeyMapping.Category.register(id("controls"));
        menu = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.orbitvisual.menu", InputConstants.KEY_RSHIFT, controls));
        inspect = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.orbitvisual.inspect", InputConstants.KEY_J, controls));
        HudOverlay.initialize();
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("hud"), HudOverlay::extract);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            targetHud.tick(client);
            jumCircles.tick(client);
            cheaterRadar.tick(client);
            discordRpc.tick(client);
            worldLyrics.tick();
            while (menu.consumeClick()) {
                if (client.gui.screen() == null && client.gui.overlay() == null && client.player != null) {
                    client.gui.setScreen(clickGui(null));
                }
            }
        });
    }

    public static ClickGui clickGui(net.minecraft.client.gui.screens.Screen parent) {
        return new ClickGui(ambience, animations, rain, hud, shaderHands, shaderSky, wetWorld, snow, targetHud, hitboxes, nameTags, jumCircles,
                holdMyItems, worldParticles, trails, cubes, killEffect, swingAnimations, totemEffect, viewmodel, beautiful, pvpTweaks, ftHelper, cheaterRadar, optimization, discordRpc, worldLyrics, theme, cosmetics, menu, parent);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("orbitvisual", path);
    }

    public static AmbienceModule ambience() {
        return ambience;
    }

    public static RainModule rain() { return rain; }
    public static AnimationsModule animations() { return animations; }
    public static KillEffectModule killEffect() { return killEffect; }
    public static TotemEffectModule totemEffect() { return totemEffect; }
    public static SwingAnimationsModule swingAnimations() { return swingAnimations; }
    public static CheaterRadarModule cheaterRadar() { return cheaterRadar; }

    public static HudModule hud() { return hud; }

    public static ShaderHandsModule shaderHands() { return shaderHands; }
    public static HoldMyItemsModule holdMyItems() { return holdMyItems; }

    public static ShaderSkyModule shaderSky() { return shaderSky; }

    public static boolean fastGraphics() {
        var client = Minecraft.getInstance();
        return client != null && client.options != null && client.options.graphicsPreset().get() == GraphicsPreset.FAST;
    }

    public static WetWorldModule wetWorld() { return wetWorld; }
    public static SnowModule snow() { return snow; }
    public static TargetHudModule targetHud() { return targetHud; }
    public static HitboxesModule hitboxes() { return hitboxes; }
    public static NameTagsModule nameTags() { return nameTags; }
    public static JumCirclesModule jumCircles() { return jumCircles; }
    public static WorldParticlesModule worldParticles() { return worldParticles; }
    public static ViewmodelModule viewmodel() { return viewmodel; }
    public static BeautifulModule beautiful() { return beautiful; }
    public static PvPTweaksModule pvpTweaks() { return pvpTweaks; }
    public static FTHelperModule ftHelper() { return ftHelper; }
    public static OptimizationModule optimization() { return optimization; }

    public static Cosmetics cosmetics() { return cosmetics; }
    public static ConfigCommands configCommands() { return configCommands; }

    public static ThemeModule theme() { return theme; }

    public static List<VisualModule> modules() { return modules; }

    public static KeyMapping menuKey() {
        return menu;
    }

    public static KeyMapping inspectKey() { return inspect; }
}
