package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppTab
import com.example.data.Coord2D
import com.example.data.DivisionOption
import com.example.data.ExportPayload
import com.example.data.PolygonInspection
import com.example.data.SurveyData
import com.example.data.SurveyRepository
import com.example.data.SurveyUiState
import com.example.data.UtmGeometry
import com.example.data.ViewportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SurveyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SurveyRepository(application)
    private val _uiState = MutableStateFlow(SurveyUiState())
    val uiState: StateFlow<SurveyUiState> = _uiState.asStateFlow()

    private var clearArmJob: Job? = null
    private var lastCanvasWidth: Float = 0f
    private var lastCanvasHeight: Float = 0f

    init {
        viewModelScope.launch {
            val saved = repository.load()
            if (saved.points.isNotEmpty() || saved.polygons.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        points = saved.points,
                        polygons = saved.polygons,
                        activeSelection = saved.activeSelection.filter { it in saved.points.indices },
                        divisions = saved.divisions,
                        pendingRefit = saved.points.isNotEmpty(),
                    )
                }
            }
        }
    }

    private fun persistCurrent() {
        val snapshot = _uiState.value
        val data = SurveyData(
            points = snapshot.points,
            polygons = snapshot.polygons,
            activeSelection = snapshot.activeSelection,
            divisions = snapshot.divisions,
        )
        viewModelScope.launch { repository.save(data) }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun addManualPoint(name: String, easting: String, northing: String, elevation: String = ""): Boolean {
        val safeName = name.trim().replace(Regex("[\\s,]+"), "-")
        val line = buildString {
            if (safeName.isNotEmpty()) {
                append(safeName).append(' ')
            }
            append(easting.trim()).append(' ').append(northing.trim())
            if (elevation.trim().isNotEmpty()) {
                append(' ').append(elevation.trim())
            }
        }
        return addLines(line) > 0
    }

    fun importPastedText(text: String): Boolean = addLines(text) > 0

    fun importFromUri(uri: Uri, displayName: String?) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        UtmGeometry.decodeTextBytes(bytes)
                    } ?: error("Cannot open stream")
                }
            }
            result.onSuccess { content ->
                val count = addLines(content, sourcePrefix = displayName)
                if (count > 0) {
                    _uiState.update { it.copy(activeTab = AppTab.MAP, pendingRefit = true) }
                }
            }.onFailure {
                _uiState.update {
                    it.copy(fileMessage = "فایل باز نشد. متن آن را کپی و در کادر بالا بچسبانید.")
                }
            }
        }
    }

    private fun addLines(text: String, sourcePrefix: String? = null): Int {
        val current = _uiState.value
        val parsed = UtmGeometry.parseLines(text, current.points.size)
        val ok = parsed.addedPoints.size
        val bad = parsed.skippedLines
        val baseMessage = buildString {
            append(ok).append(" نقطه اضافه شد")
            if (bad > 0) {
                append("؛ ").append(bad).append(" خط خوانده نشد (X باید ۶ رقمی و Y شمالی باشد).")
            } else {
                append('.')
            }
        }
        val fileMsg = if (!sourcePrefix.isNullOrBlank()) "$sourcePrefix: $baseMessage" else baseMessage

        _uiState.update { state ->
            val newPoints = state.points + parsed.addedPoints
            val shouldRefit = ok > 0
            val nextViewport = if (shouldRefit && lastCanvasWidth > 0f && lastCanvasHeight > 0f) {
                UtmGeometry.fitViewport(newPoints, lastCanvasWidth, lastCanvasHeight)
            } else {
                state.viewport
            }
            state.copy(
                points = newPoints,
                mapMessage = baseMessage,
                fileMessage = fileMsg,
                viewport = nextViewport,
                pendingRefit = shouldRefit && (lastCanvasWidth <= 0f || lastCanvasHeight <= 0f),
            )
        }
        if (ok > 0) persistCurrent()
        return ok
    }

    fun togglePointSelection(index: Int) {
        _uiState.update { state ->
            if (index !in state.points.indices) return@update state
            val nextSelection = if (state.activeSelection.contains(index)) {
                state.activeSelection.filter { it != index }
            } else {
                state.activeSelection + index
            }
            state.copy(
                activeSelection = nextSelection,
                mapMessage = "${nextSelection.size} رأس انتخاب شد.",
            )
        }
        persistCurrent()
    }

    fun onMapPointTapped(index: Int) {
        val state = _uiState.value
        if (index !in state.points.indices) return
        if (state.activeSelection.size >= 3 && index == state.activeSelection.first()) {
            closeActivePolygon(navigateToMap = false)
            return
        }
        if (!state.activeSelection.contains(index)) {
            _uiState.update { cur ->
                val next = cur.activeSelection + index
                cur.copy(
                    activeSelection = next,
                    mapMessage = "${next.size} رأس انتخاب شد.",
                )
            }
            persistCurrent()
        }
    }

    fun onMapEmptyTapped(tapX: Double, tapY: Double, canvasWidth: Float, canvasHeight: Float) {
        val state = _uiState.value
        val v = state.viewport
        fun worldToScreen(c: Coord2D): Coord2D = Coord2D(
            x = canvasWidth / 2.0 + (c.x - v.centerX) * v.scale,
            y = canvasHeight / 2.0 - (c.y - v.centerY) * v.scale,
        )
        val polyIdx = UtmGeometry.findPolygonAt(
            points = state.points,
            polygons = state.polygons,
            worldToScreen = ::worldToScreen,
            tapX = tapX,
            tapY = tapY,
        )
        if (polyIdx < 0) return

        val (divResult, _) = UtmGeometry.polygonAllRows(
            points = state.points,
            polygons = state.polygons,
            divisions = state.divisions,
            polygonIndex = polyIdx,
        )
        val pieceIdx = divResult?.pieces?.indexOfFirst { piece ->
            UtmGeometry.pointInPolygon(piece.vertices.map(::worldToScreen), tapX, tapY)
        } ?: -1

        _uiState.update {
            it.copy(
                inspection = PolygonInspection(polygonIndex = polyIdx, pieceIndex = pieceIdx),
                activeTab = AppTab.SPLIT,
            )
        }
    }

    fun closeActivePolygon(navigateToMap: Boolean = false) {
        val current = _uiState.value
        if (current.activeSelection.size < 3) {
            _uiState.update {
                it.copy(
                    mapMessage = "حداقل ۳ نقطه لازم است.",
                    fileMessage = if (navigateToMap) "حداقل ۳ نقطه لازم است." else it.fileMessage,
                )
            }
            return
        }
        _uiState.update { state ->
            state.copy(
                polygons = state.polygons + listOf(state.activeSelection),
                activeSelection = emptyList(),
                mapMessage = "پلی‌گون ساخته شد.",
                activeTab = if (navigateToMap) AppTab.MAP else state.activeTab,
                pendingRefit = if (navigateToMap) true else state.pendingRefit,
            )
        }
        persistCurrent()
    }

    fun connectAllInOrder() {
        val current = _uiState.value
        if (current.points.size < 3) {
            _uiState.update { it.copy(mapMessage = "حداقل ۳ نقطه لازم است.") }
            return
        }
        val allIds = current.points.indices.toList()
        _uiState.update { state ->
            state.copy(
                polygons = state.polygons + listOf(allIds),
                activeSelection = emptyList(),
                mapMessage = "پلی‌گون ساخته شد.",
            )
        }
        persistCurrent()
    }

    fun undoLastVertex() {
        _uiState.update { state ->
            if (state.activeSelection.isEmpty()) return@update state
            val next = state.activeSelection.dropLast(1)
            state.copy(
                activeSelection = next,
                mapMessage = if (next.isEmpty()) {
                    "برای ساخت پلی‌گون، روی نقاط به ترتیب بزنید."
                } else {
                    "${next.size} رأس انتخاب شد."
                },
            )
        }
        persistCurrent()
    }

    fun deletePoint(index: Int) {
        _uiState.update { state ->
            if (index !in state.points.indices) return@update state
            val newPoints = state.points.filterIndexed { i, _ -> i != index }
            val newSelection = UtmGeometry.removePointFromIndexList(state.activeSelection, index)
            val newPolygons = mutableListOf<List<Int>>()
            val newDivisions = mutableMapOf<String, DivisionOption>()

            state.polygons.forEach { poly ->
                val oldKey = UtmGeometry.polygonKey(poly)
                val updated = UtmGeometry.removePointFromIndexList(poly, index)
                if (updated.size >= 3) {
                    newPolygons.add(updated)
                    val oldDiv = state.divisions[oldKey]
                    if (oldDiv != null) {
                        val safeSide = oldDiv.sideIndex.coerceIn(0, updated.lastIndex)
                        newDivisions[UtmGeometry.polygonKey(updated)] = oldDiv.copy(sideIndex = safeSide)
                    }
                }
            }
            state.copy(
                points = newPoints,
                activeSelection = newSelection,
                polygons = newPolygons,
                divisions = newDivisions,
                inspection = null,
            )
        }
        persistCurrent()
    }

    fun deletePolygon(polygonIndex: Int) {
        _uiState.update { state ->
            if (polygonIndex !in state.polygons.indices) return@update state
            val removedKey = UtmGeometry.polygonKey(state.polygons[polygonIndex])
            val newPolygons = state.polygons.filterIndexed { i, _ -> i != polygonIndex }
            val newDivisions = state.divisions.filterKeys { it != removedKey }
            state.copy(
                polygons = newPolygons,
                divisions = newDivisions,
                inspection = null,
            )
        }
        persistCurrent()
    }

    fun applyDivision(polygonIndex: Int, option: DivisionOption) {
        _uiState.update { state ->
            val poly = state.polygons.getOrNull(polygonIndex) ?: return@update state
            val key = UtmGeometry.polygonKey(poly)
            val sanitized = option.copy(
                sideIndex = option.sideIndex.coerceIn(0, poly.lastIndex),
                value = if (option.value > 0.0) option.value else -1.0,
            )
            state.copy(
                divisions = state.divisions + (key to sanitized),
                inspection = null,
            )
        }
        persistCurrent()
    }

    fun inspectPolygon(polygonIndex: Int, pieceIndex: Int = -1) {
        _uiState.update { state ->
            if (polygonIndex !in state.polygons.indices) {
                state.copy(inspection = null)
            } else {
                state.copy(
                    inspection = PolygonInspection(polygonIndex = polygonIndex, pieceIndex = pieceIndex),
                    activeTab = AppTab.SPLIT,
                )
            }
        }
    }

    fun clearInspection() {
        _uiState.update { it.copy(inspection = null) }
    }

    fun onClearAllClicked() {
        val current = _uiState.value
        if (!current.clearArmed) {
            _uiState.update { it.copy(clearArmed = true) }
            clearArmJob?.cancel()
            clearArmJob = viewModelScope.launch {
                delay(3000L)
                _uiState.update { it.copy(clearArmed = false) }
            }
            return
        }
        clearArmJob?.cancel()
        _uiState.update {
            SurveyUiState(
                activeTab = it.activeTab,
                fileMessage = "همه داده‌ها پاک شدند.",
            )
        }
        persistCurrent()
    }

    fun onCanvasSizeChanged(width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        lastCanvasWidth = width
        lastCanvasHeight = height
        val state = _uiState.value
        if ((state.pendingRefit || !state.viewport.isInitialized) && state.points.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    viewport = UtmGeometry.fitViewport(it.points, width, height),
                    pendingRefit = false,
                )
            }
        }
    }

    fun fitAllPoints() {
        val state = _uiState.value
        if (state.points.isEmpty()) return
        if (lastCanvasWidth <= 0f || lastCanvasHeight <= 0f) {
            _uiState.update { it.copy(pendingRefit = true) }
            return
        }
        _uiState.update {
            it.copy(
                viewport = UtmGeometry.fitViewport(it.points, lastCanvasWidth, lastCanvasHeight),
                pendingRefit = false,
            )
        }
    }

    fun updateViewport(newViewport: ViewportState) {
        _uiState.update { it.copy(viewport = newViewport) }
    }

    fun zoomBy(factor: Double, focalX: Float, focalY: Float, canvasWidth: Float, canvasHeight: Float) {
        _uiState.update { state ->
            val v = state.viewport
            val safeScale = (v.scale * factor).coerceIn(1e-4, 5000.0)
            val actualFactor = safeScale / v.scale
            val dx = focalX - canvasWidth / 2.0
            val dy = focalY - canvasHeight / 2.0
            val nextX = v.centerX + dx / v.scale * (1.0 - 1.0 / actualFactor)
            val nextY = v.centerY - dy / v.scale * (1.0 - 1.0 / actualFactor)
            state.copy(
                viewport = v.copy(
                    centerX = nextX,
                    centerY = nextY,
                    scale = safeScale,
                    isInitialized = true,
                )
            )
        }
    }

    fun panBy(deltaX: Float, deltaY: Float) {
        _uiState.update { state ->
            val v = state.viewport
            if (v.scale <= 0.0) return@update state
            state.copy(
                viewport = v.copy(
                    centerX = v.centerX - deltaX / v.scale,
                    centerY = v.centerY + deltaY / v.scale,
                    isInitialized = true,
                )
            )
        }
    }

    fun prepareExportAll() {
        val state = _uiState.value
        val data = UtmGeometry.exportAllText(state.points, state.polygons, state.divisions)
        prepareExport(data, "utm-points.txt")
    }

    fun prepareExportPolygon(polygonIndex: Int) {
        val state = _uiState.value
        val (_, rows) = UtmGeometry.polygonAllRows(
            points = state.points,
            polygons = state.polygons,
            divisions = state.divisions,
            polygonIndex = polygonIndex,
        )
        prepareExport(UtmGeometry.formatCsv(rows), "polygon-${polygonIndex + 1}.txt")
    }

    fun prepareExportPiece(polygonIndex: Int, pieceIndex: Int) {
        val state = _uiState.value
        val rows = UtmGeometry.piecePoints(
            points = state.points,
            polygons = state.polygons,
            divisions = state.divisions,
            polygonIndex = polygonIndex,
            pieceIndex = pieceIndex,
        )
        prepareExport(UtmGeometry.formatCsv(rows), "polygon-${polygonIndex + 1}-part-${pieceIndex + 1}.txt")
    }

    private fun prepareExport(content: String, filename: String) {
        if (content.isEmpty()) {
            _uiState.update {
                it.copy(
                    exportPayload = ExportPayload(
                        filename = filename,
                        content = "",
                        message = "هنوز نقطه‌ای وارد نشده است.",
                    ),
                    activeTab = AppTab.EXPORT,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                exportPayload = ExportPayload(
                    filename = filename,
                    content = content,
                    message = "فایل «$filename» آماده ذخیره، اشتراک‌گذاری یا کپی است.",
                ),
                activeTab = AppTab.EXPORT,
            )
        }
    }

    fun updateExportMessage(message: String) {
        _uiState.update { state ->
            val current = state.exportPayload ?: return@update state
            state.copy(exportPayload = current.copy(message = message))
        }
    }

    fun saveExportToUri(uri: Uri) {
        val content = _uiState.value.exportPayload?.content ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Cannot open output stream")
                }
            }
            if (result.isSuccess) {
                updateExportMessage("فایل ذخیره شد.")
            } else {
                updateExportMessage("فایل ذخیره نشد؛ می‌توانید متن را کپی یا اشتراک‌گذاری کنید.")
            }
        }
    }
}
