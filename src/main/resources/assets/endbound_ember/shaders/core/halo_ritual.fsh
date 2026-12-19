#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 Center;
uniform vec4 Ritual; // 时间、曝光、距离权重、宽高比
uniform float Life;
uniform float Horizon;

in vec2 texCoord;
out vec4 fragColor;

float wave(float radius, float progress, float reach) {
    float offset = (radius - progress * reach) / 0.07;
    return sin(offset * 3.0) * exp(-offset * offset) * sin(progress * 3.14159265);
}

void main() {
    float t = Ritual.x;
    vec2 aspect = vec2(Ritual.w, 1.0);
    vec2 radial = (texCoord - Center) * aspect;
    float r = length(radial);
    if (Life > 2.5) {
        if (Life > 3.5) {
            // 局部褪色：光环外一圈明显可辨，中心保留原色，远距平滑淡出。
            float reach = max(Horizon * 4.0, 0.75);
            float locality = 1.0 - smoothstep(reach * 0.45, reach, r);
            float preserveCore = smoothstep(Horizon * 0.45, Horizon * 1.1, r);
            float weight = locality * preserveCore * Ritual.z;
            vec4 scene = texture(DiffuseSampler, texCoord);
            float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
            fragColor = vec4(mix(scene.rgb, vec3(luminance), 0.55 * weight), scene.a);
        } else {
            float reach = Horizon * 4.0;
            float locality = 1.0 - smoothstep(reach * 0.45, reach, r);
            float preserveCore = smoothstep(Horizon * 0.4, Horizon, r);
            float weight = locality * preserveCore * Ritual.z;
            // 小幅连续收缩，不折返或钳成同一采样圆周，避免展示透镜产生径向射线。
            float scaledRadius = r / max(Horizon * 1.8, 0.0001);
            float contraction = 0.09 * weight / (1.0 + scaledRadius * scaledRadius);
            vec2 uv = Center + radial * (1.0 - contraction) / aspect;
            vec2 edge = 0.5 / vec2(textureSize(DiffuseSampler, 0));
            fragColor = texture(DiffuseSampler, clamp(uv, edge, 1.0 - edge));
        }
        return;
    }
    if (Life > 1.5) {
        float reach = clamp(Horizon * 7.5, 0.12, 1.4);
        float locality = 1.0 - smoothstep(reach * 0.58, reach, r);
        float preserveCore = smoothstep(Horizon * 1.48, Horizon * 1.9, r);
        float weight = locality * preserveCore * Ritual.z;
        if (weight < 0.0001) {
            fragColor = texture(DiffuseSampler, texCoord);
            return;
        }
        // 保持采样半径连续递增，避免大片像素采样同一圆周而形成径向拉丝。
        float protectedRadius = Horizon * 1.58;
        float span = max(r - protectedRadius, 0.0);
        float scaledSpan = span / max(Horizon * 2.8, 0.0001);
        float deflection = 0.72 * span / (1.0 + scaledSpan * scaledSpan);
        float mappedRadius = r - deflection;
        vec2 direction = radial / max(r, 0.00001);
        vec2 refracted = Center + direction * mappedRadius / aspect;
        vec2 uv = mix(texCoord, refracted, weight);
        vec2 edge = 0.5 / vec2(textureSize(DiffuseSampler, 0));
        fragColor = texture(DiffuseSampler, clamp(uv, edge, 1.0 - edge));
        return;
    }
    if (Life > 0.5) {
        vec4 scene = texture(DiffuseSampler, texCoord);
        float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
        float quiet = smoothstep(410.0, 485.0, t) * (1.0 - smoothstep(580.0, 620.0, t));
        float rebirth = smoothstep(520.0, 600.0, t);
        vec2 farCorner = max(abs(Center), abs(vec2(1.0) - Center)) * aspect;
        float reach = length(farCorner) + 0.18;
        float reveal = (1.0 - smoothstep(rebirth * reach - 0.18, rebirth * reach + 0.18, r))
                * smoothstep(520.0, 540.0, t);
        float preserveCore = smoothstep(0.035, 0.13, r);
        float locality = 1.0 - smoothstep(0.5, 1.1, r);
        // 环境明显褪色，核心保留生机；复苏波经过时平滑还原颜色，不使用反色或压黑。
        float desaturate = 0.9 * quiet * (1.0 - reveal) * Ritual.z * preserveCore * locality;
        vec3 color = mix(scene.rgb, vec3(luminance), desaturate);
        float front = (r - rebirth * reach) / 0.14;
        float bloom = exp(-front * front) * sin(rebirth * 3.14159265) * 0.06 * Ritual.z;
        color += vec3(0.55, 1.0, 0.64) * bloom * preserveCore * locality;
        fragColor = vec4(color, scene.a);
        return;
    }
    float collapse = smoothstep(520.0, 650.0, t);
    float release = smoothstep(679.0, 708.0, t);
    float lens = smoothstep(140.0, 300.0, t) * (1.0 - smoothstep(632.0, 650.0, t));
    float reach = length(aspect) * 0.72;
    float locality = 1.0 - smoothstep(0.5, max(0.8, reach), r);
    float preserveCore = smoothstep(0.02, 0.075, r);
    // 宽幅径向收缩配合折射环，让地形轮廓出现可辨识弯曲，而非只让核心轻微抖动。
    float bend = -lens * (0.012 + 0.026 * collapse) * r / (r * r + 0.03);
    float ringRadius = mix(0.24, 0.115, collapse);
    float ringOffset = (r - ringRadius) / 0.055;
    bend += lens * 0.032 * ringOffset * exp(-ringOffset * ringOffset);
    bend += 0.032 * wave(r, clamp((t - 330.0) / 190.0, 0.0, 1.0), reach);
    bend += 0.045 * wave(r, clamp((650.0 - t) / 130.0, 0.0, 1.0), reach);
    bend += 0.055 * wave(r, clamp((t - 680.0) / 64.0, 0.0, 1.0), reach);
    bend = clamp(bend, -0.12, 0.12) * locality * preserveCore * Ritual.z;
    vec2 direction = radial / max(r, 0.001);
    vec2 uv = texCoord + direction * bend / aspect;
    vec2 edge = 0.5 / vec2(textureSize(DiffuseSampler, 0));
    vec4 scene = texture(DiffuseSampler, clamp(uv, edge, 1.0 - edge));
    float luminance = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    float star = (1.0 - smoothstep(0.04, 0.19, r)) * smoothstep(0.48, 0.9, luminance);
    float monochrome = smoothstep(330.0, 520.0, t) * (1.0 - release);
    float weight = Ritual.z * locality * (1.0 - star);
    vec3 color = mix(scene.rgb, vec3(luminance), 0.98 * monochrome * weight);
    // 黑白负责寂静感，曝光只作适度收束，避免过暗掩盖透镜造成的轮廓变形。
    color *= mix(1.0, Ritual.y, weight);
    fragColor = vec4(color, scene.a);
}
