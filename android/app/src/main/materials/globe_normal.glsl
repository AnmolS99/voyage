// Mesh positions are radial directions in world space. Ignore camera translation.
vec3 globeNormal(vec3 position) {
    return normalize(mat3(getViewFromWorldMatrix()) * position);
}
