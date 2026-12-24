package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Polyline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SurveyUiState
import com.example.data.UtmGeometry
import com.example.data.UtmPoint
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LtrText
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusBanner
import com.example.ui.theme.CoordMonoStyle

@Composable
fun DataInputScreen(
    state: SurveyUiState,
    onImportFile: (Uri, String?) -> Unit,
    onAddManual: (String, String, String) -> Boolean,
    onImportText: (String) -> Boolean,
    onToggleSelect: (Int) -> Unit,
    onDeletePoint: (Int) -> Unit,
    onClosePolygon: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var manualExpanded by rememberSaveable { mutableStateOf(false) }
    var pasteExpanded by rememberSaveable { mutableStateOf(false) }

    var nameInput by rememberSaveable { mutableStateOf("") }
    var eastingInput by rememberSaveable { mutableStateOf("") }
    var northingInput by rememberSaveable { mutableStateOf("") }
    var pasteText by rememberSaveable { mutableStateOf("") }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            }.getOrNull()
            onImportFile(uri, fileName)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // File import hero card
            item(key = "file_import") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SectionHeaderRow(
                            icon = Icons.Rounded.UploadFile,
                            title = stringResource(R.string.section_file_import),
                        )
                        Button(
                            onClick = {
                                openDocLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("choose_file_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.btn_choose_file))
                        }
                        Text(
                            text = stringResource(R.string.hint_file_formats),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.fileMessage.isNotBlank()) {
                            StatusBanner(
                                text = state.fileMessage,
                                icon = Icons.Rounded.Info,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            // Manual entry expandable card
            item(key = "manual_entry") {
                ExpandableInputCard(
                    title = stringResource(R.string.section_manual_entry),
                    icon = Icons.Rounded.EditLocationAlt,
                    expanded = manualExpanded,
                    onToggle = { manualExpanded = !manualExpanded },
                    testTag = "manual_entry_toggle",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text(stringResource(R.string.label_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_name_input"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = eastingInput,
                                    onValueChange = { eastingInput = it },
                                    label = { Text("X (شرقی)") },
                                    textStyle = CoordMonoStyle,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manual_x_input"),
                                )
                                OutlinedTextField(
                                    value = northingInput,
                                    onValueChange = { northingInput = it },
                                    label = { Text("Y (شمالی)") },
                                    textStyle = CoordMonoStyle,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manual_y_input"),
                                )
                            }
                        }
                        Button(
                            onClick = {
                                if (onAddManual(nameInput, eastingInput, northingInput)) {
                                    nameInput = ""
                                    eastingInput = ""
                                    northingInput = ""
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("manual_add_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_add))
                        }
                    }
                }
            }

            // Paste text expandable card
            item(key = "paste_text") {
                ExpandableInputCard(
                    title = stringResource(R.string.section_paste_text),
                    icon = Icons.Rounded.ContentPaste,
                    expanded = pasteExpanded,
                    onToggle = { pasteExpanded = !pasteExpanded },
                    testTag = "paste_text_toggle",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = pasteText,
                                onValueChange = { pasteText = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.placeholder_paste),
                                        style = CoordMonoStyle,
                                    )
                                },
                                textStyle = CoordMonoStyle,
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("paste_text_input"),
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                if (onImportText(pasteText)) {
                                    pasteText = ""
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("import_text_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddLocationAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_import_text))
                        }
                    }
                }
            }

            // Points list header
            item(key = "points_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionHeaderRow(
                        icon = Icons.Rounded.Polyline,
                        title = stringResource(R.string.section_points_list),
                        trailing = {
                            if (state.points.isNotEmpty()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(20.dp),
                                ) {
                                    Text(
                                        text = "${state.points.size} نقطه",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        },
                    )
                    Text(
                        text = stringResource(R.string.hint_points_select),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.points.isEmpty()) {
                item(key = "empty_points") {
                    EmptyStateCard(
                        icon = Icons.Rounded.AddLocationAlt,
                        title = stringResource(R.string.empty_points_title),
                        subtitle = stringResource(R.string.empty_points_subtitle),
                    )
                }
            } else {
                // Table header
                item(key = "table_header") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.label_name),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(0.75f),
                            )
                            Text(
                                text = "X / Y",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(1.45f),
                            )
                            Spacer(modifier = Modifier.width(120.dp))
                        }
                    }
                }

                itemsIndexed(
                    items = state.points,
                    key = { index, pt -> "${index}_${pt.name}_${pt.x}_${pt.y}" },
                ) { index, point ->
                    val selOrder = state.activeSelection.indexOf(index)
                    val isLast = index == state.points.lastIndex
                    PointRowItem(
                        point = point,
                        selectionOrder = if (selOrder >= 0) selOrder + 1 else null,
                        isLast = isLast,
                        onToggleSelect = { onToggleSelect(index) },
                        onDelete = { onDeletePoint(index) },
                    )
                }

                // Bottom action row
                item(key = "bottom_actions") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onClosePolygon,
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("input_close_polygon_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.activeSelection.isNotEmpty()) {
                                    "${stringResource(R.string.btn_close_polygon)} (${state.activeSelection.size})"
                                } else {
                                    stringResource(R.string.btn_close_polygon)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onClearAll,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (state.clearArmed) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                containerColor = if (state.clearArmed) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (state.clearArmed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clear_all_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (state.clearArmed) {
                                    stringResource(R.string.btn_clear_confirm)
                                } else {
                                    stringResource(R.string.btn_clear_all)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ExpandableInputCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun PointRowItem(
    point: UtmPoint,
    selectionOrder: Int?,
    isLast: Boolean,
    onToggleSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val isSelected = selectionOrder != null
    val shape = if (isLast) {
        RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
    } else {
        RoundedCornerShape(0.dp)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(0.75f)) {
                LtrText(
                    text = point.name,
                    bold = true,
                    color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                )
                if (point.height != 0.0) {
                    LtrText(
                        text = "H: ${UtmGeometry.formatNumber(point.height, 2)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                    )
                }
            }
            Column(modifier = Modifier.weight(1.45f)) {
                LtrText(
                    text = "X ${UtmGeometry.formatFixed(point.x, 3)}",
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                )
                LtrText(
                    text = "Y ${UtmGeometry.formatFixed(point.y, 3)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(124.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                if (isSelected) {
                    Button(
                        onClick = onToggleSelect,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 56.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = selectionOrder.toString(),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onToggleSelect,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.btn_select),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_delete_point),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
