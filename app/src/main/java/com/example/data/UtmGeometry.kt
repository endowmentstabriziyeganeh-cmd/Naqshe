package com.example.data

import java.nio.charset.Charset
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

object UtmGeometry {

    private const val PERSIAN_DIGITS = "۰۱۲۳۴۵۶۷۸۹"
    private const val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"
    private val NUMERIC_REGEX = Regex("^-?\\d+(\\.\\d+)?$")
    private val HEADER_REGEX = Regex("^\\s*name\\s*,", RegexOption.IGNORE_CASE)
    private val SPLIT_TOKENS_REGEX = Regex("[\\s,;،]+")
    private val NAME_SUFFIX_REGEX = Regex("^(.*?)(\\d+)$")

    private val enSymbols = DecimalFormatSymbols(Locale.US)

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val faIdx = PERSIAN_DIGITS.indexOf(ch)
            if (faIdx >= 0) {
                sb.append(('0' + faIdx))
                continue
            }
            val arIdx = ARABIC_DIGITS.indexOf(ch)
            if (arIdx >= 0) {
                sb.append(('0' + arIdx))
                continue
            }
            if (ch == '٫') {
                sb.append('.')
                continue
            }
            sb.append(ch)
        }
        return sb.toString()
    }

    fun formatNumber(value: Double, maxDecimals: Int = 2): String {
        val pattern = buildString {
            append("#,##0")
            if (maxDecimals > 0) {
                append('.')
                repeat(maxDecimals) { append('#') }
            }
        }
        return DecimalFormat(pattern, enSymbols).format(value)
    }

    fun formatFixed(value: Double, decimals: Int = 3): String {
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun decodeTextBytes(bytes: ByteArray): String {
        val charset: Charset = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        return String(bytes, charset)
    }

    fun parseLine(line: String): UtmPoint? {
        val normalized = normalizeDigits(line)
        val tokens = normalized.trim().split(SPLIT_TOKENS_REGEX).filter { it.isNotEmpty() }
        for (i in 0 until tokens.size - 1) {
            val t0 = tokens[i]
            val t1 = tokens[i + 1]
            if (!NUMERIC_REGEX.matches(t0) || !NUMERIC_REGEX.matches(t1)) continue
            var x = t0.toDoubleOrNull() ?: continue
            var y = t1.toDoubleOrNull() ?: continue
            if (x >= 1_000_000.0 && y < 1_000_000.0) {
                val tmp = x
                x = y
                y = tmp
            }
            if (x < 100_000.0 || x >= 1_000_000.0 || y < 0.0 || y > 10_000_000.0) continue
            val name = tokens.subList(0, i).joinToString(" ")
            val extras = if (line.contains(',')) {
                normalized.split(',').drop(i + 2).map { it.trim() }
            } else {
                if (i + 2 < tokens.size) listOf(tokens[i + 2]) else emptyList()
            }
            return UtmPoint(
                name = name,
                x = x,
                y = y,
                extras = extras,
            )
        }
        return null
    }

    data class ParseBatchResult(
        val addedPoints: List<UtmPoint>,
        val skippedLines: Int,
    )

    fun parseLines(text: String, existingCount: Int): ParseBatchResult {
        val added = mutableListOf<UtmPoint>()
        var bad = 0
        text.split(Regex("\\r?\\n"))
            .filter { it.trim().isNotEmpty() && !HEADER_REGEX.containsMatchIn(it) }
            .forEach { line ->
                val parsed = parseLine(line)
                if (parsed == null) {
                    bad++
                } else {
                    val finalName = parsed.name.ifBlank { (existingCount + added.size + 1).toString() }
                    val finalExtras = parsed.extras.ifEmpty { listOf("", "", "", "", "", "") }
                    added.add(parsed.copy(name = finalName, extras = finalExtras))
                }
            }
        return ParseBatchResult(addedPoints = added, skippedLines = bad)
    }

    fun calcPolygon(points: List<UtmPoint>, ids: List<Int>): PolygonMetrics {
        if (ids.size < 2 || ids.any { it !in points.indices }) {
            return PolygonMetrics(area = 0.0, perimeter = 0.0, sides = emptyList())
        }
        val origin = points[ids[0]]
        var doubledArea = 0.0
        var perimeter = 0.0
        val sides = ids.mapIndexed { idx, id ->
            val p = points[id]
            val q = points[ids[(idx + 1) % ids.size]]
            doubledArea += (p.x - origin.x) * (q.y - origin.y) - (q.x - origin.x) * (p.y - origin.y)
            val d = hypot(q.x - p.x, q.y - p.y)
            perimeter += d
            PolygonSide(
                fromName = p.name,
                toName = q.name,
                length = d,
                formattedLabel = "${p.name}–${q.name}: ${formatNumber(d)}",
            )
        }
        return PolygonMetrics(
            area = abs(doubledArea) / 2.0,
            perimeter = perimeter,
            sides = sides,
        )
    }

    fun hasSelfIntersection(points: List<UtmPoint>, ids: List<Int>): Boolean {
        if (ids.size < 4 || ids.any { it !in points.indices }) return false
        val poly = ids.map { points[it] }
        val n = poly.size
        fun orient(a: UtmPoint, b: UtmPoint, c: UtmPoint): Double =
            sign((b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x))

        for (i in 0 until n) {
            for (j in i + 2 until n) {
                if (i == 0 && j == n - 1) continue
                val a = poly[i]
                val b = poly[i + 1]
                val d = poly[j]
                val e = poly[(j + 1) % n]
                if (orient(a, b, d) * orient(a, b, e) < 0.0 &&
                    orient(d, e, a) * orient(d, e, b) < 0.0
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun clipHalfPlane(poly: List<DoubleArray>, cut: Double, k: Double): List<DoubleArray> {
        if (poly.isEmpty()) return emptyList()
        val out = ArrayList<DoubleArray>(poly.size + 1)
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val insideA = (a[0] - cut) * k <= 0.0
            val insideB = (b[0] - cut) * k <= 0.0
            if (insideA) out.add(a)
            if (insideA != insideB) {
                val denom = b[0] - a[0]
                if (abs(denom) > 1e-12) {
                    val t = a[1] + (b[1] - a[1]) * (cut - a[0]) / denom
                    out.add(doubleArrayOf(cut, t))
                }
            }
        }
        return out
    }

    private fun signedArea(poly: List<DoubleArray>): Double {
        if (poly.size < 3) return 0.0
        var sum = 0.0
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            sum += a[0] * b[1] - b[0] * a[1]
        }
        return sum / 2.0
    }

    fun dividePolygon(
        points: List<UtmPoint>,
        ids: List<Int>,
        option: DivisionOption,
    ): DivisionResult? {
        if (ids.size < 3 || ids.any { it !in points.indices }) return null
        if (option.value <= 0.0 || !option.value.isFinite()) return null
        if (hasSelfIntersection(points, ids)) return null

        val pts = ids.map { points[it] }
        val safeSide = option.sideIndex.coerceIn(0, pts.lastIndex)
        val aPt = pts[safeSide]
        val bPt = pts[(safeSide + 1) % pts.size]
        val sideLen = hypot(bPt.x - aPt.x, bPt.y - aPt.y)
        if (sideLen == 0.0) return null

        val ux = (bPt.x - aPt.x) / sideLen
        val uy = (bPt.y - aPt.y) / sideLen
        val ccw = signedArea(pts.map { doubleArrayOf(it.x - aPt.x, it.y - aPt.y) }) > 0.0

        var nx: Double
        var ny: Double
        if (option.mode == DivisionMode.PARALLEL) {
            if (ccw) {
                nx = -uy
                ny = ux
            } else {
                nx = uy
                ny = -ux
            }
        } else {
            nx = ux
            ny = uy
        }
        if (option.reverse) {
            nx = -nx
            ny = -ny
        }
        val dx = -ny
        val dy = nx

        val localPoly = pts.map { p ->
            val rx = p.x - aPt.x
            val ry = p.y - aPt.y
            doubleArrayOf(rx * nx + ry * ny, rx * dx + ry * dy)
        }
        val totalArea = abs(signedArea(localPoly))
        if (totalArea <= 0.0) return null

        val minS = localPoly.minOf { it[0] }
        val maxS = localPoly.maxOf { it[0] }

        val step = if (option.type == DivisionType.BY_COUNT) {
            val rounded = option.value.roundToInt()
            if (rounded < 2 || rounded > 200) return null
            totalArea / rounded
        } else {
            option.value
        }
        if (step <= 0.0) return null
        val count = ceil(totalArea / step - 1e-6).toInt()
        if (count !in 2..200) return null

        val cuts = ArrayList<Double>(count + 1)
        cuts.add(minS)
        for (k in 1 until count) {
            var lo = minS
            var hi = maxS
            val target = k * step
            repeat(60) {
                val mid = (lo + hi) / 2.0
                if (abs(signedArea(clipHalfPlane(localPoly, mid, 1.0))) < target) {
                    lo = mid
                } else {
                    hi = mid
                }
            }
            cuts.add(lo)
        }
        cuts.add(maxS)

        fun toWorld(s: Double, t: Double): Coord2D =
            Coord2D(x = aPt.x + s * nx + t * dx, y = aPt.y + s * ny + t * dy)

        val pieces = ArrayList<DivisionPiece>(count)
        for (k in 0 until count) {
            val q = clipHalfPlane(clipHalfPlane(localPoly, cuts[k + 1], 1.0), cuts[k], -1.0)
            val areaSigned = signedArea(q)
            var cs = 0.0
            var ct = 0.0
            if (abs(areaSigned) > 1e-9) {
                for (i in q.indices) {
                    val p = q[i]
                    val next = q[(i + 1) % q.size]
                    val f = p[0] * next[1] - next[0] * p[1]
                    cs += (p[0] + next[0]) * f
                    ct += (p[1] + next[1]) * f
                }
                cs /= (6.0 * areaSigned)
                ct /= (6.0 * areaSigned)
            } else if (q.isNotEmpty()) {
                cs = q.map { it[0] }.average()
                ct = q.map { it[1] }.average()
            }
            pieces.add(
                DivisionPiece(
                    area = abs(areaSigned),
                    centroid = toWorld(cs, ct),
                    vertices = q.map { toWorld(it[0], it[1]) },
                )
            )
        }

        var hasMultiSegment = false
        val cutLines = ArrayList<List<Coord2D>>(count - 1)
        for (idx in 1 until cuts.lastIndex) {
            val c = cuts[idx]
            val tValues = mutableListOf<Double>()
            for (i in localPoly.indices) {
                val a = localPoly[i]
                val b = localPoly[(i + 1) % localPoly.size]
                if ((a[0] < c) != (b[0] < c)) {
                    val t = a[1] + (b[1] - a[1]) * (c - a[0]) / (b[0] - a[0])
                    tValues.add(t)
                }
            }
            tValues.sort()
            if (tValues.size > 2) hasMultiSegment = true
            cutLines.add(tValues.map { toWorld(c, it) })
        }

        return DivisionResult(
            pieces = pieces,
            cutLines = cutLines,
            hasMultiSegment = hasMultiSegment,
        )
    }

    fun cutPointsForPolygon(
        points: List<UtmPoint>,
        polygons: List<List<Int>>,
        divisions: Map<String, DivisionOption>,
        polygonIndex: Int,
        result: DivisionResult,
    ): List<UtmPoint> {
        val lastMatch = points.asReversed().firstNotNullOfOrNull { NAME_SUFFIX_REGEX.matchEntire(it.name) }
        val prefix = lastMatch?.groupValues?.get(1) ?: ""
        val width = lastMatch?.groupValues?.get(2)?.length ?: 1
        var num = points
            .mapNotNull { NAME_SUFFIX_REGEX.matchEntire(it.name) }
            .filter { it.groupValues[1] == prefix }
            .maxOfOrNull { it.groupValues[2].toIntOrNull() ?: 0 } ?: 0

        for (i in 0 until polygonIndex.coerceAtMost(polygons.size)) {
            val ids = polygons[i]
            val opt = divisions[ids.joinToString(",")] ?: continue
            val prevDiv = dividePolygon(points, ids, opt) ?: continue
            num += prevDiv.cutLines.sumOf { it.size }
        }

        return result.cutLines.flatten().map { coord ->
            num++
            val formattedNum = num.toString().padStart(width, '0')
            UtmPoint(name = "$prefix$formattedNum", x = coord.x, y = coord.y)
        }
    }

    fun polygonAllRows(
        points: List<UtmPoint>,
        polygons: List<List<Int>>,
        divisions: Map<String, DivisionOption>,
        polygonIndex: Int,
    ): Pair<DivisionResult?, List<UtmPoint>> {
        val ids = polygons.getOrNull(polygonIndex) ?: return Pair(null, emptyList())
        val opt = divisions[ids.joinToString(",")]
        val divResult = if (opt != null && opt.value > 0.0) dividePolygon(points, ids, opt) else null
        val basePts = ids.mapNotNull { points.getOrNull(it) }
        val cutPts = if (divResult != null) {
            cutPointsForPolygon(points, polygons, divisions, polygonIndex, divResult)
        } else {
            emptyList()
        }
        return Pair(divResult, basePts + cutPts)
    }

    fun piecePoints(
        points: List<UtmPoint>,
        polygons: List<List<Int>>,
        divisions: Map<String, DivisionOption>,
        polygonIndex: Int,
        pieceIndex: Int,
    ): List<UtmPoint> {
        val (divResult, known) = polygonAllRows(points, polygons, divisions, polygonIndex)
        val piece = divResult?.pieces?.getOrNull(pieceIndex) ?: return emptyList()
        fun same(a: Coord2D, b: UtmPoint): Boolean = hypot(a.x - b.x, a.y - b.y) < 0.001
        fun samePt(a: UtmPoint, b: UtmPoint): Boolean = hypot(a.x - b.x, a.y - b.y) < 0.001

        val mapped = piece.vertices.map { v ->
            known.firstOrNull { same(v, it) } ?: UtmPoint(name = "?", x = v.x, y = v.y)
        }
        if (mapped.size < 2) return mapped
        return mapped.filterIndexed { idx, p ->
            !samePt(p, mapped[(idx + 1) % mapped.size])
        }
    }

    fun pointInPolygon(poly: List<Coord2D>, x: Double, y: Double): Boolean {
        var inside = false
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            if ((a.y > y) != (b.y > y) &&
                x < a.x + (b.x - a.x) * (y - a.y) / (b.y - a.y)
            ) {
                inside = !inside
            }
        }
        return inside
    }

    fun findPolygonAt(
        points: List<UtmPoint>,
        polygons: List<List<Int>>,
        worldToScreen: (Coord2D) -> Coord2D,
        tapX: Double,
        tapY: Double,
    ): Int {
        var best = -1
        var bestArea = Double.POSITIVE_INFINITY
        polygons.forEachIndexed { idx, ids ->
            val area = calcPolygon(points, ids).area
            val screenPoly = ids.mapNotNull { points.getOrNull(it) }
                .map { worldToScreen(Coord2D(it.x, it.y)) }
            if (pointInPolygon(screenPoly, tapX, tapY) && area < bestArea) {
                bestArea = area
                best = idx
            }
        }
        return best
    }

    fun fitViewport(
        points: List<UtmPoint>,
        canvasWidth: Float,
        canvasHeight: Float,
        paddingPx: Float = 96f,
    ): ViewportState {
        if (points.isEmpty() || canvasWidth <= 0f || canvasHeight <= 0f) {
            return ViewportState()
        }
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        val spanX = (maxX - minX).takeIf { it > 0.0 } ?: 50.0
        val spanY = (maxY - minY).takeIf { it > 0.0 } ?: 50.0
        val availW = (canvasWidth - paddingPx).coerceAtLeast(40f).toDouble()
        val availH = (canvasHeight - paddingPx).coerceAtLeast(40f).toDouble()
        val scale = minOf(availW / spanX, availH / spanY)
        return ViewportState(
            centerX = (minX + maxX) / 2.0,
            centerY = (minY + maxY) / 2.0,
            scale = scale,
            isInitialized = true,
        )
    }

    fun computeGridStep(scale: Double, targetPx: Double = 140.0): Double {
        if (scale <= 0.0 || !scale.isFinite()) return 10.0
        val exp = ceil(log10(targetPx / scale))
        return 10.0.pow(exp)
    }

    fun formatCsv(list: List<UtmPoint>): String {
        if (list.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("Name,Easting,Northing,El_Height\r\n")
        for (p in list) {
            val safeName = p.name.replace(',', '-')
            sb.append(safeName)
                .append(',')
                .append(formatFixed(p.x, 3))
                .append(',')
                .append(formatFixed(p.y, 3))
                .append(',')
                .append(formatFixed(p.height, 3))
                .append("\r\n")
        }
        return sb.toString()
    }

    fun exportAllText(
        points: List<UtmPoint>,
        polygons: List<List<Int>>,
        divisions: Map<String, DivisionOption>,
    ): String {
        val all = points.toMutableList()
        polygons.forEachIndexed { idx, ids ->
            val opt = divisions[ids.joinToString(",")] ?: return@forEachIndexed
            val res = dividePolygon(points, ids, opt) ?: return@forEachIndexed
            all.addAll(cutPointsForPolygon(points, polygons, divisions, idx, res))
        }
        return formatCsv(all)
    }

    fun polygonKey(ids: List<Int>): String = ids.joinToString(",")

    fun removePointFromIndexList(ids: List<Int>, removedIndex: Int): List<Int> =
        ids.filter { it != removedIndex }.map { if (it > removedIndex) it - 1 else it }
}
