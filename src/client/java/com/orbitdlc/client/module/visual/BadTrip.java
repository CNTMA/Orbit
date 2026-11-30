package com.orbitdlc.client.module.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Pose;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;

import java.awt.Color;
import java.io.BufferedInputStream;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;

public final class BadTrip extends Module {
    public static final BadTrip INSTANCE = new BadTrip();
    private static final double BEAT_SECONDS = 0.52;
    /** Decoded 16-bit PCM, ready to be handed to OpenAL on the game thread. */
    private record Pcm(byte[] data, int channels, int rate) {}

    private long started;
    private long playbackRequest;
    private Pcm pending;
    private int source;
    private int buffer;

    private BadTrip() { super("bad_trip", Category.VISUALS); }

    @Override public String description() { return "Squash and dance effect with shifting rainbows and looping music."; }

    public static void registerHud() {
        HudElementRegistry.addLast(OrbitDLC.id("bad_trip"), (graphics, delta) -> INSTANCE.drawRainbow(graphics));
    }

    public void tick(Minecraft client) {
        if (!isEnabled() || client.level == null) {
            stop();
            return;
        }
        if (started == 0) {
            started = System.nanoTime();
            long request = nextPlaybackRequest();
            Thread.ofVirtual().start(() -> decodeMusic(request));
        }
        Pcm ready = takePending();
        if (ready != null) play(ready);
    }

    private synchronized long nextPlaybackRequest() { return ++playbackRequest; }

    private synchronized Pcm takePending() {
        Pcm ready = pending;
        pending = null;
        return ready;
    }

    /**
     * Only decodes the wav into plain PCM (javax.sound decoding needs no sound device, so it works
     * the same on Linux and Windows). The sound itself is played through Minecraft's own OpenAL.
     */
    private void decodeMusic(long request) {
        try (var resource = BadTrip.class.getResourceAsStream("/assets/orbitdlc/sounds/bad_trip/loop.wav")) {
            if (resource == null) throw new java.io.FileNotFoundException("BadTrip loop.wav");
            try (var raw = AudioSystem.getAudioInputStream(new BufferedInputStream(resource))) {
                var base = raw.getFormat();
                if (base.getChannels() < 1 || base.getChannels() > 2) {
                    throw new IllegalArgumentException("BadTrip needs a mono or stereo wav");
                }
                var pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, base.getSampleRate(), 16,
                        base.getChannels(), base.getChannels() * 2, base.getSampleRate(), false);
                try (var decoded = AudioSystem.getAudioInputStream(pcm, raw)) {
                    var data = new Pcm(decoded.readAllBytes(), base.getChannels(), Math.round(base.getSampleRate()));
                    synchronized (this) {
                        if (request == playbackRequest) pending = data;
                    }
                }
            }
        } catch (Exception error) {
            OrbitDLC.LOGGER.warn("BadTrip audio could not be decoded", error);
        }
    }

    /** Game thread only: the OpenAL context belongs to it. */
    private void play(Pcm pcm) {
        try {
            release();
            ByteBuffer bytes = BufferUtils.createByteBuffer(pcm.data().length);
            bytes.put(pcm.data()).flip();
            buffer = AL10.alGenBuffers();
            AL10.alBufferData(buffer, pcm.channels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16,
                    bytes, pcm.rate());
            source = AL10.alGenSources();
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcei(source, AL10.AL_LOOPING, AL10.AL_TRUE);
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE); // plays at the listener, not in the world
            AL10.alSourcef(source, AL10.AL_GAIN, 0.5f);
            AL10.alSourcePlay(source);
            int code = AL10.alGetError();
            if (code != AL10.AL_NO_ERROR) throw new IllegalStateException("OpenAL error " + code);
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("BadTrip audio could not play", error);
            release();
        }
    }

    private void release() {
        try {
            if (source != 0) {
                AL10.alSourceStop(source);
                AL10.alDeleteSources(source);
            }
            if (buffer != 0) AL10.alDeleteBuffers(buffer);
        } catch (RuntimeException ignored) {
            // no sound context any more (e.g. the game is closing)
        } finally {
            source = 0;
            buffer = 0;
        }
    }

    @Override protected void onDisable() { stop(); }

    public synchronized void stop() {
        if (started == 0) return;
        playbackRequest++;
        pending = null;
        release();
        started = 0;
    }

    public static void dance(LivingEntityRenderState state, PoseStack pose) {
        if (INSTANCE.started == 0 || state.deathTime > 0 || state.hasPose(Pose.SLEEPING)) return;
        double beat = INSTANCE.seconds() / BEAT_SECONDS * Math.TAU;
        double phase = beat + (state.x + state.z) * 0.15;
        float sway = (float) Math.sin(phase * 0.5);
        float pulse = (float) (0.5 + 0.5 * Math.cos(phase));
        pose.translate(sway * 0.12f, (1f - pulse) * 0.2f, 0f);
        pose.rotateDegrees(Axis.YP, sway * 32f);
        pose.rotateDegrees(Axis.ZP, sway * 16f);
        pose.scale(1.13f + pulse * 0.30f, 0.78f - pulse * 0.38f, 1.13f + pulse * 0.22f);
    }

    private void drawRainbow(GuiGraphicsExtractor graphics) {
        if (started == 0) return;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float hue = (float) ((seconds() * 0.15) % 1.0);
        for (int i = 0; i < 16; i++) {
            int top = height * i / 16;
            int bottom = height * (i + 1) / 16;
            if (bottom > top) graphics.fillGradient(0, top, width, bottom,
                    rainbow(hue + i / 16f), rainbow(hue + (i + 1) / 16f));
        }
    }

    private static int rainbow(float hue) {
        return 0x58000000 | (Color.HSBtoRGB(hue, 0.85f, 1f) & 0xFFFFFF);
    }

    private double seconds() { return (System.nanoTime() - started) / 1_000_000_000.0; }
}