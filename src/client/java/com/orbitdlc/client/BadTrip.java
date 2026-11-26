package com.orbitdlc.client;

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
import org.lwjgl.openal.AL10;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import java.awt.Color;
import java.io.BufferedInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class BadTrip extends Module {
    static final BadTrip INSTANCE = new BadTrip();
    private static final double BEAT_SECONDS = 0.52;
    /** About -6 dB, same as before. */
    private static final float MUSIC_GAIN = 0.5f;

    /** Decoded 16-bit PCM audio waiting to be uploaded to OpenAL on the game thread. */
    private record Pcm(ByteBuffer data, int format, int rate) {}

    private long started;
    private long playbackRequest;
    private Pcm pending;
    private int musicSource;
    private int musicBuffer;

    private BadTrip() { super("bad_trip", Category.VISUALS); }

    @Override public String description() { return "Squash and dance effect with shifting rainbows and looping music."; }

    static void registerHud() {
        HudElementRegistry.addLast(OrbitDLC.id("bad_trip"), (graphics, delta) -> INSTANCE.drawRainbow(graphics));
    }

    void tick(Minecraft client) {
        if (!isEnabled() || client.level == null) {
            stop();
            return;
        }
        if (started == 0) {
            started = System.nanoTime();
            long request = nextPlaybackRequest();
            Thread.ofVirtual().start(() -> decodeMusic(request));
        }
        uploadMusic();
    }

    private synchronized long nextPlaybackRequest() { return ++playbackRequest; }

    /**
     * Runs on a background thread: only decodes the wav file to 16-bit PCM.
     * Playback goes through Minecraft's own OpenAL, which works on Linux, Windows and macOS
     * (javax.sound often has no usable output on Linux).
     */
    private void decodeMusic(long request) {
        try (var resource = BadTrip.class.getResourceAsStream("/assets/orbitdlc/sounds/bad_trip/loop.wav")) {
            if (resource == null) throw new java.io.FileNotFoundException("BadTrip loop.wav");
            try (var source = AudioSystem.getAudioInputStream(new BufferedInputStream(resource))) {
                AudioFormat in = source.getFormat();
                int channels = in.getChannels();
                if (channels < 1 || channels > 2) {
                    throw new IllegalArgumentException("Unsupported channel count: " + channels);
                }
                AudioFormat out = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, in.getSampleRate(), 16,
                        channels, channels * 2, in.getSampleRate(), false);
                byte[] bytes;
                try (var pcm = AudioSystem.getAudioInputStream(out, source)) {
                    bytes = pcm.readAllBytes();
                }
                ByteBuffer data = ByteBuffer.allocateDirect(bytes.length).order(ByteOrder.nativeOrder());
                data.put(bytes).flip();
                Pcm result = new Pcm(data, channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16,
                        Math.round(in.getSampleRate()));
                synchronized (this) {
                    if (request == playbackRequest) pending = result;
                }
            }
        } catch (Exception error) {
            OrbitDLC.LOGGER.warn("BadTrip audio could not be decoded", error);
        }
    }

    /** Game thread: creates the OpenAL source once the audio is decoded and starts the loop. */
    private synchronized void uploadMusic() {
        Pcm pcm = pending;
        if (pcm == null) return;
        pending = null;
        AL10.alGetError(); // clear old errors
        int buffer = AL10.alGenBuffers();
        int source = AL10.alGenSources();
        AL10.alBufferData(buffer, pcm.format(), pcm.data(), pcm.rate());
        AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
        AL10.alSourcei(source, AL10.AL_LOOPING, AL10.AL_TRUE);
        AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(source, AL10.AL_POSITION, 0f, 0f, 0f);
        AL10.alSourcef(source, AL10.AL_GAIN, MUSIC_GAIN);
        AL10.alSourcePlay(source);
        int error = AL10.alGetError();
        if (error != AL10.AL_NO_ERROR) {
            OrbitDLC.LOGGER.warn("BadTrip OpenAL error {}", error);
            AL10.alDeleteSources(source);
            AL10.alDeleteBuffers(buffer);
            return;
        }
        musicSource = source;
        musicBuffer = buffer;
    }

    @Override protected void onDisable() { stop(); }

    synchronized void stop() {
        if (started == 0) return;
        playbackRequest++;
        pending = null;
        if (musicSource != 0) {
            AL10.alSourceStop(musicSource);
            AL10.alDeleteSources(musicSource);
            musicSource = 0;
        }
        if (musicBuffer != 0) {
            AL10.alDeleteBuffers(musicBuffer);
            musicBuffer = 0;
        }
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