package com.wallmeasure.ar.gl

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import com.wallmeasure.ar.ArFrameSnapshot
import com.wallmeasure.ar.ArSessionManager
import com.wallmeasure.ar.HitTargetResolver
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Coordinates ARCore frame updates on the GL thread, renders the camera background and
 * 3D measurement overlays, and emits [ArFrameSnapshot] to the ViewModel.
 */
class ArGlRenderer(
    private val context: Context,
    private val sessionManager: ArSessionManager,
    private val hitTargetResolver: HitTargetResolver,
    private val onFrameUpdate: (ArFrameSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private val backgroundRenderer = CameraBackgroundRenderer()
    private val overlayRenderer = WallOverlayRenderer()

    @Volatile
    var overlayState: RenderOverlayState = RenderOverlayState()

    @Volatile
    private var viewportWidth = 1

    @Volatile
    private var viewportHeight = 1

    @Volatile
    private var displayGeometryDirty = true

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.08f, 0.09f, 0.12f, 1.0f)
        backgroundRenderer.createOnGlThread()
        overlayRenderer.createOnGlThread()
        displayGeometryDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        displayGeometryDirty = true
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val session = sessionManager.session ?: return
        try {
            if (backgroundRenderer.textureId >= 0) {
                session.setCameraTextureName(backgroundRenderer.textureId)
            }
            if (displayGeometryDirty) {
                session.setDisplayGeometry(currentDisplayRotation(), viewportWidth, viewportHeight)
                displayGeometryDirty = false
            }

            val frame = session.update()
            backgroundRenderer.draw(frame)

            val snapshot = hitTargetResolver.resolve(
                frame = frame,
                viewportWidth = viewportWidth.toFloat(),
                viewportHeight = viewportHeight.toFloat(),
                depthEnabled = sessionManager.isDepthSupported
            )
            onFrameUpdate(snapshot)

            snapshot.viewProjection?.let { vp ->
                overlayRenderer.draw(vp, overlayState)
            }
        } catch (_: Exception) {
            // Session paused or camera temporarily unavailable during lifecycle transitions.
        }
    }

    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }
}
