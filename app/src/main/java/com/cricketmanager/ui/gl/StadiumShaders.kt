package com.cricketmanager.ui.gl

object StadiumShaders {

    // Procedural mowed-turf + Blinn-Phong floodlight specular + bounce scuff ripple + atmospheric fog
    const val TURF_VERT = """#version 300 es
uniform mat4 uMvp;
layout(location = 0) in vec3 aPos;
out vec3 vWorldPos;
void main() {
    vWorldPos = aPos;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val TURF_FRAG = """#version 300 es
precision highp float;
in vec3 vWorldPos;
uniform float uTime;
uniform float uRadius;
uniform float uRain;
uniform float uPitchWear;
uniform vec3 uRopeColor;
uniform vec3 uCamPos;
uniform vec2 uBouncePos;
uniform vec3 uFogColor;
out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    float r = length(p) / uRadius;
    if (r > 1.15) discard;

    // Outside boundary apron
    if (r > 1.02) {
        float stripe = step(0.5, fract(atan(p.y, p.x) * 6.0 + uTime * 0.12));
        vec3 apron = mix(vec3(0.05, 0.08, 0.15), vec3(0.08, 0.13, 0.22), stripe);
        fragColor = vec4(apron, 1.0);
        return;
    }

    // Glowing LED boundary rope marquee pulse
    if (r > 0.982) {
        float ang = atan(p.y, p.x);
        float marquee = 0.78 + 0.22 * sin(ang * 14.0 - uTime * 7.0);
        fragColor = vec4(uRopeColor * (1.28 * marquee), 1.0);
        return;
    }

    // Mowed turf grass stripes
    float ring = sin(r * 26.0) * 0.5 + 0.5;
    float mow = sin(p.z * 0.95) * 0.5 + 0.5;
    vec3 darkGrass = vec3(0.048, 0.285, 0.122);
    vec3 lightGrass = vec3(0.092, 0.435, 0.185);
    vec3 col = mix(darkGrass, lightGrass, mix(ring, mow, 0.55));

    // Inner 30-yard fielding circle dashed ring
    float circleBand = abs(r - 0.48);
    if (circleBand < 0.008) {
        float dash = step(0.45, fract(atan(p.y, p.x) * 8.5));
        col = mix(col, vec3(0.92, 0.96, 0.98), dash * 0.74);
    }

    // 22-yard center cricket pitch strip + wear cracks + bounce scuff ripple
    if (abs(p.x) < 1.55 && abs(p.z) < 10.6) {
        float wear = clamp(uPitchWear / 100.0, 0.0, 1.0);
        vec3 freshClay = vec3(0.76, 0.65, 0.47);
        vec3 wornClay = vec3(0.54, 0.43, 0.29);
        float crackNoise = sin(p.x * 11.0 + p.z * 3.1) * cos(p.z * 5.7 - p.x * 7.0);
        float crackMask = smoothstep(0.62, 0.92, crackNoise) * wear;
        col = mix(freshClay, wornClay, wear * 0.65 + crackMask * 0.35);

        if (abs(abs(p.z) - 8.84) < 0.09 || abs(abs(p.z) - 10.06) < 0.06) {
            col = vec3(0.96, 0.97, 0.98);
        }
        // Good-length zone hint
        if (abs(p.z + 3.2) < 1.6 && abs(p.x) < 0.55) {
            col = mix(col, vec3(0.84, 0.75, 0.55), 0.14);
        }
        // Dynamic pitch bounce scuff ring from latest C++20 RK4 bounce coordinate
        float bDist = length(p - uBouncePos);
        if (bDist < 0.55) {
            float ringWave = smoothstep(0.32, 0.26, abs(bDist - 0.28 - 0.08 * sin(uTime * 6.0)));
            col = mix(col, uRopeColor, ringWave * 0.55);
        }
    }

    // Dynamic 4-tower floodlight specular sheen (Adreno safe pow guard)
    vec3 N = vec3(0.0, 1.0, 0.0);
    vec3 V = normalize(uCamPos - vWorldPos);
    float spec = 0.0;
    vec2 towers[4] = vec2[4](
        vec2(-38.0, -38.0), vec2(38.0, -38.0),
        vec2(-38.0,  38.0), vec2(38.0,  38.0)
    );
    for (int i = 0; i < 4; i++) {
        vec3 L = normalize(vec3(towers[i].x, 28.0, towers[i].y) - vWorldPos);
        vec3 H = normalize(L + V);
        spec += pow(max(0.0001, dot(N, H)), 32.0) * 0.14;
    }

    // Distance atmospheric fog + rain darkening
    float camDist = length(uCamPos - vWorldPos);
    float fog = smoothstep(42.0, 105.0, camDist);
    float vig = 1.0 - smoothstep(0.68, 1.06, r) * 0.24;
    float rainDim = 1.0 - uRain * 0.22;
    col = (col * vig + vec3(0.85, 0.93, 1.0) * spec) * rainDim;
    col = mix(col, uFogColor, fog * 0.35);
    fragColor = vec4(col, 1.0);
}
"""

    // Lit 3D solid shader for articulated rigs, stumps, bails, sightscreens, towers & scoreboard
    const val MESH_VERT = """#version 300 es
uniform mat4 uMvp;
uniform mat4 uModel;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
out vec3 vNormal;
out vec3 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = mat3(uModel) * aNormal;
    gl_Position = uMvp * wp;
}
"""

    const val MESH_FRAG = """#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vWorldPos;
uniform vec3 uColor;
uniform vec3 uCamPos;
uniform vec3 uFogColor;
uniform float uEmissive;
out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(vec3(18.0, 32.0, 22.0) - vWorldPos);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 H = normalize(L + V);

    float diff = max(dot(N, L), 0.0);
    float rim = pow(max(0.0, 1.0 - max(dot(N, V), 0.0)), 2.5) * 0.28;
    float spec = pow(max(0.0001, dot(N, H)), 24.0) * 0.34;
    vec3 col = uColor * (0.40 + diff * 0.66 + uEmissive) + vec3(0.95, 0.97, 1.0) * (spec + rim);

    float camDist = length(uCamPos - vWorldPos);
    float fog = smoothstep(46.0, 118.0, camDist);
    col = mix(col, uFogColor, fog * 0.42);
    fragColor = vec4(col, 1.0);
}
"""

    // Dynamic Multi-Tier Stadium Crowd Bowl with Mexican Wave + Phone Flashes + Boundary Surge!
    const val CROWD_VERT = """#version 300 es
uniform mat4 uMvp;
uniform float uTime;
uniform float uExcitement;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
out float vWave;
void main() {
    float wavePhase = aUv.x * 6.2831853 * 2.0 - uTime * 2.1;
    float wave = pow(max(0.0, sin(wavePhase) * 0.5 + 0.5), 4.0);
    float bounce = (wave * 0.42 + uExcitement * 0.45 * abs(sin(uTime * 14.0 + aUv.x * 40.0))) * aUv.y;
    vec3 displaced = vec3(aPos.x, aPos.y + bounce, aPos.z);
    vUv = aUv;
    vWave = wave;
    gl_Position = uMvp * vec4(displaced, 1.0);
}
"""

    const val CROWD_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
in float vWave;
uniform float uTime;
uniform float uExcitement;
uniform vec3 uTeamA;
uniform vec3 uTeamB;
uniform vec3 uEventColor;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    // Tiered seating rows & individual spectator cells
    vec2 grid = vec2(vUv.x * 160.0, vUv.y * 16.0);
    vec2 cell = floor(grid);
    vec2 f = fract(grid);

    float rowDivider = smoothstep(0.08, 0.22, f.y) * smoothstep(0.95, 0.80, f.y);
    float seatMask = smoothstep(0.12, 0.30, f.x) * smoothstep(0.88, 0.70, f.x) * rowDivider;

    float h = hash21(cell);
    vec3 baseConcrete = vec3(0.07, 0.10, 0.17);
    vec3 shirtCol = mix(uTeamA, uTeamB, step(0.55, fract(cell.x * 0.03 + h * 0.25)));
    if (h > 0.86) shirtCol = vec3(0.88, 0.90, 0.95);

    // Mexican wave lift brightens seats
    vec3 spec = shirtCol * (0.48 + vWave * 0.55 + uExcitement * 0.50);

    // Twinkling phone camera flashes across stands
    float flashTick = sin(uTime * 11.0 + h * 80.0);
    float flash = smoothstep(0.96, 1.0, flashTick) * step(0.35, h);
    spec += vec3(0.98, 0.99, 1.0) * flash * (0.8 + uExcitement * 1.1);

    // Upper tier illuminated fascia band
    if (vUv.y > 0.93) {
        vec3 fascia = mix(vec3(0.18, 0.24, 0.35), uEventColor, 0.45 + 0.55 * uExcitement);
        fragColor = vec4(fascia * 1.15, 1.0);
        return;
    }

    vec3 outCol = mix(baseConcrete, spec, seatMask);
    outCol = mix(outCol, uEventColor * 1.15, uExcitement * 0.22 * vWave);
    fragColor = vec4(outCol, 1.0);
}
"""

    // Animated 360-degree LED Perimeter Advertising Boards around the outfield!
    const val LED_VERT = """#version 300 es
uniform mat4 uMvp;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = uMvp * vec4(aPos, 1.0);
}
"""

    const val LED_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
uniform float uTime;
uniform float uExcitement;
uniform vec3 uTeamA;
uniform vec3 uEventColor;
out vec4 fragColor;

void main() {
    float scrollU = fract(vUv.x * 8.0 - uTime * (0.65 + uExcitement * 1.6));
    float chev = fract(scrollU * 3.0 + abs(vUv.y - 0.5) * 1.4);
    float stripe = smoothstep(0.38, 0.46, chev) * smoothstep(0.92, 0.84, chev);

    vec3 baseBoard = mix(vec3(0.05, 0.09, 0.19), uTeamA * 0.85, step(0.5, scrollU));
    vec3 alertBoard = uEventColor * (0.85 + 0.45 * sin(uTime * 16.0 + vUv.x * 50.0));
    vec3 col = mix(baseBoard, vec3(0.98, 0.82, 0.30), stripe * 0.55);
    col = mix(col, alertBoard, clamp(uExcitement, 0.0, 1.0));

    // Pixelated LED pitch matrix lines
    float px = 0.86 + 0.14 * sin(vUv.y * 55.0);
    fragColor = vec4(col * px * 1.15, 1.0);
}
"""

    // Glowing unlit 3D line/point shader for RK4 trajectories, Hawk-Eye path, wagon wheel & firework sparks
    const val LINE_VERT = """#version 300 es
uniform mat4 uMvp;
uniform float uPointSize;
layout(location = 0) in vec3 aPos;
void main() {
    gl_Position = uMvp * vec4(aPos, 1.0);
    gl_PointSize = uPointSize;
}
"""

    const val LINE_FRAG = """#version 300 es
precision highp float;
uniform vec4 uColor;
out vec4 fragColor;
void main() {
    fragColor = uColor;
}
"""
}
