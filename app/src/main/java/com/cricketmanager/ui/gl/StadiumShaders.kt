package com.cricketmanager.ui.gl

object StadiumShaders {

    // Procedural mowed-turf + Blinn-Phong floodlight specular + LED rope glow + rain darkening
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
out vec4 fragColor;

void main() {
    vec2 p = vWorldPos.xz;
    float r = length(p) / uRadius;
    if (r > 1.12) discard;

    // Outside boundary advertising apron
    if (r > 1.02) {
        float stripe = step(0.5, fract(atan(p.y, p.x) * 4.0 + uTime * 0.08));
        vec3 apron = mix(vec3(0.05, 0.09, 0.16), vec3(0.09, 0.14, 0.24), stripe);
        fragColor = vec4(apron, 1.0);
        return;
    }

    // Glowing LED boundary rope
    if (r > 0.985) {
        float pulse = 0.85 + 0.15 * sin(uTime * 6.0);
        fragColor = vec4(uRopeColor * (1.2 * pulse), 1.0);
        return;
    }

    // Mowed turf grass stripes (alternating radial + linear broadcast mow)
    float ring = sin(r * 24.0) * 0.5 + 0.5;
    float mow = sin(p.z * 0.95) * 0.5 + 0.5;
    vec3 darkGrass = vec3(0.055, 0.30, 0.13);
    vec3 lightGrass = vec3(0.095, 0.44, 0.19);
    vec3 col = mix(darkGrass, lightGrass, mix(ring, mow, 0.55));

    // Inner 30-yard fielding circle dashed ring
    float circleBand = abs(r - 0.48);
    if (circleBand < 0.008) {
        float dash = step(0.45, fract(atan(p.y, p.x) * 8.5));
        col = mix(col, vec3(0.92, 0.96, 0.98), dash * 0.72);
    }

    // 22-yard center cricket pitch strip + wear cracks
    if (abs(p.x) < 1.55 && abs(p.z) < 10.6) {
        float wear = clamp(uPitchWear / 100.0, 0.0, 1.0);
        vec3 freshClay = vec3(0.76, 0.65, 0.47);
        vec3 wornClay = vec3(0.56, 0.45, 0.31);
        float crackNoise = sin(p.x * 11.0 + p.z * 3.1) * cos(p.z * 5.7 - p.x * 7.0);
        float crackMask = smoothstep(0.65, 0.92, crackNoise) * wear;
        col = mix(freshClay, wornClay, wear * 0.65 + crackMask * 0.35);

        // Popping & bowling creases
        if (abs(abs(p.z) - 8.84) < 0.09 || abs(abs(p.z) - 10.06) < 0.06) {
            col = vec3(0.96, 0.97, 0.98);
        }
        // Subtle good-length shading band
        if (abs(p.z + 3.2) < 1.6 && abs(p.x) < 0.55) {
            col = mix(col, vec3(0.84, 0.75, 0.55), 0.16);
        }
    }

    // Dynamic 4-tower floodlight specular sheen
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

    // Night-match radial vignette + rain darkening
    float vig = 1.0 - smoothstep(0.65, 1.05, r) * 0.28;
    float rainDim = 1.0 - uRain * 0.22;
    col = (col * vig + vec3(0.85, 0.93, 1.0) * spec) * rainDim;
    fragColor = vec4(col, 1.0);
}
"""

    // Lit 3D solid shader for fielders, stumps, bails, ball, stadium stands & floodlight towers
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
uniform float uEmissive;
out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(vec3(18.0, 32.0, 22.0) - vWorldPos);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 H = normalize(L + V);

    float diff = max(dot(N, L), 0.0);
    float rim = pow(max(0.0, 1.0 - max(dot(N, V), 0.0)), 2.5) * 0.28;
    float spec = pow(max(0.0001, dot(N, H)), 24.0) * 0.35;
    vec3 col = uColor * (0.38 + diff * 0.68 + uEmissive) + vec3(0.95, 0.97, 1.0) * (spec + rim);
    fragColor = vec4(col, 1.0);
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
