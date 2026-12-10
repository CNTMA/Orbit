// Distance to a finite twig, not to an infinite line.
float iceSegment(vec2 p, vec2 a, vec2 b) {
    vec2 ab = b - a;
    return length(p - a - ab * clamp(dot(p - a, ab) / dot(ab, ab), 0.0, 1.0));
}

// Fold into one 30-degree sector. One trunk and three generations of twigs
// then form a complete six-arm dendrite, at any orientation on the surface.
float snowCrystal(vec2 plane, float footprint, float spacing, float size, float density, vec2 offset) {
    if (density <= 0.0) return 0.0;
    vec2 grid = plane * spacing + offset;
    ivec2 mask = ivec2(int(4096.0 * spacing) - 1);
    vec3 seed = wetHash((ivec2(floor(grid)) & mask) + ivec2(257, 107));
    if (seed.z > density) return 0.0;
    float radius = mix(0.13, 0.37, size) * (0.78 + 0.22 * seed.x);
    float pixel = footprint * spacing / radius;
    if (pixel > 0.42) return 0.0;
    vec2 p = (fract(grid) - mix(vec2(0.39), vec2(0.61), seed.xy)) / radius;
    if (dot(p, p) > 1.25) return 0.0;
    float rotation = seed.y * 1.047198;
    float sine = sin(rotation), cosine = cos(rotation);
    p = abs(mat2(cosine, sine, -sine, cosine) * p);
    if (p.y > p.x * 0.577350) {
        p = vec2(dot(p, vec2(0.5, 0.866025)), abs(dot(p, vec2(-0.866025, 0.5))));
    }
    float trunk = iceSegment(p, vec2(0), vec2(1.0, 0)) - mix(0.041, 0.012, min(p.x, 1.0));
    float inner = iceSegment(p, vec2(0.24, 0), vec2(0.44, 0.295)) - 0.027;
    float middle = iceSegment(p, vec2(0.51, 0), vec2(0.70, 0.248)) - 0.024;
    float tip = iceSegment(p, vec2(0.744, 0), vec2(0.877, 0.176)) - 0.018;
    float barb = iceSegment(p, vec2(0.37, 0.192), vec2(0.51, 0.216)) - 0.017;
    float core = max(p.x, dot(p, vec2(0.866025, 0.5))) - 0.112;
    float dist = min(core, min(trunk, min(inner, min(middle, min(tip, barb)))));
    float aa = max(0.006, pixel * 0.60);
    return (1.0 - smoothstep(-aa, aa, dist)) * (1.0 - smoothstep(0.14, 0.42, pixel));
}

// Feather ice originates at pane corners. Side stems get shorter along the
// curved central vein and carry a second, finer set of crystalline needles.
float windowFern(vec2 uv, vec2 block, float footprint, float size) {
    vec2 corner = step(vec2(0.5), uv);
    vec2 p = mix(uv, 1.0 - uv, corner);
    vec3 seed = wetHash((ivec2(floor(block)) & ivec2(4095)) * 2 + ivec2(corner));
    float angle = 0.45 + 0.62 * seed.y;
    vec2 axis = vec2(cos(angle), sin(angle));
    float along = dot(p, axis);
    float across = dot(p, vec2(-axis.y, axis.x));
    float lengthFern = mix(0.28, 0.60, size) * (0.77 + 0.37 * seed.x);
    if (along > lengthFern + 0.08) return 0.0;
    across += 0.027 * sin(11.0 * along + seed.z * 3.0) - 0.027 * sin(seed.z * 3.0);
    float tapered = max(0.0, 1.0 - along / lengthFern);
    float ribs = 15.0 + 5.0 * seed.y;
    float node = floor((along - abs(across) * 0.65) * ribs + 0.5) / ribs;
    vec2 twig = vec2(along - node, abs(across));
    float span = 0.018 + 0.132 * max(0.0, 1.0 - node / lengthFern);
    vec2 stem = vec2(0.54, 0.84) * span;
    float trunk = abs(across) - 0.0035 - 0.0040 * tapered;
    float rib = iceSegment(twig, vec2(0), stem) - (0.002 + 0.003 * tapered);
    float barb = iceSegment(twig, stem * 0.55, stem * 0.55 + vec2(0.029, 0.010) * tapered + 0.0001)
               - (0.0015 + 0.0015 * tapered);
    float aa = max(0.001, footprint * 0.62);
    return (1.0 - smoothstep(-aa, aa, min(trunk, min(rib, barb))))
         * (1.0 - smoothstep(lengthFern - 0.035, lengthFern + 0.025, along))
         * (1.0 - smoothstep(0.023, 0.095, footprint));
}

float snowSpark(vec2 plane, float footprint, vec3 view) {
    float scale = 10.0;
    vec2 grid = plane * scale;
    vec3 seed = wetHash(ivec2(floor(grid)) & ivec2(4095));
    if (seed.z <= 0.66) return 0.0;
    vec2 d = fract(grid) - (0.26 + 0.48 * seed.xy);
    float pixel = min(0.7, footprint * scale);
    float radius = 0.045 + 0.062 * seed.x;
    float width2 = radius * radius + pixel * pixel * 0.19;
    float glint = exp(-dot(d, d) / width2) * radius * radius / width2;
    float phase = SnowStyle.z * (0.7 + seed.x * 0.37) + 32.0 * seed.y + dot(view, vec3(3.1, 1.7, 2.4));
    float flash = smoothstep(0.74, 0.985, sin(phase));
    return glint * flash * smoothstep(0.66, 0.92, seed.z) * (1.0 - smoothstep(0.035, 0.080, footprint));
}

// A warped vein carries rows of side branches. Each branch has its own reach,
// spacing and fine needles; the diffuse deposit still reads at a distance
// where the individual ice fibres become smaller than a pixel.
vec2 rimeFeather(vec2 p, float footprint, float drift, float clump, float grain) {
    vec2 along = vec2(p.x + 0.5 * p.y, p.y - 0.5 * p.x);
    along += vec2(0.30 * clump, 0.69 * drift + 0.25 * clump);
    float v = along.y * 2.0;
    float stem = abs(fract(v) - 0.5) * 0.5;
    float u = along.x - stem * (0.50 + 0.65 * clump) + 0.018 * (grain - 0.5);
    float rib = u * 19.0;
    vec3 seed = wetHash(ivec2(int(floor(rib)), int(floor(v))) & ivec2(4095));
    float edge = abs(fract(rib) - (0.38 + seed.x * 0.24));
    float reach = (0.033 + 0.155 * clump) * (0.46 + 0.80 * seed.y);
    float span = 1.0 - smoothstep(reach * 0.53, reach, stem);
    float blur = min(0.48, max(0.015, footprint * 11.0));
    float filament = (1.0 - smoothstep(0.025, 0.11 + blur, edge)) * span;
    float fineEdge = abs(fract(rib * 2.0 + stem * 29.0 + seed.x) - 0.5);
    float barbs = (1.0 - smoothstep(0.035, 0.13 + blur, fineEdge)) * span
                * (1.0 - smoothstep(0.17, 0.40, edge));
    float core = exp(-stem * stem / 0.000040);
    float detail = 1.0 - smoothstep(0.014, 0.054, footprint);
    float halo = exp(-stem * stem / (0.003 + 0.008 * clump));
    return vec2((0.42 * core + filament * 0.63 + 0.40 * barbs) * detail, halo);
}

vec4 snowBlock(vec4 base, vec3 incident, SurfaceFrame frame, bool glass, vec2 paneUv) {
    float up = smoothstep(0.15, 0.95, frame.normal.y);
    float side = mix(0.34, 1.0, smoothstep(-0.95, -0.02, frame.normal.y)) * SnowStyle.x;
    float coverage = SnowFilm.x * mix(side, 1.0, up) * mix(0.48, 1.0, frame.exposed);
    if (coverage <= 0.001) return base;
    vec2 p = frame.plane;
    float footprint = max(frame.footprint, frame.lod * 0.15);
    float drift = wetNoise(p * 0.5 + vec2(2.7, 17.4), ivec2(2048));
    float clump = wetNoise(p * 2.0 + vec2(9.4, 6.7) + drift, ivec2(8192));
    float grain = 0.5;
    if (footprint < 0.065) {
        grain = wetNoise(p * 16.0 + vec2(6.8, 3.1), ivec2(65536));
        grain = mix(grain, 0.5, smoothstep(0.018, 0.065, footprint));
    }
    float ridge = 0.57 * drift + 0.31 * clump + 0.12 * grain;
    float threshold = mix(0.77, 0.29, SnowFilm.x);
    float bank = smoothstep(threshold - 0.055, threshold + 0.064, ridge);
    float growthFront = 1.0 - smoothstep(0.012, 0.14, abs(ridge - threshold - 0.020));
    float cap = 1.0 - smoothstep(0.032, 0.13 + 0.17 * clump, 1.0 - fract(p.y));
    float crest = cap * (1.0 - up) * smoothstep(0.25, 0.61, 0.65 * drift + 0.35 * grain);

    float density = SnowFilm.y;
    float crystals = 0.0;
    if (density > 0.0 && footprint < 0.12) {
        vec2 icePlane = glass ? p : p + vec2(clump - 0.5, drift - 0.5) * vec2(0.53, 0.34);
        crystals = snowCrystal(icePlane, footprint, 1.0, SnowFilm.z, density, vec2(0.20, 0.48));
        float second = max(0.0, 1.0 - frame.lod * 2.0);
        if (second > 0.0) crystals = max(crystals, 0.73 * second * snowCrystal(icePlane, footprint, 2.0, SnowFilm.z,
                                                                              density * 0.69, vec2(0.63, 0.17)));
    }
    vec3 tint = SnowTint.rgb;
    float lighting = clamp(max(incident.r, max(incident.g, incident.b)), 0.030, 1.05);
    vec3 shadow = mix(tint * 0.72, vec3(0.61, 0.68, 0.77), 0.15);
    vec3 snow = mix(shadow, mix(tint, vec3(1.0), 0.54), 0.40 + 0.38 * up + 0.22 * grain);
    snow *= lighting * (0.89 + 0.11 * clump);
    vec3 ice = mix(tint, vec3(1.0), 0.68) * lighting;
    float powder = coverage * (0.08 + bank * mix(0.48, 0.84, up) + 0.46 * crest);
    float ink = crystals;
    if (glass) {
        vec2 edge = min(paneUv, 1.0 - paneUv);
        float border = 1.0 - smoothstep(0.015, 0.13 + 0.17 * drift, min(edge.x, edge.y));
        float fern = density > 0.0 && footprint < 0.095 ? windowFern(paneUv, p, footprint, SnowFilm.z) * smoothstep(0.0, 0.17, density) : 0.0;
        ink = max(fern, crystals * (0.51 + 0.49 * border));
        powder = coverage * border * (0.16 + 0.65 * bank + 0.24 * grain);
        #ifdef ALPHA_CUTOUT
        // Clear glass has fully transparent texels between its painted frame.
        // Reveal only the ice needles and the granular frost along the rim.
        if (base.a < ALPHA_CUTOUT) {
            float frost = coverage * (ink + border * smoothstep(0.64, 0.89, grain) * (0.4 + 0.53 * bank));
            if (frost < 0.12) return base;
            base.a = max(base.a, ALPHA_CUTOUT + 0.01);
            base.rgb = mix(shadow * lighting, ice, smoothstep(0.12, 0.60, frost));
        }
        #endif
    } else if (frame.lod < 1.0) {
        vec2 feather = rimeFeather(p, footprint, drift, clump, grain);
        // Dendrites grow through the transition between damp stone and frost.
        // Different portions of one arm enter or disappear under the powder.
        float erosion = wetNoise(p * 8.0 + vec2(52.4, 20.3), ivec2(32768));
        float islands = smoothstep(0.29, 0.68, 0.64 * clump + 0.36 * erosion);
        float growth = (0.10 + 0.89 * growthFront) * (0.23 + 0.77 * islands);
        float submerged = smoothstep(0.25, 0.69, 0.62 * erosion + 0.38 * grain);
        float shards = crystals * growth * (0.09 + 0.63 * submerged) * (0.28 + 0.72 * feather.y);
        float fibres = feather.x * growth * (0.49 + 0.51 * density) * (0.54 + 0.46 * grain);
        powder += coverage * (0.075 * feather.y * growth * (1.0 - frame.lod) + 0.13 * fibres);
        ink = shards * 0.65 + fibres * 0.90;
    }
    // At full coverage the broad deposits still transmit some stone grain.
    base.rgb = mix(base.rgb, snow, clamp(powder, 0.0, 0.92));
    float line = clamp(ink * coverage * 1.66, 0.0, 0.97);
    base.rgb = mix(base.rgb, ice, line);
    if (SnowFilm.w > 0.0 && footprint < 0.08) {
        float flash = snowSpark(p, footprint, frame.view);
        base.rgb += mix(tint, vec3(1.0), 0.69) * flash * coverage * SnowFilm.w
                  * (0.38 + 0.62 * bank + 0.28 * ink) * lighting * 1.72;
    }
    return base;
}

vec4 weatherBlock(vec4 color, vec3 albedo, vec3 incident, vec4 point, int glassSprite, vec2 uv) {
    SurfaceFrame frame = surfaceFrame(point);
    if (Film.x > 0.0) color.rgb = wetBlock(color.rgb, albedo, frame);
    if (SnowStyle.y > 0.5 && SnowFilm.x > 0.0) {
        vec2 paneUv = vec2(-1.0);
        bool glass = false;
        if (glassSprite >= 0) {
            vec4 bounds = GlassBounds[glassSprite];
            paneUv = (uv - bounds.xy) / max(bounds.zw - bounds.xy, vec2(1e-8));
            glass = all(greaterThanEqual(paneUv, vec2(-0.001))) && all(lessThanEqual(paneUv, vec2(1.001)));
        }
        color = snowBlock(color, incident, frame, glass, paneUv);
    }
    return color;
}
