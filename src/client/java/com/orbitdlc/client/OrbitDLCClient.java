package com.orbitdlc.client;

import com.orbitdlc.client.config.OrbitProfiles;
import com.orbitdlc.client.cosmetics.CSKnives;
import com.orbitdlc.client.discord.DiscordRPC;
import com.orbitdlc.client.module.ModuleManager;
import com.orbitdlc.client.module.misc.Animations;
import com.orbitdlc.client.module.misc.AspectRatio;
import com.orbitdlc.client.module.misc.NoRender;
import com.orbitdlc.client.module.misc.Optimization;
import com.orbitdlc.client.module.misc.Theme;
import com.orbitdlc.client.module.movement.JumpCircles;
import com.orbitdlc.client.module.movement.Sprint;
import com.orbitdlc.client.module.visual.MaceSmash;
import com.orbitdlc.client.module.visual.KillEffect;
import com.orbitdlc.client.module.movement.MovementParticles;
import com.orbitdlc.client.module.movement.Trail;
import com.orbitdlc.client.module.player.ChinaHat;
import com.orbitdlc.client.module.player.ShaderHand;
import com.orbitdlc.client.module.player.Skin;
import com.orbitdlc.client.module.player.SwingAnimations;
import com.orbitdlc.client.module.player.Viewmodel;
import com.orbitdlc.client.module.utility.UtilityModules;
import com.orbitdlc.client.module.visual.BadTrip;
import com.orbitdlc.client.module.visual.Beautiful;
import com.orbitdlc.client.module.visual.Bloom;
import com.orbitdlc.client.module.visual.ExtraVisuals;
import com.orbitdlc.client.module.visual.MotionBlur;
import com.orbitdlc.client.module.visual.ShaderCrystal;
import com.orbitdlc.client.module.visual.VisualModules;
import com.orbitdlc.client.module.world.Ambience;
import com.orbitdlc.client.module.world.BlockOverlay;
import com.orbitdlc.client.module.world.Clouds;
import com.orbitdlc.client.module.world.Nebula;
import com.orbitdlc.client.module.world.CustomFog;
import com.orbitdlc.client.module.world.RealisticSky;
import com.orbitdlc.client.module.world.Snow;
import com.orbitdlc.client.module.world.ShaderSky;
import com.orbitdlc.client.module.world.lyrics.WorldLyrics;
import com.orbitdlc.client.social.OrbitBadges;
import com.orbitdlc.client.social.OrbitFriends;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ClickGuiShortcut;
import com.orbitdlc.client.ui.GlassBackdrop;
import com.orbitdlc.client.ui.MainMenu;
import com.orbitdlc.client.ui.account.LocalAccounts;
import com.orbitdlc.client.ui.hud.GuiHud;
import com.orbitdlc.client.ui.hud.HudDrag;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import com.orbitdlc.client.module.combat.Aura;
import com.orbitdlc.client.module.combat.Aim;
import com.orbitdlc.client.module.combat.TriggerBot;
import com.orbitdlc.client.module.movement.AirStuck;
import com.orbitdlc.client.module.movement.AutoTool;
import com.orbitdlc.client.module.movement.Fly;
import com.orbitdlc.client.module.movement.Freecam;
import com.orbitdlc.client.module.movement.NoFall;
import net.minecraft.client.Minecraft;
import com.orbitdlc.client.module.player.AutoFish;
import com.orbitdlc.client.module.player.AutoTotem;
import com.orbitdlc.client.module.player.ChatFilter;
import com.orbitdlc.client.module.player.FakeLags;
import com.orbitdlc.client.module.player.FastLoad;
import com.orbitdlc.client.module.visual.ThirdPerson;
import com.orbitdlc.client.module.world.Macros;
import com.orbitdlc.client.module.world.ModuleBinds;

public final class OrbitDLCClient implements ClientModInitializer {
    private final ModuleManager modules = new ModuleManager();

    @Override
    public void onInitializeClient() {
        DiscordRPC.init();
        GlassBackdrop.init();
        modules.register(KillEffect.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(KillEffect.INSTANCE::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> KillEffect.INSTANCE.close());
        modules.register(MaceSmash.INSTANCE);
        MaceSmash.INSTANCE.register();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MaceSmash.INSTANCE.close());
        modules.register(Sprint.INSTANCE);
        modules.register(JumpCircles.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(JumpCircles.INSTANCE::tick);
        VisualModules.registerShader(modules);
        modules.register(WorldLyrics.INSTANCE);
        WorldLyrics.INSTANCE.register();
        ClientTickEvents.END_CLIENT_TICK.register(WorldLyrics.INSTANCE::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> WorldLyrics.INSTANCE.stop());
        ExtraVisuals.register(modules);
        UtilityModules.register(modules);
        modules.register(Ambience.INSTANCE);
        ShaderSky.init();
        modules.register(ShaderSky.INSTANCE);
        modules.register(Snow.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Snow.INSTANCE.close());
        modules.register(RealisticSky.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> RealisticSky.INSTANCE.close());
        modules.register(Nebula.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Nebula.INSTANCE.close());
        modules.register(Clouds.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Clouds.INSTANCE.close());
        modules.register(ShaderHand.INSTANCE);
        modules.register(ShaderCrystal.INSTANCE);
        modules.register(BlockOverlay.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BlockOverlay.INSTANCE.close());
        modules.register(ChinaHat.INSTANCE);
        modules.register(Skin.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ShaderCrystal.INSTANCE.close());
        modules.register(Beautiful.INSTANCE);
        modules.register(Bloom.INSTANCE);
        modules.register(BadTrip.INSTANCE);
        BadTrip.registerHud();
        ClientTickEvents.END_CLIENT_TICK.register(BadTrip.INSTANCE::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BadTrip.INSTANCE.stop());
        modules.register(MotionBlur.INSTANCE);
        modules.register(Trail.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(Trail.INSTANCE::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Trail.INSTANCE.close());
        modules.register(Animations.INSTANCE);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Bloom.INSTANCE.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MotionBlur.INSTANCE.close());
        modules.register(CustomFog.INSTANCE);
        modules.register(NoRender.INSTANCE);
        modules.register(Viewmodel.INSTANCE);
        modules.register(CSKnives.INSTANCE);
        CSKnives.INSTANCE.register();
        ClientTickEvents.END_CLIENT_TICK.register(CSKnives.INSTANCE::tick);
        modules.register(SwingAnimations.INSTANCE);
        modules.register(Optimization.INSTANCE);
        modules.register(AspectRatio.INSTANCE);
        modules.register(Theme.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(Optimization.INSTANCE::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> CustomFog.INSTANCE.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Beautiful.INSTANCE.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ShaderHand.INSTANCE.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ShaderSky.INSTANCE.close());
        var openGui = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
                new net.minecraft.client.KeyMapping("key.orbitdlc.gui", com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT, net.minecraft.client.KeyMapping.Category.MISC));
        var guiHud = new GuiHud();
        modules.register(guiHud);
        guiHud.registerHud();
        HudDrag.register(guiHud);
        OrbitBadges.register();
        OrbitFriends.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.gui.screen() != null
                    && client.gui.screen().getClass() == net.minecraft.client.gui.screens.TitleScreen.class) {
                client.gui.setScreen(new MainMenu(modules, openGui));
            }
            while (openGui.consumeClick()) {
                var screen = client.gui.screen();
                if (screen instanceof ClickGui gui) {
                    gui.onClose();
                } else if (screen == null || screen instanceof MainMenu) {
                    ClickGuiShortcut.open(client, modules, screen, openGui);
                }
            }
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            LocalAccounts.load(client.getUser());
            var options = client.options;
            VisualModules.registerOptions(modules, options);
            modules.register(new com.orbitdlc.client.module.OptionModule<>("fullbright", com.orbitdlc.client.module.Category.VISUALS, "Maximum vanilla brightness", options.gamma(), 1.0));
            modules.register(new com.orbitdlc.client.module.OptionModule<>("no_vignette", com.orbitdlc.client.module.Category.VISUALS, "Remove dark screen edges", options.vignette(), false));
            modules.register(new com.orbitdlc.client.module.OptionModule<>("no_damage_tilt", com.orbitdlc.client.module.Category.VISUALS, "Keep the camera level when taking damage", options.damageTiltStrength(), 0.0));
            modules.register(new com.orbitdlc.client.module.OptionModule<>("steady_view", com.orbitdlc.client.module.Category.VISUALS, "Disable walking camera bob", options.bobView(), false));
            OrbitProfiles.loadSession(modules);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> OrbitProfiles.saveSession(modules));
        var particleModules = java.util.List.of(
                new MovementParticles("jump_particles", MovementParticles.Trigger.JUMP, ParticleTypes.END_ROD),
                new MovementParticles("landing_particles", MovementParticles.Trigger.LAND, ParticleTypes.CLOUD),
                new MovementParticles("particle_trails", MovementParticles.Trigger.TRAIL, ParticleTypes.WAX_ON)
        );
        particleModules.forEach(modules::register);
        ClientTickEvents.END_CLIENT_TICK.register(client -> particleModules.forEach(module -> module.tick(client)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> particleModules.forEach(module -> module.tick(client)));
        modules.register(Aura.INSTANCE);
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            Aura.INSTANCE.tick(client);
        });
        modules.register(AutoTotem.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(AutoTotem.INSTANCE::tick);
        modules.register(Sprint.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(Sprint.INSTANCE::tick);
        modules.register(ThirdPerson.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(ThirdPerson.INSTANCE::tick);
        modules.register(TriggerBot.INSTANCE);
        ClientTickEvents.START_CLIENT_TICK.register(TriggerBot.INSTANCE::tick);
        modules.register(Aim.INSTANCE);
        ClientTickEvents.START_CLIENT_TICK.register(Aim.INSTANCE::tick);
        modules.register(AutoTool.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            AutoTool.INSTANCE.tick(mc);
            FakeLags.INSTANCE.tick(mc);
            Freecam.INSTANCE.tick(mc);
            NoFall.INSTANCE.tick(mc);
            Fly.INSTANCE.tick(mc);
            AirStuck.INSTANCE.tick(mc);
            AutoFish.INSTANCE.tick(mc);

        });
        modules.register(FastLoad.INSTANCE);
        ClientTickEvents.END_CLIENT_TICK.register(FastLoad.INSTANCE::tick);
        modules.register(FakeLags.INSTANCE);
        modules.register(ChatFilter.INSTANCE);
        modules.register(Freecam.INSTANCE);
        ModuleBinds.INSTANCE.tick(Minecraft.getInstance());
        Macros.INSTANCE.tick(Minecraft.getInstance());
        modules.register(NoFall.INSTANCE);
        modules.register(Fly.INSTANCE);
        modules.register(AirStuck.INSTANCE);
        modules.register(AutoFish.INSTANCE);
    }
}
