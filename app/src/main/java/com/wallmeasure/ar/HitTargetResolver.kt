package com.wallmeasure.ar

import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import com.wallmeasure.domain.geometry.HitPointSmoother
import com.wallmeasure.domain.geometry.Mat4
import com.wallmeasure.domain.geometry.Ray3D
import com.wallmeasure.domain.geometry.Vec3
import com.wallmeasure.domain.geometry.WallPlane
import com.wallmeasure.domain.model.TrackingStatus

/**
 * Per-frame AR tracking, ray, hit-point, and projection data emitted by the GL thread
 * to the ViewModel and HUD.
 */
data class ArFrameSnapshot(
    val trackingStatus: TrackingStatus,
    val cameraPosition: Vec3?,
    val centerRay: Ray3D?,
    val hitPoint: Vec3?,
    val hitSourceIsDepth: Boolean,
    val detectedVerticalWallPlane: WallPlane?,
    val detectedFloorY: Float?,
    val viewProjection: Mat4?,
    val viewportWidth: Float,
    val viewportHeight: Float
)

/**
 * Resolves the highest-priority 3D target point at the center reticle using ARCore Depth API,
 * vertical/horizontal planes, and oriented feature points, smoothed against frame jitter.
 */
class HitTargetResolver(
    private val smoother: HitPointSmoother = HitPointSmoother()
) {
    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)

    fun reset() {
        smoother.reset()
    }

    fun resolve(
        frame: Frame,
        viewportWidth: Float,
        viewportHeight: Float,
        depthEnabled: Boolean
    ): ArFrameSnapshot {
        val camera = frame.camera
        val trackingState = camera.trackingState
        if (trackingState != TrackingState.TRACKING) {
            val status = when (camera.trackingFailureReason) {
                TrackingFailureReason.EXCESSIVE_MOTION -> TrackingStatus.LIMITED_MOTION
                TrackingFailureReason.INSUFFICIENT_LIGHT -> TrackingStatus.LIMITED_LIGHT
                TrackingFailureReason.INSUFFICIENT_FEATURES -> TrackingStatus.LIMITED_FEATURES
                else -> if (trackingState == TrackingState.PAUSED) {
                    TrackingStatus.PAUSED
                } else {
                    TrackingStatus.INITIALIZING
                }
            }
            return ArFrameSnapshot(
                trackingStatus = status,
                cameraPosition = null,
                centerRay = null,
                hitPoint = null,
                hitSourceIsDepth = false,
                detectedVerticalWallPlane = null,
                detectedFloorY = null,
                viewProjection = null,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight
            )
        }

        camera.getViewMatrix(viewMatrix, 0)
        camera.getProjectionMatrix(projMatrix, 0, 0.05f, 50f)
        val vp = Mat4.fromViewProjection(viewMatrix.copyOf(), projMatrix.copyOf())

        val pose = camera.pose
        val camPos = Vec3(pose.tx(), pose.ty(), pose.tz())
        val zAxis = pose.zAxis // ARCore camera looks down local -Z
        val centerRay = Ray3D.fromOriginAndDirection(
            origin = camPos,
            direction = Vec3(-zAxis[0], -zAxis[1], -zAxis[2])
        )

        val hits = frame.hitTest(viewportWidth * 0.5f, viewportHeight * 0.5f)
        var bestRawPoint: Vec3? = null
        var bestPriority = Int.MAX_VALUE
        var isDepthHit = false
        var verticalWallPlane: WallPlane? = null
        var floorY: Float? = null

        for (hit in hits) {
            val trackable = hit.trackable
            val hp = hit.hitPose
            val pt = Vec3(hp.tx(), hp.ty(), hp.tz())

            when (trackable) {
                is DepthPoint -> {
                    if (bestPriority > 0) {
                        bestPriority = 0
                        bestRawPoint = pt
                        isDepthHit = true
                    }
                }
                is Plane -> {
                    if (trackable.trackingState == TrackingState.TRACKING &&
                        trackable.isPoseInPolygon(hp)
                    ) {
                        if (trackable.type == Plane.Type.VERTICAL) {
                            val centerPose = trackable.centerPose
                            val n = centerPose.yAxis // Plane normal is local +Y in ARCore
                            verticalWallPlane = WallPlane.fromVerticalPlanePose(
                                origin = Vec3(centerPose.tx(), centerPose.ty(), centerPose.tz()),
                                normal = Vec3(n[0], n[1], n[2])
                            )?.orientedToward(camPos)
                            if (bestPriority > 1) {
                                bestPriority = 1
                                bestRawPoint = pt
                                isDepthHit = false
                            }
                        } else if (trackable.type == Plane.Type.HORIZONTAL_UPWARD_FACING) {
                            floorY = hp.ty()
                            if (bestPriority > 2) {
                                bestPriority = 2
                                bestRawPoint = pt
                                isDepthHit = false
                            }
                        }
                    }
                }
                is Point -> {
                    if (trackable.orientationMode ==
                        Point.OrientationMode.ESTIMATED_SURFACE_NORMAL &&
                        bestPriority > 3
                    ) {
                        bestPriority = 3
                        bestRawPoint = pt
                        isDepthHit = false
                    }
                }
            }
        }

        val smoothedPoint = bestRawPoint?.let { smoother.push(it) }
        val status = when {
            depthEnabled && isDepthHit -> TrackingStatus.TRACKING_DEPTH
            smoothedPoint != null -> TrackingStatus.TRACKING_PLANE
            else -> TrackingStatus.INITIALIZING
        }

        return ArFrameSnapshot(
            trackingStatus = status,
            cameraPosition = camPos,
            centerRay = centerRay,
            hitPoint = smoothedPoint,
            hitSourceIsDepth = isDepthHit,
            detectedVerticalWallPlane = verticalWallPlane,
            detectedFloorY = floorY,
            viewProjection = vp,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight
        )
    }
}
