package com.wallmeasure.ar

import android.app.Activity
import com.google.ar.core.Config
import com.google.ar.core.Session

/**
 * Manages the ARCore [Session] lifecycle, configuring horizontal + vertical plane finding
 * and automatic Depth API when supported by the device.
 */
class ArSessionManager {
    @Volatile
    var session: Session? = null
        private set

    @Volatile
    var isDepthSupported: Boolean = false
        private set

    fun resume(activity: Activity): Result<Session> = runCatching {
        val activeSession = session ?: Session(activity).also { created ->
            configure(created)
            session = created
        }
        activeSession.resume()
        activeSession
    }

    fun pause() {
        runCatching { session?.pause() }
    }

    fun close() {
        runCatching { session?.close() }
        session = null
    }

    private fun configure(arSession: Session) {
        val depthSupported = arSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
        isDepthSupported = depthSupported

        val config = arSession.config.apply {
            planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
            depthMode = if (depthSupported) {
                Config.DepthMode.AUTOMATIC
            } else {
                Config.DepthMode.DISABLED
            }
            focusMode = Config.FocusMode.AUTO
            updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
            lightEstimationMode = Config.LightEstimationMode.DISABLED
        }
        arSession.configure(config)
    }
}
