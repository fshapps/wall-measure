package com.wallmeasure.ui.measure

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wallmeasure.domain.geometry.WallUnitFormatter
import com.wallmeasure.domain.model.MeasurementUnit
import com.wallmeasure.domain.model.SavedWallScan
import com.wallmeasure.domain.model.WallMeasurement
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dialog prompting the user to name and save the active wall & section measurement.
 */
@Composable
fun SaveScanDialog(
    defaultName: String,
    measurement: WallMeasurement,
    unit: MeasurementUnit,
    onDismiss: () -> Unit,
    onConfirmSave: (String) -> Unit
) {
    var nameText by remember(defaultName) { mutableStateOf(defaultName) }
    val primary = measurement.primaryWall ?: measurement.sections.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Wall Scan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Scan Name") },
                    placeholder = { Text("e.g., Living Room North Wall") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (primary != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = WallUnitFormatter.formatDimensions(
                                    primary.widthMeters,
                                    primary.heightMeters,
                                    unit
                                ),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Area: ${WallUnitFormatter.formatArea(primary.areaSquareMeters, unit)}",
                                color = MaterialTheme.colorScheme.primary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                            val extraCount = if (measurement.primaryWall != null) {
                                measurement.sections.size
                            } else {
                                (measurement.sections.size - 1).coerceAtLeast(0)
                            }
                            if (extraCount > 0) {
                                Text(
                                    text = "+ $extraCount measured section${if (extraCount > 1) "s" else ""}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmSave(nameText) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * In-screen bottom sheet listing all saved named wall scans with expandable sections,
 * clipboard copy, rename, and delete actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScansSheet(
    scans: List<SavedWallScan>,
    unit: MeasurementUnit,
    onDismiss: () -> Unit,
    onRename: (scanId: String, newName: String) -> Unit,
    onDelete: (scanId: String) -> Unit,
    onCopiedFeedback: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var renamingScan by remember { mutableStateOf<SavedWallScan?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Saved Wall Scans",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${scans.size} saved",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (scans.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No saved scans yet. Measure a wall or section and tap Save Scan to keep it here for future reference.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(scans, key = { it.id }) { scan ->
                        SavedScanCard(
                            scan = scan,
                            unit = unit,
                            onCopy = {
                                val summary = WallUnitFormatter.formatScanSummary(scan, unit)
                                clipboard.setText(AnnotatedString(summary))
                                onCopiedFeedback("Copied \"${scan.name}\" to clipboard")
                            },
                            onRenameClick = { renamingScan = scan },
                            onDeleteClick = { onDelete(scan.id) }
                        )
                    }
                }
            }
        }
    }

    renamingScan?.let { target ->
        var editedName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingScan = null },
            title = { Text("Rename Scan") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Scan Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(target.id, editedName)
                        renamingScan = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingScan = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SavedScanCard(
    scan: SavedWallScan,
    unit: MeasurementUnit,
    onCopy: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val dateLabel = remember(scan.timestampMillis) {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date(scan.timestampMillis))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = scan.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = dateLabel,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy summary",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onRenameClick, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename scan",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDeleteClick, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete scan",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = WallUnitFormatter.formatDimensions(scan.widthMeters, scan.heightMeters, unit),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color.White
                )
                Text(
                    text = WallUnitFormatter.formatArea(scan.areaSquareMeters, unit),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (scan.sections.isNotEmpty()) {
                HorizontalDivider(color = Color(0x22FFFFFF))
                scan.sections.forEach { sec ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sec.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFE2E8F0)
                            )
                            sec.heightAboveFloorMeters?.takeIf { it >= 0.02f }?.let { h ->
                                Text(
                                    text = "${WallUnitFormatter.formatLength(h, unit)} above floor",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = "${WallUnitFormatter.formatDimensions(sec.widthMeters, sec.heightMeters, unit)} • ${WallUnitFormatter.formatArea(sec.areaSquareMeters, unit)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFFC4B5FD)
                        )
                    }
                }
            }
        }
    }
}
