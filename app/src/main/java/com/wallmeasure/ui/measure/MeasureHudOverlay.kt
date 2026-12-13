package com.wallmeasure.ui.measure

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wallmeasure.domain.geometry.WallUnitFormatter
import com.wallmeasure.domain.model.MeasureStep
import com.wallmeasure.domain.model.MeasurementUnit
import com.wallmeasure.domain.model.TrackingStatus
import kotlin.math.roundToInt

/**
 * Full-screen AR HUD overlay rendering projected 3D dimension labels, center aim reticle,
 * top status & unit/saved controls, and bottom measurement actions.
 */
@Composable
fun MeasureHudOverlay(
    state: ArMeasureUiState,
    onPrimaryAction: () -> Unit,
    onStartAddSection: () -> Unit,
    onUndo: () -> Unit,
    onReset: () -> Unit,
    onToggleUnit: () -> Unit,
    onOpenSavedSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // 1. Projected 2D dimension pills anchored to 3D wall edges and centers
        state.projectedLabels.forEach { label ->
            val accent = Color(label.accentHex)
            Surface(
                modifier = Modifier.offset {
                    IntOffset(
                        x = (label.screenX - 72f).roundToInt(),
                        y = (label.screenY - 26f).roundToInt()
                    )
                },
                shape = RoundedCornerShape(10.dp),
                color = Color(0xE00F172A),
                border = BorderStroke(1.dp, accent)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = label.text,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    if (label.subtitle != null) {
                        Text(
                            text = label.subtitle,
                            color = Color(0xFFCBD5E1),
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // 2. Center Aim Reticle (hidden when reviewing completed wall)
        if (state.step != MeasureStep.COMPLETE) {
            CenterReticle(
                locked = state.canPlacePoint,
                accentColor = when (state.step) {
                    MeasureStep.SECTION_START, MeasureStep.SECTION_END -> Color(0xFFA78BFA)
                    MeasureStep.PLACE_TOP -> Color(0xFF2DD4BF)
                    MeasureStep.SCANNING -> Color(0xFFF59E0B)
                    else -> Color(0xFF38BDF8)
                },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 3. Top Status Bar + Step Instruction Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackingPill(status = state.trackingStatus)

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Live Imperial / Metric toggle
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xCC0F172A),
                        border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onToggleUnit)
                    ) {
                        Text(
                            text = if (state.unit == MeasurementUnit.IMPERIAL) "ft / in" else "m",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }

                    // Saved Scans Sheet chip
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xCC0F172A),
                        border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenSavedSheet)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmarks,
                                contentDescription = "Saved scans",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Saved (${state.savedScans.size})",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Guidance Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xD60F172A),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Text(
                    text = stepInstruction(state.step),
                    color = Color(0xFFF8FAFC),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // 4. Bottom Live Summary + Action Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Optional "+ Add Section" floating chip whenever wall plane is locked/detected
            if (state.canStartSection) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xE01E1B4B),
                    border = BorderStroke(1.dp, Color(0xFFA78BFA)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onStartAddSection)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddBox,
                            contentDescription = "Add wall section",
                            tint = Color(0xFFC4B5FD),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (state.hasWallPlane) "Add Wall Section" else "Measure Section on Wall",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Live Readout Strip
            if (state.liveWidthMeters != null || state.measurement.hasAnyMeasurement) {
                LiveReadoutBar(state = state)
            }

            // Bottom Control Row: Undo | Primary Action | Reset
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xE00F172A),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onUndo,
                        enabled = state.canUndo
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            tint = if (state.canUndo) Color.White else Color(0x55FFFFFF)
                        )
                    }

                    Button(
                        onClick = onPrimaryAction,
                        enabled = state.canPlacePoint,
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when (state.step) {
                                MeasureStep.COMPLETE -> Color(0xFF10B981)
                                MeasureStep.SECTION_START, MeasureStep.SECTION_END -> Color(0xFF8B5CF6)
                                else -> MaterialTheme.colorScheme.primary
                            },
                            contentColor = Color.White
                        )
                    ) {
                        val icon = when (state.step) {
                            MeasureStep.COMPLETE -> Icons.Default.Save
                            MeasureStep.SECTION_END, MeasureStep.PLACE_TOP -> Icons.Default.Check
                            else -> null
                        }
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = primaryActionLabel(state.step),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(onClick = onReset) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset scan",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveReadoutBar(state: ArMeasureUiState) {
    val unit = state.unit
    val wText = state.liveWidthMeters?.let { WallUnitFormatter.formatLength(it, unit) } ?: "—"
    val hText = state.liveHeightMeters?.let { WallUnitFormatter.formatLength(it, unit) } ?: "—"
    val aText = state.liveAreaSquareMeters?.let { WallUnitFormatter.formatArea(it, unit) } ?: "—"
    val extraSections = state.measurement.sections.size

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xD80F172A),
        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetricReadout(label = "Width", value = wText)
            MetricReadout(label = "Height", value = hText)
            MetricReadout(label = "Area", value = aText, highlight = true)
            if (extraSections > 0) {
                MetricReadout(label = "Sections", value = extraSections.toString())
            }
        }
    }
}

@Composable
private fun MetricReadout(label: String, value: String, highlight: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = Color(0xFF94A3B8),
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = if (highlight) Color(0xFF5EEAD4) else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun TrackingPill(status: TrackingStatus) {
    val (label, dotColor) = when (status) {
        TrackingStatus.TRACKING_DEPTH -> "Depth Active" to Color(0xFF10B981)
        TrackingStatus.TRACKING_PLANE -> "Surface Ready" to Color(0xFF38BDF8)
        TrackingStatus.LIMITED_MOTION -> "Move Slower" to Color(0xFFF59E0B)
        TrackingStatus.LIMITED_LIGHT -> "Low Light" to Color(0xFFF59E0B)
        TrackingStatus.LIMITED_FEATURES -> "Point at Floor" to Color(0xFFF59E0B)
        TrackingStatus.PAUSED -> "Paused" to Color(0xFF94A3B8)
        TrackingStatus.INITIALIZING -> "Scanning…" to Color(0xFFF59E0B)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC0F172A),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CenterReticle(
    locked: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(44.dp)) {
        val radius = size.minDimension * 0.42f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = accentColor,
            radius = radius,
            center = center,
            style = Stroke(
                width = 3.dp.toPx(),
                pathEffect = if (locked) null else PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
            )
        )
        drawCircle(
            color = Color.White,
            radius = 3.5.dp.toPx(),
            center = center
        )
    }
}

private fun stepInstruction(step: MeasureStep): String = when (step) {
    MeasureStep.SCANNING -> "Move phone gently along the floor & baseboard"
    MeasureStep.PLACE_BOTTOM_LEFT -> "Aim at bottom-left corner (or section edge) & tap"
    MeasureStep.PLACE_BOTTOM_RIGHT -> "Pan right along baseboard to far corner & tap"
    MeasureStep.PLACE_TOP -> "Tilt up the wall to the ceiling (or target height) & tap"
    MeasureStep.SECTION_START -> "Aim at one corner of the wall section & tap"
    MeasureStep.SECTION_END -> "Move diagonally to opposite corner & tap"
    MeasureStep.COMPLETE -> "Wall measured! Tap Save Scan or Add Wall Section"
}

private fun primaryActionLabel(step: MeasureStep): String = when (step) {
    MeasureStep.SCANNING -> "Scanning…"
    MeasureStep.PLACE_BOTTOM_LEFT -> "Mark Corner 1"
    MeasureStep.PLACE_BOTTOM_RIGHT -> "Mark Corner 2"
    MeasureStep.PLACE_TOP -> "Mark Height"
    MeasureStep.SECTION_START -> "Start Section"
    MeasureStep.SECTION_END -> "Finish Section"
    MeasureStep.COMPLETE -> "Save Scan"
}
