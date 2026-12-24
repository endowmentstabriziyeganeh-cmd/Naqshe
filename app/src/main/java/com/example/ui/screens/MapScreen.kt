package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Polyline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Coord2D
import com.example.data.SurveyUiState
import com.example.data.UtmGeometry
import com.example.ui.components.StatusBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.UtmThemeTokens
import com.example.ui.theme.VazirmatnFontFamily
import kotlin.math.ceil
import kotlin.math.hypot

@Composable
fun MapScreen(
    state: SurveyUiState,
    onCanvasSizeChanged: (Float, Float) -> Unit,
    onPanBy: (Float, Float) -> Unit,
    onZoomBy: (Double, Float, Float, Float, Float) -> Unit,
    onPointTapped: (Int) -> Unit,
    onEmptyTapped: (Double, Double, Float, Float) -> Unit,
    onClosePolygon: () -> Unit,
    onUndoVertex: () -> Unit,
    onConnectAll: () -> Unit,
    onFitAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val latestState by rememberUpdatedState(state)
    val latestOnPan by rememberUpdatedState(onPanBy)
    val latestOnZoom by rememberUpdatedState(onZoomBy)
    val latestOnPointTap by rememberUpdatedState(onPointTapped)
    val latestOnEmptyTap by rememberUpdatedState(onEmptyTapped)

    val gridColor = UtmThemeTokens.extended.gridLine
    val mapBgColor = UtmThemeTokens.extended.mapBackground
    val accentColor = MaterialTheme.colorScheme.primary
    val markColor = MaterialTheme.colorScheme.secondary
    val inkColor = MaterialTheme.colorScheme.onSurface
    val mutedInk = UtmThemeTokens.extended.mutedInk

    val labelStyle = remember(inkColor) {
        TextStyle(
            fontFamily = VazirmatnFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = inkColor,
        )
    }
    val monoLabelStyle = remember(inkColor) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = inkColor,
        )
    }
    val markLabelStyle = remember(markColor) {
        TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = markColor,
        )
    }
    val gridLabelStyle = remember(mutedInk) {
        TextStyle(
            fontFamily = VazirmatnFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = mutedInk,
        )
    }

    val tapSlopPx = with(density) { 10.dp.toPx() }
    val hitRadiusPx = with(density) { 32.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(16f, 10f), 0f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Drafting Canvas Area
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = mapBgColor,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .onSizeChanged { size ->
                            canvasSize = size
                            onCanvasSizeChanged(size.width.toFloat(), size.height.toFloat())
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                var totalMovement = 0f
                                var multiTouchUsed = false
                                var lastTapPos = firstDown.position

                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        multiTouchUsed = true
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = false)
                                        if (zoom != 1f && centroid != Offset.Unspecified) {
                                            latestOnZoom(
                                                zoom.toDouble(),
                                                centroid.x,
                                                centroid.y,
                                                size.width.toFloat(),
                                                size.height.toFloat(),
                                            )
                                        }
                                        if (pan != Offset.Zero) {
                                            latestOnPan(pan.x, pan.y)
                                        }
                                        event.changes.forEach { it.consume() }
                                        totalMovement = tapSlopPx + 100f
                                    } else if (pressedCount == 1) {
                                        val change = event.changes.firstOrNull { it.pressed }
                                        if (change != null) {
                                            val delta = change.position - change.previousPosition
                                            totalMovement += hypot(delta.x, delta.y)
                                            if (totalMovement > 2f && !multiTouchUsed) {
                                                latestOnPan(delta.x, delta.y)
                                                change.consume()
                                            }
                                            lastTapPos = change.position
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                if (!multiTouchUsed && totalMovement <= tapSlopPx) {
                                    val st = latestState
                                    val v = st.viewport
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    if (st.points.isNotEmpty() && v.scale > 0.0) {
                                        var bestIdx = -1
                                        var bestDist = hitRadiusPx
                                        st.points.forEachIndexed { idx, pt ->
                                            val sx = (w / 2.0 + (pt.x - v.centerX) * v.scale).toFloat()
                                            val sy = (h / 2.0 - (pt.y - v.centerY) * v.scale).toFloat()
                                            val d = hypot(sx - lastTapPos.x, sy - lastTapPos.y)
                                            if (d < bestDist) {
                                                bestDist = d
                                                bestIdx = idx
                                            }
                                        }
                                        if (bestIdx >= 0) {
                                            latestOnPointTap(bestIdx)
                                        } else {
                                            latestOnEmptyTap(
                                                lastTapPos.x.toDouble(),
                                                lastTapPos.y.toDouble(),
                                                w,
                                                h,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        .testTag("utm_map_canvas"),
                ) {
                    val w = size.width
                    val h = size.height
                    val v = state.viewport
                    if (w <= 0f || h <= 0f || v.scale <= 0.0) return@Canvas

                    fun toScreen(x: Double, y: Double): Offset = Offset(
                        x = (w / 2.0 + (x - v.centerX) * v.scale).toFloat(),
                        y = (h / 2.0 - (y - v.centerY) * v.scale).toFloat(),
                    )

                    // Metric adaptive grid
                    val step = UtmGeometry.computeGridStep(v.scale, targetPx = with(density) { 64.dp.toPx().toDouble() })
                    val startX = ceil((v.centerX - w / 2.0 / v.scale) / step) * step
                    val endX = v.centerX + w / 2.0 / v.scale
                    var gx = startX
                    while (gx <= endX && step > 0.0) {
                        val sx = toScreen(gx, v.centerY).x
                        drawLine(
                            color = gridColor,
                            start = Offset(sx, 0f),
                            end = Offset(sx, h),
                            strokeWidth = 1f,
                        )
                        gx += step
                    }

                    val startY = ceil((v.centerY - h / 2.0 / v.scale) / step) * step
                    val endY = v.centerY + h / 2.0 / v.scale
                    var gy = startY
                    while (gy <= endY && step > 0.0) {
                        val sy = toScreen(v.centerX, gy).y
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, sy),
                            end = Offset(w, sy),
                            strokeWidth = 1f,
                        )
                        gy += step
                    }

                    // Existing closed polygons
                    state.polygons.forEach { ids ->
                        if (ids.size < 3) return@forEach
                        val path = Path()
                        ids.forEachIndexed { idx, ptId ->
                            val pt = state.points.getOrNull(ptId) ?: return@forEach
                            val off = toScreen(pt.x, pt.y)
                            if (idx == 0) path.moveTo(off.x, off.y) else path.lineTo(off.x, off.y)
                        }
                        path.close()
                        drawPath(path = path, color = accentColor.copy(alpha = 0.16f))
                        drawPath(
                            path = path,
                            color = accentColor,
                            style = Stroke(width = 4f, join = StrokeJoin.Round),
                        )
                    }

                    // Division lines, piece numbers, cut points
                    state.polygons.forEachIndexed { polyIdx, ids ->
                        val opt = state.divisions[UtmGeometry.polygonKey(ids)] ?: return@forEachIndexed
                        val div = UtmGeometry.dividePolygon(state.points, ids, opt) ?: return@forEachIndexed

                        div.cutLines.forEach { seg ->
                            var j = 0
                            while (j + 1 < seg.size) {
                                drawLine(
                                    color = markColor,
                                    start = toScreen(seg[j].x, seg[j].y),
                                    end = toScreen(seg[j + 1].x, seg[j + 1].y),
                                    strokeWidth = 3f,
                                    pathEffect = dashEffect,
                                    cap = StrokeCap.Round,
                                )
                                j += 2
                            }
                        }

                        div.pieces.forEachIndexed { pieceIdx, piece ->
                            val cOff = toScreen(piece.centroid.x, piece.centroid.y)
                            val measured = textMeasurer.measure((pieceIdx + 1).toString(), markLabelStyle)
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(
                                    cOff.x - measured.size.width / 2f,
                                    cOff.y - measured.size.height / 2f,
                                ),
                            )
                        }

                        val cutPts = UtmGeometry.cutPointsForPolygon(
                            points = state.points,
                            polygons = state.polygons,
                            divisions = state.divisions,
                            polygonIndex = polyIdx,
                            result = div,
                        )
                        cutPts.forEach { q ->
                            val qOff = toScreen(q.x, q.y)
                            drawCircle(color = mapBgColor, radius = 8f, center = qOff)
                            drawCircle(color = markColor, radius = 5.5f, center = qOff)
                            val m = textMeasurer.measure(q.name, markLabelStyle)
                            drawText(
                                textLayoutResult = m,
                                topLeft = Offset(qOff.x + 8f, qOff.y + 4f),
                            )
                        }
                    }

                    // Highlight inspected piece if any
                    val inspection = state.inspection
                    if (inspection != null && inspection.pieceIndex >= 0 && inspection.polygonIndex in state.polygons.indices) {
                        val ids = state.polygons[inspection.polygonIndex]
                        val opt = state.divisions[UtmGeometry.polygonKey(ids)]
                        val div = if (opt != null) UtmGeometry.dividePolygon(state.points, ids, opt) else null
                        val piece = div?.pieces?.getOrNull(inspection.pieceIndex)
                        if (piece != null && piece.vertices.size >= 3) {
                            val hiPath = Path()
                            piece.vertices.forEachIndexed { idx, vtx ->
                                val off = toScreen(vtx.x, vtx.y)
                                if (idx == 0) hiPath.moveTo(off.x, off.y) else hiPath.lineTo(off.x, off.y)
                            }
                            hiPath.close()
                            drawPath(path = hiPath, color = markColor.copy(alpha = 0.28f))
                            drawPath(
                                path = hiPath,
                                color = markColor,
                                style = Stroke(width = 4.5f, join = StrokeJoin.Round),
                            )
                        }
                    }

                    // Active selection polyline
                    if (state.activeSelection.isNotEmpty()) {
                        val curPath = Path()
                        state.activeSelection.forEachIndexed { idx, ptId ->
                            val pt = state.points.getOrNull(ptId) ?: return@forEachIndexed
                            val off = toScreen(pt.x, pt.y)
                            if (idx == 0) curPath.moveTo(off.x, off.y) else curPath.lineTo(off.x, off.y)
                        }
                        if (state.activeSelection.size >= 2) {
                            drawPath(
                                path = curPath,
                                color = markColor,
                                style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }

                    // Survey points & labels
                    state.points.forEachIndexed { idx, pt ->
                        val off = toScreen(pt.x, pt.y)
                        val selIdx = state.activeSelection.indexOf(idx)
                        val isSel = selIdx >= 0
                        val dotColor = if (isSel) markColor else inkColor
                        drawCircle(color = mapBgColor, radius = if (isSel) 11f else 9f, center = off)
                        drawCircle(color = dotColor, radius = if (isSel) 7.5f else 6f, center = off)
                        val label = if (isSel) "${pt.name} (${selIdx + 1})" else pt.name
                        val measured = textMeasurer.measure(label, if (isSel) markLabelStyle else monoLabelStyle)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(off.x - measured.size.width / 2f, off.y - measured.size.height - 10f),
                        )
                    }

                    // Grid scale label (bottom-right)
                    val gridText = "شبکه: ${UtmGeometry.formatNumber(step, 2)} متر"
                    val gridMeasured = textMeasurer.measure(gridText, gridLabelStyle)
                    drawText(
                        textLayoutResult = gridMeasured,
                        topLeft = Offset(
                            w - gridMeasured.size.width - 14f,
                            h - gridMeasured.size.height - 10f,
                        ),
                    )
                }

                // North Arrow badge (top-left)
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "N ↑",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                // Floating Zoom controls (top-right)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 2.dp,
                    ) {
                        IconButton(
                            onClick = {
                                onZoomBy(1.35, canvasSize.width / 2f, canvasSize.height / 2f, canvasSize.width.toFloat(), canvasSize.height.toFloat())
                            },
                            modifier = Modifier.testTag("map_zoom_in_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_zoom_in),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        tonalElevation = 2.dp,
                    ) {
                        IconButton(
                            onClick = {
                                onZoomBy(1.0 / 1.35, canvasSize.width / 2f, canvasSize.height / 2f, canvasSize.width.toFloat(), canvasSize.height.toFloat())
                            },
                            modifier = Modifier.testTag("map_zoom_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = stringResource(R.string.cd_zoom_out),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Empty overlay
                if (state.points.isEmpty()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Map,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Text(
                                text = stringResource(R.string.empty_map_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // Status line
        StatusBanner(
            text = state.mapMessage,
            icon = Icons.Rounded.Info,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )

        // 2x2 Action buttons grid matching HTML reference
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onClosePolygon,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("map_close_polygon_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_close_polygon),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onUndoVertex,
                enabled = state.activeSelection.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("map_undo_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_undo_vertex),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onConnectAll,
                enabled = state.points.size >= 3,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("map_connect_all_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Polyline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_connect_all),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onFitAll,
                enabled = state.points.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("map_fit_all_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CenterFocusStrong,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.btn_fit_all),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
