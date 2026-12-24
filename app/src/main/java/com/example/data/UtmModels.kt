package com.example.data

enum class AppTab {
    INPUT,
    MAP,
    SPLIT,
    EXPORT,
}

enum class DivisionMode(val key: String) {
    PARALLEL("par"),
    PERPENDICULAR("per");

    companion object {
        fun fromKey(key: String): DivisionMode =
            if (key == PERPENDICULAR.key) PERPENDICULAR else PARALLEL
    }
}

enum class DivisionType(val key: String) {
    BY_COUNT("n"),
    BY_AREA("a");

    companion object {
        fun fromKey(key: String): DivisionType =
            if (key == BY_AREA.key) BY_AREA else BY_COUNT
    }
}

data class UtmPoint(
    val name: String,
    val x: Double,
    val y: Double,
    val extras: List<String> = emptyList(),
) {
    val height: Double
        get() = extras.firstOrNull()?.toDoubleOrNull() ?: 0.0
}

data class DivisionOption(
    val sideIndex: Int = 0,
    val mode: DivisionMode = DivisionMode.PARALLEL,
    val type: DivisionType = DivisionType.BY_COUNT,
    val value: Double = 0.0,
    val reverse: Boolean = false,
)

data class PolygonSide(
    val fromName: String,
    val toName: String,
    val length: Double,
    val formattedLabel: String,
)

data class PolygonMetrics(
    val area: Double,
    val perimeter: Double,
    val sides: List<PolygonSide>,
)

data class Coord2D(
    val x: Double,
    val y: Double,
)

data class DivisionPiece(
    val area: Double,
    val centroid: Coord2D,
    val vertices: List<Coord2D>,
)

data class DivisionResult(
    val pieces: List<DivisionPiece>,
    val cutLines: List<List<Coord2D>>,
    val hasMultiSegment: Boolean,
)

data class ViewportState(
    val centerX: Double = 0.0,
    val centerY: Double = 0.0,
    val scale: Double = 1.0,
    val isInitialized: Boolean = false,
)

data class ExportPayload(
    val filename: String,
    val content: String,
    val message: String,
)

data class SurveyData(
    val points: List<UtmPoint> = emptyList(),
    val polygons: List<List<Int>> = emptyList(),
    val activeSelection: List<Int> = emptyList(),
    val divisions: Map<String, DivisionOption> = emptyMap(),
)

data class PolygonInspection(
    val polygonIndex: Int,
    val pieceIndex: Int = -1, // -1 means whole polygon
)

data class SurveyUiState(
    val points: List<UtmPoint> = emptyList(),
    val polygons: List<List<Int>> = emptyList(),
    val activeSelection: List<Int> = emptyList(),
    val divisions: Map<String, DivisionOption> = emptyMap(),
    val activeTab: AppTab = AppTab.INPUT,
    val viewport: ViewportState = ViewportState(),
    val pendingRefit: Boolean = false,
    val mapMessage: String = "برای ساخت پلی‌گون، روی نقاط به ترتیب بزنید. برای دیدن مشخصات، داخل پلی‌گون بزنید.",
    val fileMessage: String = "",
    val inspection: PolygonInspection? = null,
    val exportPayload: ExportPayload? = null,
    val clearArmed: Boolean = false,
) {
    val totalCutPointsCount: Int
        get() {
            var count = 0
            polygons.forEach { ids ->
                val option = divisions[ids.joinToString(",")]
                if (option != null && option.value > 0.0) {
                    count += UtmGeometry.dividePolygon(points, ids, option)?.cutLines?.sumOf { it.size } ?: 0
                }
            }
            return count
        }
}
