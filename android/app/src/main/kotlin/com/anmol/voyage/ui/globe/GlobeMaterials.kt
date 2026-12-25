package com.anmol.voyage.ui.globe

import android.content.res.AssetManager
import com.google.android.filament.Engine
import com.google.android.filament.Material
import java.nio.ByteBuffer

/**
 * The globe's materials, compiled at build time from `src/main/materials`.
 *
 * Unlit materials let the shared globe shader match SceneKit's lighting before
 * terrain relief, leaving outlines and markers independent of the sun.
 */
internal class GlobeMaterials private constructor(
    val country: Material,
    val ocean: Material,
    val outline: Material,
    val mark: Material,
) {

    fun destroy(engine: Engine) {
        engine.destroyMaterial(country)
        engine.destroyMaterial(ocean)
        engine.destroyMaterial(outline)
        engine.destroyMaterial(mark)
    }

    companion object {

        private const val DIRECTORY = "materials"

        @Volatile
        private var payloads: Payloads? = null

        private class Payloads(
            val country: ByteBuffer,
            val ocean: ByteBuffer,
            val outline: ByteBuffer,
            val mark: ByteBuffer,
        )

        /** Must run on the thread that owns [engine]. */
        fun build(engine: Engine, assets: AssetManager): GlobeMaterials {
            val compiled = payloads ?: Payloads(
                country = assets.material("country"),
                ocean = assets.material("ocean"),
                outline = assets.material("outline"),
                mark = assets.material("mark"),
            ).also { payloads = it }
            return GlobeMaterials(
                // duplicate() so each build reads from position 0 — Filament
                // consumes the buffer it is given.
                country = engine.material(compiled.country.duplicate()),
                ocean = engine.material(compiled.ocean.duplicate()),
                outline = engine.material(compiled.outline.duplicate()),
                mark = engine.material(compiled.mark.duplicate()),
            )
        }

        private fun AssetManager.material(name: String): ByteBuffer {
            val bytes = open("$DIRECTORY/$name.filamat").use { it.readBytes() }
            return ByteBuffer.allocateDirect(bytes.size).put(bytes).apply { flip() }
        }

        private fun Engine.material(payload: ByteBuffer): Material =
            Material.Builder().payload(payload, payload.remaining()).build(this)
    }
}
