// GlobeScene's camera-relative sun and ambient fill, in linear light.
vec3 globeLight(vec3 base, vec3 normal) {
    vec3 sun = normalize(vec3(1.0, 1.0, 2.0));
    float light = 0.08 + 0.8 * max(0.0, dot(normal, sun));
    // Combine sRGB decode and encode into one scale above the linear toe.
    vec3 encoded = (base + 0.055) * pow(light, 1.0 / 2.4) - 0.055;
    if (min(min(encoded.r, encoded.g), encoded.b) >= 0.04045) return encoded;
    vec3 linear = mix(pow((base + 0.055) / 1.055, vec3(2.4)), base / 12.92, step(base, vec3(0.04045)));
    return mix(encoded, linear * light * 12.92, step(encoded, vec3(0.04045)));
}
