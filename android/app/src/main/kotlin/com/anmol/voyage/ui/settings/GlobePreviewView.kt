package com.anmol.voyage.ui.settings

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import com.anmol.voyage.data.EarthTextureCache
import com.anmol.voyage.globe.GlobeCamera
import com.anmol.voyage.state.GlobeStyle
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * The large globe in Settings: one sphere, traced in a fragment shader, drawn
 * only when it turns. Plain GLES rather than Filament, whose one engine is
 * Home's, and gone with the dialog that shows it.
 */
internal class GlobePreviewView(context: Context, style: GlobeStyle) : GLSurfaceView(context) {

    private val renderer = GlobePreviewRenderer(style) {
        context.assets.open(LIGHT_SHADER_ASSET).bufferedReader().use { it.readText() }
    }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(true)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun show(camera: GlobeCamera) {
        renderer.camera = camera
        requestRender()
    }

    private companion object {
        /** `shared/shaders/globe.glsl`. */
        const val LIGHT_SHADER_ASSET = "globe.glsl"
    }
}

private class GlobePreviewRenderer(
    private val style: GlobeStyle,
    private val lightShader: () -> String,
) : GLSurfaceView.Renderer {

    @Volatile
    var camera: GlobeCamera = GlobePreviewMotion.HOME

    private var program = 0
    private var pose = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        program = 0
        if (!uploadTexture()) return
        program = link(VERTEX_SHADER, FRAGMENT_HEADER + lightShader() + FRAGMENT_MAIN)
        pose = GLES30.glGetUniformLocation(program, "pose")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = GLES30.glViewport(0, 0, width, height)

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (program == 0) return
        val camera = camera
        GLES30.glUseProgram(program)
        GLES30.glUniform2f(
            pose,
            Math.toRadians(camera.latitude).toFloat(),
            Math.toRadians(camera.longitude).toFloat(),
        )
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun uploadTexture(): Boolean {
        val bitmap = EarthTextureCache.shared.decodeForPreview(style) ?: return false
        val texture = IntArray(1).also { GLES30.glGenTextures(1, it, 0) }[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return true
    }

    /** The linked program, or 0, which leaves the still showing. */
    private fun link(vertex: String, fragment: String): Int {
        val program = GLES30.glCreateProgram()
        for ((type, source) in listOf(GLES30.GL_VERTEX_SHADER to vertex, GLES30.GL_FRAGMENT_SHADER to fragment)) {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, source)
            GLES30.glCompileShader(shader)
            GLES30.glAttachShader(program, shader)
            GLES30.glDeleteShader(shader)
        }
        GLES30.glLinkProgram(program)
        val linked = IntArray(1).also { GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, it, 0) }[0]
        if (linked != 0) return program
        Log.w("GlobePreview", "could not link: ${GLES30.glGetProgramInfoLog(program)}")
        GLES30.glDeleteProgram(program)
        return 0
    }
}

private const val VERTEX_SHADER = """#version 300 es
out highp vec2 point;
void main() {
    vec2 corner = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
    // VIEW_RADIUS in generate_globe_previews.py
    point = corner * 1.02;
    gl_Position = vec4(corner, 0.0, 1.0);
}
"""

private const val FRAGMENT_HEADER = """#version 300 es
precision highp float;
"""

private const val FRAGMENT_MAIN = """
in highp vec2 point;
uniform vec2 pose;
uniform sampler2D earth;
out vec4 color;

const float PI = 3.14159265;

void main() {
    float radius = length(point);
    float edge = fwidth(radius);
    vec3 normal = vec3(point, sqrt(max(0.0, 1.0 - radius * radius)));

    float s = sin(pose.x);
    float c = cos(pose.x);
    float north = normal.y * c + normal.z * s;
    float toward = normal.z * c - normal.y * s;
    vec2 uv = vec2((atan(normal.x, toward) + pose.y) / (2.0 * PI) + 0.5, 0.5 - asin(clamp(north, -1.0, 1.0)) / PI);

    // Longitude jumps a whole turn behind the pole, which would pick the smallest mipmap there
    vec2 dx = dFdx(uv);
    vec2 dy = dFdy(uv);
    dx.x -= round(dx.x);
    dy.x -= round(dy.x);

    float alpha = 1.0 - smoothstep(1.0 - edge, 1.0, radius);
    color = vec4(globeLight(textureGrad(earth, uv, dx, dy).rgb, normal) * alpha, alpha);
}
"""
