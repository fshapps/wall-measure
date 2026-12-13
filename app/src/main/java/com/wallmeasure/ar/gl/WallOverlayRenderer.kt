package com.wallmeasure.ar.gl

import android.opengl.GLES20
import com.wallmeasure.domain.geometry.Mat4
import com.wallmeasure.domain.geometry.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Immutable 3D overlay scene handed to [WallOverlayRenderer] each frame. */
data class RenderOverlayState(
    val filledQuads: List<QuadOverlay> = emptyList(),
    val lines: List<LineOverlay> = emptyList(),
    val anchorPoints: List<PointOverlay> = emptyList()
)

data class QuadOverlay(
    val corners: List<Vec3>, // [BL, BR, TR, TL]
    val fillRgba: FloatArray,
    val borderRgba: FloatArray
)

data class LineOverlay(
    val start: Vec3,
    val end: Vec3,
    val rgba: FloatArray,
    val widthPx: Float = 6f
)

data class PointOverlay(
    val position: Vec3,
    val rgba: FloatArray,
    val sizePx: Float = 20f
)

internal object GlShaderUtils {
    fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }
}

/**
 * Lightweight OpenGL ES 2.0 renderer for 3D wall rectangles, tape ribbons,
 * vertical ceiling laser guides, and anchor pins.
 */
class WallOverlayRenderer {
    private var program = 0
    private var vpUniform = 0
    private var colorUniform = 0
    private var pointSizeUniform = 0
    private var isPointUniform = 0
    private var positionAttrib = 0

    fun createOnGlThread() {
        program = GlShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        vpUniform = GLES20.glGetUniformLocation(program, "u_ViewProj")
        colorUniform = GLES20.glGetUniformLocation(program, "u_Color")
        pointSizeUniform = GLES20.glGetUniformLocation(program, "u_PointSize")
        isPointUniform = GLES20.glGetUniformLocation(program, "u_IsPoint")
        positionAttrib = GLES20.glGetAttribLocation(program, "a_Position")
    }

    fun draw(viewProjection: Mat4, state: RenderOverlayState) {
        if (program == 0) return

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(vpUniform, 1, false, viewProjection.values, 0)
        GLES20.glEnableVertexAttribArray(positionAttrib)

        // 1. Filled translucent wall/section quads + crisp borders
        GLES20.glUniform1i(isPointUniform, 0)
        for (quad in state.filledQuads) {
            if (quad.corners.size != 4) continue
            val c = quad.corners
            val triBuf = toBuffer(listOf(c[0], c[1], c[2], c[0], c[2], c[3]))
            GLES20.glUniform4fv(colorUniform, 1, quad.fillRgba, 0)
            GLES20.glVertexAttribPointer(positionAttrib, 3, GLES20.GL_FLOAT, false, 0, triBuf)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)

            val loopBuf = toBuffer(c)
            GLES20.glLineWidth(6f)
            GLES20.glUniform4fv(colorUniform, 1, quad.borderRgba, 0)
            GLES20.glVertexAttribPointer(positionAttrib, 3, GLES20.GL_FLOAT, false, 0, loopBuf)
            GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, 4)
        }

        // 2. Live 3D tape ribbons & plumb vertical guides
        for (line in state.lines) {
            val buf = toBuffer(listOf(line.start, line.end))
            GLES20.glLineWidth(line.widthPx)
            GLES20.glUniform4fv(colorUniform, 1, line.rgba, 0)
            GLES20.glVertexAttribPointer(positionAttrib, 3, GLES20.GL_FLOAT, false, 0, buf)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        }

        // 3. Circular 3D anchor points
        GLES20.glUniform1i(isPointUniform, 1)
        for (pt in state.anchorPoints) {
            val buf = toBuffer(listOf(pt.position))
            GLES20.glUniform1f(pointSizeUniform, pt.sizePx)
            GLES20.glUniform4fv(colorUniform, 1, pt.rgba, 0)
            GLES20.glVertexAttribPointer(positionAttrib, 3, GLES20.GL_FLOAT, false, 0, buf)
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, 1)
        }

        GLES20.glDisableVertexAttribArray(positionAttrib)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun toBuffer(points: List<Vec3>): FloatBuffer {
        val bb = ByteBuffer.allocateDirect(points.size * 3 * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        for (p in points) {
            fb.put(p.x)
            fb.put(p.y)
            fb.put(p.z)
        }
        fb.position(0)
        return fb
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 u_ViewProj;
            uniform float u_PointSize;
            attribute vec3 a_Position;
            void main() {
                gl_Position = u_ViewProj * vec4(a_Position, 1.0);
                gl_PointSize = u_PointSize;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 u_Color;
            uniform int u_IsPoint;
            void main() {
                if (u_IsPoint == 1) {
                    vec2 d = gl_PointCoord - vec2(0.5);
                    float r = length(d);
                    if (r > 0.5) discard;
                    if (r < 0.28) {
                        gl_FragColor = vec4(1.0, 1.0, 1.0, u_Color.a);
                    } else {
                        gl_FragColor = u_Color;
                    }
                } else {
                    gl_FragColor = u_Color;
                }
            }
        """
    }
}
