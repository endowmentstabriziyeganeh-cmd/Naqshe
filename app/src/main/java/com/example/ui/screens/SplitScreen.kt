package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hexagon
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DivisionMode
import com.example.data.DivisionOption
import com.example.data.DivisionResult
import com.example.data.DivisionType
import com.example.data.PolygonInspection
import com.example.data.SurveyUiState
import com.example.data.UtmGeometry
import com.example.ui.components.CoordinatesTable
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LtrText
import com.example.ui.components.StatusBanner
import com.example.ui.theme.CoordMonoStyle
import com.example.ui.theme.UtmThemeTokens
import kotlin.math.hypot

@Composable
fun SplitScreen(
    state: SurveyUiState,
    onApplyDivision: (Int, DivisionOption) -> Unit,
    onInspect: (Int, Int) -> Unit,
    onClearInspection: () -> Unit,
    onDeletePolygon: (Int) -> Unit,
    onExportPolygon: (Int) -> Unit,
    onExportPiece: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            // Inspection card (if user tapped polygon or piece on map or piece chip)
            val inspection = state.inspection
            if (inspection != null && inspection.polygonIndex in state.polygons.indices) {
                item(key = "inspection_${inspection.polygonIndex}_${inspection.pieceIndex}") {
                    InspectionCard(
                        state = state,
                        inspection = inspection,
                        onInspect = onInspect,
                        onClose = onClearInspection,
                        onExportPolygon = onExportPolygon,
                        onExportPiece = onExportPiece,
                    )
                }
            }

            if (state.polygons.isEmpty()) {
                item(key = "empty_polys") {
                    EmptyStateCard(
                        icon = Icons.Rounded.ContentCut,
                        title = stringResource(R.string.empty_polys_title),
                        subtitle = stringResource(R.string.empty_polys_subtitle),
                    )
                }
            } else {
                itemsIndexed(
                    items = state.polygons,
                    key = { idx, ids -> "${idx}_${ids.joinToString(",")}" },
                ) { idx, ids ->
                    PolygonCard(
                        state = state,
                        polygonIndex = idx,
                        ids = ids,
                        onApplyDivision = { opt -> onApplyDivision(idx, opt) },
                        onInspectPiece = { pieceIdx -> onInspect(idx, pieceIdx) },
                        onDeletePolygon = { onDeletePolygon(idx) },
                    )
                }
            }

            item(key = "split_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectionCard(
    state: SurveyUiState,
    inspection: PolygonInspection,
    onInspect: (Int, Int) -> Unit,
    onClose: () -> Unit,
    onExportPolygon: (Int) -> Unit,
    onExportPiece: (Int, Int) -> Unit,
) {
    val polyIdx = inspection.polygonIndex
    val pieceIdx = inspection.pieceIndex
    val ids = state.polygons[polyIdx]
    val (divResult, allRows) = UtmGeometry.polygonAllRows(state.points, state.polygons, state.divisions, polyIdx)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Hexagon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (pieceIdx >= 0) {
                        "قطعه ${pieceIdx + 1} از پلی‌گون ${polyIdx + 1}"
                    } else {
                        "مشخصات پلی‌گون ${polyIdx + 1}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_info),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (pieceIdx >= 0 && divResult != null && pieceIdx in divResult.pieces.indices) {
                val piece = divResult.pieces[pieceIdx]
                val pList = UtmGeometry.piecePoints(state.points, state.polygons, state.divisions, polyIdx, pieceIdx)
                var perimeter = 0.0
                val sideLabels = pList.mapIndexed { j, p ->
                    val q = pList[(j + 1) % pList.size]
                    val d = hypot(q.x - p.x, q.y - p.y)
                    perimeter += d
                    "${p.name}–${q.name}: ${UtmGeometry.formatNumber(d)}"
                }

                Text(
                    text = "${UtmGeometry.formatNumber(piece.area)} ${stringResource(R.string.unit_sqm)}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${stringResource(R.string.label_perimeter)}: ${UtmGeometry.formatNumber(perimeter)} ${stringResource(R.string.unit_meter)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                sideLabels.forEach { label ->
                    LtrText(
                        text = label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                    )
                }
                CoordinatesTable(points = pList)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { onExportPiece(polyIdx, pieceIdx) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("export_piece_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_export_piece), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onInspect(polyIdx, -1) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.btn_show_whole_polygon), maxLines = 1)
                    }
                }
            } else {
                val metrics = UtmGeometry.calcPolygon(state.points, ids)
                Text(
                    text = "${ids.size} رأس، مساحت ${UtmGeometry.formatNumber(metrics.area)} ${stringResource(R.string.unit_sqm)}، محیط ${UtmGeometry.formatNumber(metrics.perimeter)} ${stringResource(R.string.unit_meter)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                metrics.sides.forEach { side ->
                    LtrText(
                        text = side.formattedLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Start,
                    )
                }
                CoordinatesTable(points = allRows)
                Button(
                    onClick = { onExportPolygon(polyIdx) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("export_polygon_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_export_polygon))
                }
            }

            if (divResult != null) {
                PieceChipsRow(
                    result = divResult,
                    selectedPieceIndex = pieceIdx,
                    onSelectPiece = { k -> onInspect(polyIdx, k) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PolygonCard(
    state: SurveyUiState,
    polygonIndex: Int,
    ids: List<Int>,
    onApplyDivision: (DivisionOption) -> Unit,
    onInspectPiece: (Int) -> Unit,
    onDeletePolygon: () -> Unit,
) {
    val key = UtmGeometry.polygonKey(ids)
    val savedOption = state.divisions[key]
    val metrics = remember(state.points, ids) { UtmGeometry.calcPolygon(state.points, ids) }
    val selfIntersecting = remember(state.points, ids) { UtmGeometry.hasSelfIntersection(state.points, ids) }
    val divResult: DivisionResult? = remember(state.points, ids, savedOption) {
        if (savedOption != null && savedOption.value != 0.0) {
            UtmGeometry.dividePolygon(state.points, ids, savedOption)
        } else {
            null
        }
    }

    var sidesExpanded by remember(key) { mutableStateOf(false) }
    var sideMenuExpanded by remember(key) { mutableStateOf(false) }

    var selectedSide by remember(key, savedOption) {
        mutableIntStateOf((savedOption?.sideIndex ?: 0).coerceIn(0, (ids.size - 1).coerceAtLeast(0)))
    }
    var selectedMode by remember(key, savedOption) {
        mutableStateOf(savedOption?.mode ?: DivisionMode.PARALLEL)
    }
    var selectedType by remember(key, savedOption) {
        mutableStateOf(savedOption?.type ?: DivisionType.BY_COUNT)
    }
    var valueText by remember(key, savedOption) {
        mutableStateOf(
            if (savedOption != null && savedOption.value > 0.0) {
                UtmGeometry.formatNumber(savedOption.value, 4).replace(",", "")
            } else {
                ""
            }
        )
    }
    var reverse by remember(key, savedOption) {
        mutableStateOf(savedOption?.reverse ?: false)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "پلی‌گون ${polygonIndex + 1}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDeletePolygon) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_polygon),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Area & Perimeter
            Text(
                text = "${UtmGeometry.formatNumber(metrics.area)} ${stringResource(R.string.unit_sqm)} (${UtmGeometry.formatNumber(metrics.area / 10_000.0, 4)} ${stringResource(R.string.unit_hectare)})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "${stringResource(R.string.label_perimeter)}: ${UtmGeometry.formatNumber(metrics.perimeter)} ${stringResource(R.string.unit_meter)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (selfIntersecting) {
                StatusBanner(
                    text = stringResource(R.string.warning_self_intersect),
                    icon = Icons.Rounded.Warning,
                    containerColor = UtmThemeTokens.extended.warningContainer,
                    contentColor = UtmThemeTokens.extended.onWarningContainer,
                )
            }

            // Expandable side lengths
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { sidesExpanded = !sidesExpanded }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Straighten,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.label_side_lengths),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (sidesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                        )
                    }
                    AnimatedVisibility(visible = sidesExpanded) {
                        Column(
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            metrics.sides.forEach { side ->
                                LtrText(
                                    text = side.formattedLabel,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Start,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Division Form
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.label_divide_polygon),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            // Base side exposed dropdown
            val currentSideLabel = if (ids.isNotEmpty()) {
                val safeIdx = selectedSide.coerceIn(0, ids.lastIndex)
                val p1 = state.points.getOrNull(ids[safeIdx])?.name ?: ""
                val p2 = state.points.getOrNull(ids[(safeIdx + 1) % ids.size])?.name ?: ""
                "ضلع $p1 – $p2"
            } else {
                ""
            }
            ExposedDropdownMenuBox(
                expanded = sideMenuExpanded,
                onExpandedChange = { sideMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = currentSideLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.label_base_side)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sideMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(
                    expanded = sideMenuExpanded,
                    onDismissRequest = { sideMenuExpanded = false },
                ) {
                    ids.forEachIndexed { k, ptId ->
                        val p1 = state.points.getOrNull(ptId)?.name ?: ""
                        val p2 = state.points.getOrNull(ids[(k + 1) % ids.size])?.name ?: ""
                        DropdownMenuItem(
                            text = { Text("ضلع $p1 – $p2") },
                            onClick = {
                                selectedSide = k
                                sideMenuExpanded = false
                            },
                        )
                    }
                }
            }

            // Mode segmented toggle (Parallel / Perpendicular)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedMode == DivisionMode.PARALLEL,
                    onClick = { selectedMode = DivisionMode.PARALLEL },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text(
                        text = stringResource(R.string.opt_parallel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SegmentedButton(
                    selected = selectedMode == DivisionMode.PERPENDICULAR,
                    onClick = { selectedMode = DivisionMode.PERPENDICULAR },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text(
                        text = stringResource(R.string.opt_perpendicular),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Type segmented toggle (By count / By area)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedType == DivisionType.BY_COUNT,
                    onClick = { selectedType = DivisionType.BY_COUNT },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text(
                        text = stringResource(R.string.opt_by_count),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SegmentedButton(
                    selected = selectedType == DivisionType.BY_AREA,
                    onClick = { selectedType = DivisionType.BY_AREA },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text(
                        text = stringResource(R.string.opt_by_area),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Value input
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text(stringResource(R.string.placeholder_count_or_area)) },
                    textStyle = CoordMonoStyle,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("divide_value_input_$polygonIndex"),
                )
            }

            // Reverse checkbox + Divide button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { reverse = !reverse },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = reverse,
                    onCheckedChange = { reverse = it },
                )
                Text(
                    text = stringResource(R.string.label_reverse),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            FilledTonalButton(
                onClick = {
                    val normalized = UtmGeometry.normalizeDigits(valueText).replace(Regex("[,٬]"), "")
                    val parsedVal = normalized.toDoubleOrNull() ?: -1.0
                    onApplyDivision(
                        DivisionOption(
                            sideIndex = selectedSide,
                            mode = selectedMode,
                            type = selectedType,
                            value = parsedVal,
                            reverse = reverse,
                        )
                    )
                },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("divide_apply_button_$polygonIndex"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.btn_divide))
            }

            // Validation error
            if (savedOption != null && savedOption.value != 0.0 && divResult == null) {
                StatusBanner(
                    text = stringResource(R.string.error_divide_invalid),
                    icon = Icons.Rounded.Warning,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            // Division results
            if (divResult != null) {
                if (divResult.hasMultiSegment) {
                    StatusBanner(
                        text = stringResource(R.string.warning_multi_piece),
                        icon = Icons.Rounded.Warning,
                        containerColor = UtmThemeTokens.extended.warningContainer,
                        contentColor = UtmThemeTokens.extended.onWarningContainer,
                    )
                }

                PieceChipsRow(
                    result = divResult,
                    selectedPieceIndex = if (state.inspection?.polygonIndex == polygonIndex) {
                        state.inspection.pieceIndex
                    } else {
                        -1
                    },
                    onSelectPiece = onInspectPiece,
                )

                Text(
                    text = stringResource(R.string.label_cut_points_coords),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val cutPts = UtmGeometry.cutPointsForPolygon(
                    points = state.points,
                    polygons = state.polygons,
                    divisions = state.divisions,
                    polygonIndex = polygonIndex,
                    result = divResult,
                )
                CoordinatesTable(points = cutPts)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PieceChipsRow(
    result: DivisionResult,
    selectedPieceIndex: Int,
    onSelectPiece: (Int) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        result.pieces.forEachIndexed { idx, piece ->
            val selected = idx == selectedPieceIndex
            FilterChip(
                selected = selected,
                onClick = { onSelectPiece(idx) },
                label = {
                    Text(
                        text = "قطعه ${idx + 1}: ${UtmGeometry.formatNumber(piece.area)} ${stringResource(R.string.unit_sqm_short)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}
