#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 Center;
uniform vec4 Ritual; // 时间、曝光、距离权重、宽高比
uniform float Life;

in vec2 texCoord;
out vec4 fragColor;

float wave(float radius, float progress, float reach) {
    float offset = (radius - progress * reach) / 0.055;
    return sin(offset * 3.0) * exp(-offset * offset) * sin(progress * 3.14159265);
}

void main() {
    float t = Ritual.x;
    vec2 aspect = vec2(Ritual.w, 1.0);
    vec2 radial = (texCoord - Center) * aspect;
    float r = length(radial);
    if (Life > 0.5) {
        vec4 scene = texture(DiffuseSampler, texCoord);
        float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
        float quiet = smoothstep(410.0, 500.0, t) * (1.0 - smoothstep(560.0, 600.0, t));
        float rebirth = smoothstep(520.0, 590.0, t);
        vec2 farCorner = max(abs(Center), abs(vec2(1.0) - Center)) * aspect;
        float reach = length(farCorner) + 0.18;
        float reveal = (1.0 - smoothstep(rebirth * reach - 0.18, rebirth * reach + 0.18, r))
                * smoothstep(520.0, 540.0, t);
        float preserveCore = smoothstep(0.045, 0.18, r);
        float locality = 1.0 - smoothstep(0.35, 0.95, r);
        // 保留亮度与部分原色，只在仪式周围轻度褪色，再以宽而柔和的波前复苏。
        float desaturate = 0.45 * quiet * (1.0 - reveal) * Ritual.z * preserveCore * locality;
        vec3 color = mix(scene.rgb, vec3(luminance), desaturate);
        float front = (r - rebirth * reach) / 0.18;
        float bloom = exp(-front * front) * sin(rebirth * 3.14159265) * 0.035 * Ritual.z;
        color += vec3(0.55, 1.0, 0.64) * bloom * preserveCore * locality;
        fragColor = vec4(color, scene.a);
        return;
    }
    float collapse = smoothstep(520.0, 650.0, t);
    float release = smoothstep(679.0, 688.0, t);
    float lens = smoothstep(140.0, 330.0, t) * (1.0 - smoothstep(632.0, 650.0, t));
    float reach = length(aspect) * 0.72;
    // 引力透镜：更宽的偏移核与更强的折射，星轨与时空共鸣阶段逐步收紧。
    float bend = -lens * (0.0026 + 0.009 * collapse) * r / (r * r + 0.016);
    bend += 0.015 * wave(r, clamp((t - 330.0) / 190.0, 0.0, 1.0), reach);
    bend += 0.022 * wave(r, clamp((650.0 - t) / 130.0, 0.0, 1.0), reach);
    bend += 0.030 * wave(r, clamp((t - 680.0) / 48.0, 0.0, 1.0), reach);

    bend *= 1.0 - smoothstep(reach, reach + 0.15, r);
    vec2 uv = texCoord + (texCoord - Center) * (bend * Ritual.z * smoothstep(0.025, 0.09, r) / max(r, 0.001));
    vec2 edge = 0.5 / vec2(textureSize(DiffuseSampler, 0));
    vec4 scene = texture(DiffuseSampler, clamp(uv, edge, 1.0 - edge));
    float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    float star = (1.0 - smoothstep(0.04, 0.19, r)) * smoothstep(0.48, 0.9, luminance);
    vec3 faded = mix(scene.rgb, vec3(luminance), collapse * (1.0 - release));
    fragColor = vec4(mix(scene.rgb, faded * Ritual.y, Ritual.z * (1.0 - star)), scene.a);
}
