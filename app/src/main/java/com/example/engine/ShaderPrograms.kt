package com.example.engine

import android.opengl.GLES30
import android.util.Log

class GlProgram(val id: Int) {
    private val uniformCache = HashMap<String, Int>()

    fun use() = GLES30.glUseProgram(id)

    fun loc(name: String): Int {
        return uniformCache.getOrPut(name) {
            GLES30.glGetUniformLocation(id, name)
        }
    }

    fun setInt(name: String, v: Int) {
        val l = loc(name); if (l >= 0) GLES30.glUniform1i(l, v)
    }

    fun setFloat(name: String, v: Float) {
        val l = loc(name); if (l >= 0) GLES30.glUniform1f(l, v)
    }

    fun setVec2(name: String, x: Float, y: Float) {
        val l = loc(name); if (l >= 0) GLES30.glUniform2f(l, x, y)
    }

    fun setVec3(name: String, x: Float, y: Float, z: Float) {
        val l = loc(name); if (l >= 0) GLES30.glUniform3f(l, x, y, z)
    }

    fun setVec3(name: String, v: FloatArray) {
        val l = loc(name); if (l >= 0) GLES30.glUniform3f(l, v[0], v[1], v[2])
    }

    fun setVec4(name: String, x: Float, y: Float, z: Float, w: Float) {
        val l = loc(name); if (l >= 0) GLES30.glUniform4f(l, x, y, z, w)
    }

    fun setMat4(name: String, m: FloatArray) {
        val l = loc(name); if (l >= 0) GLES30.glUniformMatrix4fv(l, 1, false, m, 0)
    }

    fun release() {
        GLES30.glDeleteProgram(id)
    }
}

class ShaderBank(
    val pbr: GlProgram,
    val portrait: GlProgram,
    val sky: GlProgram,
    val water: GlProgram,
    val volumetric: GlProgram,
    val particle: GlProgram,
    val brightPass: GlProgram,
    val blur: GlProgram,
    val composite: GlProgram
)

object ShaderPrograms {
    private const val TAG = "DymerkaShaders"

    fun createAll(): ShaderBank {
        return ShaderBank(
            pbr = link("PBR", PBR_VERT, PBR_FRAG),
            portrait = link("Portrait", PORTRAIT_VERT, PORTRAIT_FRAG),
            sky = link("Sky", SKY_VERT, SKY_FRAG),
            water = link("Water", WATER_VERT, WATER_FRAG),
            volumetric = link("Volumetric", VOL_VERT, VOL_FRAG),
            particle = link("Particle", PARTICLE_VERT, PARTICLE_FRAG),
            brightPass = link("BrightPass", POST_VERT, BRIGHT_FRAG),
            blur = link("Blur", POST_VERT, BLUR_FRAG),
            composite = link("Composite", POST_VERT, COMPOSITE_FRAG)
        )
    }

    private fun link(name: String, vertSrc: String, fragSrc: String): GlProgram {
        var vs = 0
        var fs = 0
        var prog = 0
        try {
            vs = compile(name, GLES30.GL_VERTEX_SHADER, vertSrc)
            fs = compile(name, GLES30.GL_FRAGMENT_SHADER, fragSrc)
            prog = GLES30.glCreateProgram()
            GLES30.glAttachShader(prog, vs)
            GLES30.glAttachShader(prog, fs)
            GLES30.glLinkProgram(prog)
            val status = IntArray(1)
            GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val info = GLES30.glGetProgramInfoLog(prog)
                Log.e(TAG, "Program link error [$name]: $info")
                throw RuntimeException("Shader link failed [$name]: $info")
            }
            return GlProgram(prog).also { prog = 0 }
        } finally {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            if (prog != 0) GLES30.glDeleteProgram(prog)
        }
    }

    private fun compile(name: String, type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val status = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val info = GLES30.glGetShaderInfoLog(s)
            val typeStr = if (type == GLES30.GL_VERTEX_SHADER) "VERT" else "FRAG"
            GLES30.glDeleteShader(s)
            Log.e(TAG, "Shader compile error [$name $typeStr]: $info")
            throw RuntimeException("Shader compile failed [$name $typeStr]: $info")
        }
        return s
    }

    // ---------------------------------------------------------
    // 1. Cook-Torrance GGX PBR World Shader with Normal Maps,
    //    Point Lights, Wind Sway, Emissive Glow & Mie Haze Fog
    // ---------------------------------------------------------
    private const val PBR_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aTangent;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform float uTime;
uniform float uWindStrength;
uniform vec2 uUvScale;

out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vTangent;
out vec2 vUv;

vec3 safeNorm(vec3 v, vec3 fallback) {
    float l2 = dot(v, v);
    return l2 > 0.000001 ? v * inversesqrt(l2) : fallback;
}

void main() {
    vec3 pos = aPos;
    if (uWindStrength > 0.001) {
        float h = max(pos.y, 0.0);
        float sway = sin(uTime * 1.9 + pos.x * 0.7 + uModel[3].x * 0.4 + uModel[3].z * 0.35);
        float flutter = cos(uTime * 3.1 + pos.z * 1.4 + uModel[3].z * 0.5);
        pos.x += sway * h * 0.08 * uWindStrength;
        pos.z += flutter * h * 0.05 * uWindStrength;
    }
    vec4 world = uModel * vec4(pos, 1.0);
    vWorldPos = world.xyz;
    mat3 normalMat = mat3(uModel);
    vNormal = safeNorm(normalMat * aNormal, vec3(0.0, 1.0, 0.0));
    vTangent = safeNorm(normalMat * aTangent.xyz, vec3(1.0, 0.0, 0.0));
    vUv = aUv * uUvScale;
    gl_Position = uViewProj * world;
}
"""

    private const val PBR_FRAG = """#version 300 es
precision highp float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vTangent;
in vec2 vUv;

uniform sampler2D uAlbedoMap;
uniform sampler2D uNormalMap;
uniform sampler2D uOrmMap;

uniform vec3 uBaseColor;
uniform vec3 uEmissive;
uniform float uMetallic;
uniform float uRoughness;
uniform float uNormalStrength;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform float uSunIntensity;
uniform vec3 uSkyAmbient;
uniform vec3 uGroundAmbient;

uniform vec3 uFogColor;
uniform vec3 uFogSunColor;
uniform float uFogDensity;

uniform int uPointLightCount;
uniform vec3 uPointLightPos[6];
uniform vec3 uPointLightColor[6];
uniform float uPointLightIntensity[6];
uniform int uDirectOutput;

out vec4 fragColor;

const float PI = 3.14159265359;

vec3 safeNorm(vec3 v, vec3 fallback) {
    float l2 = dot(v, v);
    return l2 > 0.000001 ? v * inversesqrt(l2) : fallback;
}

vec3 acesQuick(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

float D_GGX(float NdotH, float rough) {
    float a = rough * rough;
    float a2 = a * a;
    float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
    return a2 / max(PI * denom * denom, 0.0001);
}

float G_Schlick(float NdotV, float rough) {
    float r = rough + 1.0;
    float k = (r * r) * 0.125;
    return NdotV / max(NdotV * (1.0 - k) + k, 0.0001);
}

float G_Smith(float NdotV, float NdotL, float rough) {
    return G_Schlick(NdotV, rough) * G_Schlick(NdotL, rough);
}

vec3 F_Schlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(max(1.0 - clamp(cosTheta, 0.0, 1.0), 0.0001), 5.0);
}

vec3 evalPbrLight(vec3 N, vec3 V, vec3 L, vec3 radiance, vec3 albedo, float metallic, float rough, vec3 F0) {
    vec3 H = safeNorm(V + L, N);
    float NdotL = max(dot(N, L), 0.0);
    if (NdotL <= 0.0) return vec3(0.0);
    float NdotV = max(dot(N, V), 0.001);
    float NdotH = max(dot(N, H), 0.0);
    float HdotV = max(dot(H, V), 0.0);

    float D = D_GGX(NdotH, rough);
    float G = G_Smith(NdotV, NdotL, rough);
    vec3 F = F_Schlick(HdotV, F0);

    vec3 spec = (D * G * F) / max(4.0 * NdotV * NdotL, 0.0001);
    vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
    return (kD * albedo / PI + spec) * radiance * NdotL;
}

void main() {
    vec3 texAlbedo = texture(uAlbedoMap, vUv).rgb;
    vec3 albedo = texAlbedo * uBaseColor;
    vec3 orm = texture(uOrmMap, vUv).rgb;
    float ao = mix(0.45, 1.0, orm.r);
    float rough = clamp(mix(uRoughness, orm.g, 0.65), 0.08, 0.98);
    float metallic = clamp(max(uMetallic, orm.b * uMetallic), 0.0, 1.0);

    // Build TBN matrix safely for tangent-space normal mapping (prevents NaN at poles/edges)
    vec3 N0 = safeNorm(vNormal, vec3(0.0, 1.0, 0.0));
    vec3 rawT = vTangent - N0 * dot(N0, vTangent);
    vec3 fallbackT = abs(N0.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
    vec3 T = safeNorm(rawT, safeNorm(cross(fallbackT, N0), vec3(1.0, 0.0, 0.0)));
    vec3 B = safeNorm(cross(N0, T), vec3(0.0, 0.0, 1.0));
    vec3 mapN = texture(uNormalMap, vUv).xyz * 2.0 - 1.0;
    mapN.xy *= uNormalStrength;
    vec3 N = safeNorm(T * mapN.x + B * mapN.y + N0 * mapN.z, N0);

    vec3 V = safeNorm(uCameraPos - vWorldPos, vec3(0.0, 0.0, 1.0));
    vec3 F0 = mix(vec3(0.04), albedo, metallic);

    // Primary Sun directional light
    vec3 sunL = safeNorm(uSunDir, vec3(0.0, 1.0, 0.0));
    vec3 Lo = evalPbrLight(N, V, sunL, uSunColor * uSunIntensity, albedo, metallic, rough, F0);

    // Local point lights (streetlamps, campfire, plaza beacon)
    for (int i = 0; i < 6; i++) {
        if (i >= uPointLightCount) break;
        vec3 toLight = uPointLightPos[i] - vWorldPos;
        float dist = length(toLight);
        if (dist < 28.0) {
            vec3 L = toLight / max(dist, 0.001);
            float att = 1.0 / (1.0 + 0.09 * dist + 0.032 * dist * dist);
            vec3 rad = uPointLightColor[i] * uPointLightIntensity[i] * att;
            Lo += evalPbrLight(N, V, L, rad, albedo, metallic, rough, F0);
        }
    }

    // Hemisphere sky-ground IBL approximation + soft Fresnel rim
    float hemi = N.y * 0.5 + 0.5;
    vec3 envColor = mix(uGroundAmbient, uSkyAmbient, hemi);
    float NdotV = max(dot(N, V), 0.0);
    vec3 Fenv = F_Schlick(NdotV, F0);
    vec3 ambient = envColor * albedo * ao * (1.0 - metallic * 0.65);
    vec3 envSpec = uSkyAmbient * Fenv * (1.0 - rough) * 0.65 * ao;
    float rim = pow(max(1.0 - clamp(NdotV, 0.0, 1.0), 0.0001), 3.2);
    vec3 rimLight = uSunColor * rim * 0.14 * max(sunL.y + 0.35, 0.15);

    vec3 color = ambient + envSpec + Lo + rimLight + uEmissive;

    // Distance atmospheric fog with warm Mie forward-scattering toward the sun
    float dist = length(vWorldPos - uCameraPos);
    float fogFactor = 1.0 - exp(-pow(max(dist * uFogDensity, 0.0001), 1.35));
    float sunAmt = pow(max(dot(-V, sunL), 0.0001), 5.0);
    vec3 finalFog = mix(uFogColor, uFogSunColor, sunAmt * 0.72);
    color = mix(color, finalFog, clamp(fogFactor, 0.0, 0.92));

    if (uDirectOutput != 0) {
        vec3 mapped = pow(max(acesQuick(color * 1.15), vec3(0.0001)), vec3(1.0 / 2.2));
        fragColor = vec4(mapped, 1.0);
    } else {
        color = color * 0.5;
        fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
    }
}
"""

    // ---------------------------------------------------------
    // 2. Hero Real Portrait Medallion Shader
    // ---------------------------------------------------------
    private const val PORTRAIT_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;

out vec2 vUv;
out vec3 vNormal;
out vec3 vWorldPos;

void main() {
    vec4 world = uModel * vec4(aPos, 1.0);
    vWorldPos = world.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv;
    gl_Position = uViewProj * world;
}
"""

    private const val PORTRAIT_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
in vec3 vNormal;
in vec3 vWorldPos;

uniform sampler2D uPortrait;
uniform vec3 uSunColor;
uniform vec3 uAmbient;
uniform vec3 uCameraPos;
uniform vec3 uRingColor;
uniform int uDirectOutput;

out vec4 fragColor;

vec3 safeNorm(vec3 v, vec3 fallback) {
    float l2 = dot(v, v);
    return l2 > 0.000001 ? v * inversesqrt(l2) : fallback;
}

void main() {
    vec2 centered = vUv - 0.5;
    float r = length(centered) * 2.0;
    if (r > 1.0) discard;

    vec3 tex = texture(uPortrait, vUv).rgb;
    vec3 N = safeNorm(vNormal, vec3(0.0, 0.0, 1.0));
    vec3 V = safeNorm(uCameraPos - vWorldPos, vec3(0.0, 0.0, 1.0));
    float light = clamp(0.88 + 0.22 * max(N.y, 0.0) + 0.14 * max(dot(N, V), 0.0), 0.72, 1.28);
    vec3 col = tex * light * mix(vec3(1.0), uAmbient + uSunColor * 0.45, 0.18);

    // Subtle glowing hero border ring
    float border = smoothstep(0.84, 0.96, r);
    col = mix(col, uRingColor * 1.15, border * 0.55);

    if (uDirectOutput != 0) {
        fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
    } else {
        fragColor = vec4(clamp(col * 0.5, 0.0, 1.0), 1.0);
    }
}
"""

    // ---------------------------------------------------------
    // 3. Atmospheric Scattering Sky Dome + Drifting Volumetric Clouds + Stars
    // ---------------------------------------------------------
    private const val SKY_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
uniform mat4 uViewProj;
uniform vec3 uCameraPos;
out vec3 vDir;

void main() {
    vDir = normalize(aPos);
    vec4 pos = uViewProj * vec4(aPos + uCameraPos, 1.0);
    gl_Position = pos.xyww;
}
"""

    private const val SKY_FRAG = """#version 300 es
precision highp float;
in vec3 vDir;

uniform vec3 uSunDir;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform vec3 uSunColor;
uniform float uTime;
uniform float uStarFactor;
uniform float uCloudStrength;
uniform int uDirectOutput;

out vec4 fragColor;

vec3 safeNorm(vec3 v, vec3 fallback) {
    float l2 = dot(v, v);
    return l2 > 0.000001 ? v * inversesqrt(l2) : fallback;
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.05 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 dir = safeNorm(vDir, vec3(0.0, 1.0, 0.0));
    float h = clamp(dir.y, 0.0001, 1.0);
    vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.55));

    // Warm Mie horizon glow around the sun
    vec3 sDir = safeNorm(uSunDir, vec3(0.0, 1.0, 0.0));
    float cosT = max(dot(dir, sDir), 0.0001);
    float mieHalo = pow(cosT, 6.0) * 0.45 + pow(cosT, 42.0) * 0.65;
    float sunDisc = smoothstep(0.9965, 0.9988, dot(dir, sDir));
    sky += uSunColor * (mieHalo + sunDisc * 2.4);

    // Volumetric procedural clouds
    if (dir.y > 0.03 && uCloudStrength > 0.01) {
        vec2 cloudUv = dir.xz / (dir.y + 0.22) * 1.35 + vec2(uTime * 0.018, uTime * 0.008);
        float c1 = fbm(cloudUv);
        float c2 = fbm(cloudUv * 2.3 - vec2(uTime * 0.012, 0.0));
        float cloud = smoothstep(0.46, 0.78, c1 * 0.72 + c2 * 0.28);
        cloud *= smoothstep(0.03, 0.24, dir.y) * uCloudStrength;
        vec3 cloudLit = mix(uHorizonColor * 0.9 + vec3(0.18), uSunColor * 1.35 + vec3(0.25), pow(cosT, 2.0) * 0.7 + 0.3);
        sky = mix(sky, cloudLit, cloud * 0.78);
    }

    // Crisp night stars
    if (uStarFactor > 0.01 && dir.y > 0.05) {
        vec2 sp = floor(dir.xz / max(dir.y, 0.08) * 110.0);
        float st = hash21(sp);
        if (st > 0.993) {
            float twinkle = 0.6 + 0.4 * sin(uTime * 3.5 + st * 400.0);
            sky += vec3(0.95, 0.96, 1.0) * uStarFactor * twinkle * smoothstep(0.05, 0.35, dir.y) * 1.8;
        }
    }

    if (uDirectOutput != 0) {
        vec3 mapped = clamp((sky * (2.51 * sky + 0.03)) / (sky * (2.43 * sky + 0.59) + 0.14), 0.0, 1.0);
        fragColor = vec4(pow(max(mapped, vec3(0.0001)), vec3(1.0 / 2.2)), 1.0);
    } else {
        fragColor = vec4(clamp(sky * 0.5, 0.0, 1.0), 1.0);
    }
}
"""

    // ---------------------------------------------------------
    // 4. Animated Reflective Village Pond Water Shader
    // ---------------------------------------------------------
    private const val WATER_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 2) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform float uTime;

out vec3 vWorldPos;
out vec2 vUv;

void main() {
    vec3 p = aPos;
    p.y += sin(p.x * 0.9 + uTime * 2.1) * 0.04 + cos(p.z * 1.1 + uTime * 1.7) * 0.035;
    vec4 world = uModel * vec4(p, 1.0);
    vWorldPos = world.xyz;
    vUv = aUv;
    gl_Position = uViewProj * world;
}
"""

    private const val WATER_FRAG = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec2 vUv;

uniform float uTime;
uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uSkyColor;
uniform vec3 uHorizonColor;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform int uDirectOutput;

out vec4 fragColor;

vec3 safeNorm(vec3 v, vec3 fallback) {
    float l2 = dot(v, v);
    return l2 > 0.000001 ? v * inversesqrt(l2) : fallback;
}

void main() {
    vec2 p = vWorldPos.xz;
    float w1 = sin(p.x * 1.6 + uTime * 2.2) * cos(p.y * 1.3 - uTime * 1.6);
    float w2 = cos(p.x * 2.9 - p.y * 2.4 + uTime * 2.8);
    float w3 = sin((p.x + p.y) * 4.5 - uTime * 3.4);
    vec3 N = safeNorm(vec3(w1 * 0.08 + w2 * 0.05, 1.0, w2 * 0.07 + w3 * 0.04), vec3(0.0, 1.0, 0.0));

    vec3 V = safeNorm(uCameraPos - vWorldPos, vec3(0.0, 1.0, 0.0));
    vec3 L = safeNorm(uSunDir, vec3(0.0, 1.0, 0.0));
    vec3 H = safeNorm(V + L, N);

    float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 3.2);
    vec3 deepWater = vec3(0.05, 0.21, 0.28);
    vec3 shallowWater = vec3(0.11, 0.42, 0.44);
    vec2 edgeD = (vUv - 0.5) * 2.0;
    float shore = smoothstep(0.55, 0.98, length(edgeD));
    vec3 waterBase = mix(deepWater, shallowWater, shore * 0.7 + 0.15);

    vec3 refl = mix(uHorizonColor, uSkyColor, 0.45);
    vec3 col = mix(waterBase, refl, clamp(fresnel * 0.85 + 0.15, 0.0, 0.92));

    float glint = pow(max(dot(N, H), 0.0001), 96.0);
    col += uSunColor * glint * 2.2;

    float dist = length(vWorldPos - uCameraPos);
    float fogF = 1.0 - exp(-pow(max(dist * uFogDensity, 0.0001), 1.35));
    col = mix(col, uFogColor, clamp(fogF, 0.0, 0.88));

    if (uDirectOutput != 0) {
        vec3 mapped = clamp((col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14), 0.0, 1.0);
        fragColor = vec4(pow(max(mapped, vec3(0.0001)), vec3(1.0 / 2.2)), 0.86);
    } else {
        fragColor = vec4(clamp(col * 0.5, 0.0, 1.0), 0.86);
    }
}
"""

    // ---------------------------------------------------------
    // 5. Volumetric Light Shafts (Sun God Rays & Streetlamp Cones)
    // ---------------------------------------------------------
    private const val VOL_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;

out vec2 vUv;
out vec3 vNormal;
out vec3 vWorldPos;

void main() {
    vec4 w = uModel * vec4(aPos, 1.0);
    vWorldPos = w.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    vUv = aUv;
    gl_Position = uViewProj * w;
}
"""

    private const val VOL_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
in vec3 vNormal;
in vec3 vWorldPos;

uniform vec3 uColor;
uniform float uIntensity;
uniform vec3 uCameraPos;
uniform int uDirectOutput;

out vec4 fragColor;

vec3 safeNorm(vec3 v, vec3 fallback) {
    float l2 = dot(v, v);
    return l2 > 0.000001 ? v * inversesqrt(l2) : fallback;
}

void main() {
    vec3 V = safeNorm(uCameraPos - vWorldPos, vec3(0.0, 0.0, 1.0));
    float edgeFade = pow(max(abs(dot(safeNorm(vNormal, vec3(0.0, 1.0, 0.0)), V)), 0.0001), 1.6);
    float verticalFade = smoothstep(1.0, 0.15, vUv.y) * smoothstep(0.0, 0.25, vUv.y);
    float a = edgeFade * verticalFade * uIntensity;
    float scale = uDirectOutput != 0 ? 1.0 : 0.5;
    fragColor = vec4(uColor * a * scale, a);
}
"""

    // ---------------------------------------------------------
    // 6. GPU Point Particle Shader (Embers, Fireflies, Dust, Star Burst)
    // ---------------------------------------------------------
    private const val PARTICLE_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in float aSize;

uniform mat4 uViewProj;
uniform float uPointScale;

out vec4 vColor;

void main() {
    vColor = aColor;
    gl_Position = uViewProj * vec4(aPos, 1.0);
    float dist = max(gl_Position.w, 1.0);
    gl_PointSize = clamp(aSize * uPointScale / dist, 2.0, 64.0);
}
"""

    private const val PARTICLE_FRAG = """#version 300 es
precision highp float;
in vec4 vColor;
uniform int uDirectOutput;
out vec4 fragColor;

void main() {
    vec2 c = gl_PointCoord - 0.5;
    float d = length(c) * 2.0;
    if (d > 1.0) discard;
    float glow = pow(max(1.0 - d, 0.0001), 2.1);
    float scale = uDirectOutput != 0 ? 1.0 : 0.5;
    fragColor = vec4(vColor.rgb * glow * scale, vColor.a * glow);
}
"""

    // ---------------------------------------------------------
    // 7. Fullscreen Post-Processing (Bright Pass, Gaussian Blur,
    //    Bloom Composite + ACES Tone Mapping + Color Grading)
    // ---------------------------------------------------------
    private const val POST_VERT = """#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    private const val BRIGHT_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene;
uniform float uThreshold;
out vec4 fragColor;

void main() {
    vec3 col = texture(uScene, vUv).rgb * 2.0;
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float knee = 0.25;
    float soft = clamp(luma - uThreshold + knee, 0.0, 2.0 * knee);
    soft = (soft * soft) / max(4.0 * knee, 0.0001);
    float contrib = max(soft, luma - uThreshold) / max(luma, 0.001);
    vec3 bright = col * clamp(contrib, 0.0, 1.5);
    fragColor = vec4(clamp(bright * 0.5, 0.0, 1.0), 1.0);
}
"""

    private const val BLUR_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uImage;
uniform vec2 uDirection;
out vec4 fragColor;

void main() {
    vec3 sum = texture(uImage, vUv).rgb * 0.227027;
    sum += texture(uImage, vUv + uDirection * 1.384615).rgb * 0.316216;
    sum += texture(uImage, vUv - uDirection * 1.384615).rgb * 0.316216;
    sum += texture(uImage, vUv + uDirection * 3.230769).rgb * 0.070270;
    sum += texture(uImage, vUv - uDirection * 3.230769).rgb * 0.070270;
    fragColor = vec4(sum, 1.0);
}
"""

    private const val COMPOSITE_FRAG = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uBloomStrength;
uniform float uExposure;
uniform float uContrast;
uniform float uSaturation;
uniform vec3 uLift;
uniform vec3 uGain;
uniform float uVignette;

out vec4 fragColor;

vec3 acesToneMap(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec3 scene = texture(uScene, vUv).rgb * 2.0;
    vec3 bloom = texture(uBloom, vUv).rgb * 2.0;

    vec3 col = (scene + bloom * uBloomStrength) * uExposure;
    col = acesToneMap(col);

    // Color grading: lift / gain / saturation / contrast
    col = col * uGain + uLift;
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = mix(vec3(luma), col, uSaturation);
    col = (col - 0.5) * uContrast + 0.5;

    // Gentle cinematic vignette
    if (uVignette > 0.01) {
        vec2 d = (vUv - 0.5) * 1.42;
        float vig = 1.0 - smoothstep(0.55, 1.28, dot(d, d)) * uVignette;
        col *= vig;
    }

    // sRGB-like gamma curve (clamped away from 0 to avoid pow NaN)
    col = pow(clamp(col, 0.0001, 1.0), vec3(1.0 / 2.2));
    fragColor = vec4(col, 1.0);
}
"""
}
