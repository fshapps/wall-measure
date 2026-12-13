package com.wallmeasure.ar

import android.app.Activity
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException

sealed interface ArAvailabilityResult {
    data object Ready : ArAvailabilityResult
    data object InstallRequested : ArAvailabilityResult
    data class Unsupported(val message: String) : ArAvailabilityResult
}

/**
 * Wraps ARCore availability checks and Google Play Services for AR install prompts.
 */
class ArCoreAvailabilityChecker {
    private var installRequested = false

    fun ensureAvailable(activity: Activity): ArAvailabilityResult {
        return try {
            val availability = ArCoreApk.getInstance().checkAvailability(activity)
            if (availability.isUnsupported) {
                return ArAvailabilityResult.Unsupported(
                    "This device does not support ARCore. WallMeasure requires an ARCore-compatible Android device."
                )
            }

            when (ArCoreApk.getInstance().requestInstall(activity, !installRequested)) {
                ArCoreApk.InstallStatus.INSTALLED -> ArAvailabilityResult.Ready
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                    installRequested = true
                    ArAvailabilityResult.InstallRequested
                }
            }
        } catch (_: UnavailableUserDeclinedInstallationException) {
            ArAvailabilityResult.Unsupported(
                "Google Play Services for AR is required to measure walls in 3D."
            )
        } catch (_: UnavailableDeviceNotCompatibleException) {
            ArAvailabilityResult.Unsupported(
                "This device is not compatible with ARCore."
            )
        } catch (e: Exception) {
            ArAvailabilityResult.Unsupported(
                e.message ?: "Unable to initialize ARCore on this device."
            )
        }
    }
}
