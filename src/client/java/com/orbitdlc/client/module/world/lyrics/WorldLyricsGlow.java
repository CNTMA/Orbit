package com.orbitdlc.client.module.world.lyrics;

final class WorldLyricsGlow {
    private WorldLyricsGlow() {}

    static void packMasks(int[] pixels, int width, int height) {
        var core = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) core[i] = pixels[i] >>> 24;

        // Repeated separable box filters approximate a Gaussian without hard copies of the glyph.
        int[] near = blur(core, width, height, 2, 3, 3);
        int[] far = blur(near, width, height, 5, 6, 7);
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (core[i] << 24) | (near[i] << 16) | (far[i] << 8);
        }
    }

    private static int[] blur(int[] source, int width, int height, int... radii) {
        var horizontal = new int[source.length];
        var vertical = new int[source.length];
        for (int radius : radii) {
            pass(source, horizontal, height, width, width, 1, radius);
            pass(horizontal, vertical, width, height, 1, width, radius);
            source = vertical;
        }
        return vertical;
    }

    private static void pass(int[] input, int[] output, int lines, int length, int lineStride, int stride, int radius) {
        int kernel = 2 * radius + 1;
        for (int line = 0; line < lines; line++) {
            int start = line * lineStride;
            int sum = 0;
            for (int i = 0; i <= radius && i < length; i++) sum += input[start + i * stride];
            for (int i = 0; i < length; i++) {
                output[start + i * stride] = (sum + radius) / kernel;
                int departing = i - radius;
                int entering = i + radius + 1;
                if (departing >= 0) sum -= input[start + departing * stride];
                if (entering < length) sum += input[start + entering * stride];
            }
        }
    }
}
