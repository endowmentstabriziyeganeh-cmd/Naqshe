package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SurveyRepository(context: Context) {

    private val storageFile = File(context.applicationContext.filesDir, "utm_survey_state.json")

    suspend fun load(): SurveyData = withContext(Dispatchers.IO) {
        if (!storageFile.exists()) return@withContext SurveyData()
        runCatching {
            val raw = storageFile.readText(Charsets.UTF_8)
            val root = JSONObject(raw)

            val ptsArr = root.optJSONArray("pts") ?: JSONArray()
            val points = List(ptsArr.length()) { i ->
                val obj = ptsArr.getJSONObject(i)
                val extrasArr = obj.optJSONArray("r") ?: JSONArray()
                val extras = List(extrasArr.length()) { j -> extrasArr.optString(j, "") }
                UtmPoint(
                    name = obj.optString("n", (i + 1).toString()),
                    x = obj.optDouble("x", 0.0),
                    y = obj.optDouble("y", 0.0),
                    extras = extras,
                )
            }

            val polysArr = root.optJSONArray("polys") ?: JSONArray()
            val polygons = List(polysArr.length()) { i ->
                val arr = polysArr.getJSONArray(i)
                List(arr.length()) { j -> arr.getInt(j) }
            }

            val curArr = root.optJSONArray("cur") ?: JSONArray()
            val activeSelection = List(curArr.length()) { i -> curArr.getInt(i) }

            val divObj = root.optJSONObject("div") ?: JSONObject()
            val divisions = mutableMapOf<String, DivisionOption>()
            val keys = divObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val item = divObj.optJSONObject(key) ?: continue
                divisions[key] = DivisionOption(
                    sideIndex = item.optInt("side", 0),
                    mode = DivisionMode.fromKey(item.optString("mode", "par")),
                    type = DivisionType.fromKey(item.optString("type", "n")),
                    value = item.optDouble("val", 0.0),
                    reverse = item.optBoolean("rev", false),
                )
            }

            SurveyData(
                points = points,
                polygons = polygons,
                activeSelection = activeSelection,
                divisions = divisions,
            )
        }.getOrDefault(SurveyData())
    }

    suspend fun save(data: SurveyData) = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject()

            val ptsArr = JSONArray()
            data.points.forEach { p ->
                val obj = JSONObject()
                obj.put("n", p.name)
                obj.put("x", p.x)
                obj.put("y", p.y)
                val extrasArr = JSONArray()
                p.extras.forEach { extrasArr.put(it) }
                obj.put("r", extrasArr)
                ptsArr.put(obj)
            }
            root.put("pts", ptsArr)

            val polysArr = JSONArray()
            data.polygons.forEach { poly ->
                val arr = JSONArray()
                poly.forEach { arr.put(it) }
                polysArr.put(arr)
            }
            root.put("polys", polysArr)

            val curArr = JSONArray()
            data.activeSelection.forEach { curArr.put(it) }
            root.put("cur", curArr)

            val divObj = JSONObject()
            data.divisions.forEach { (key, opt) ->
                val item = JSONObject()
                item.put("side", opt.sideIndex)
                item.put("mode", opt.mode.key)
                item.put("type", opt.type.key)
                item.put("val", opt.value)
                item.put("rev", opt.reverse)
                divObj.put(key, item)
            }
            root.put("div", divObj)

            val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            tmpFile.renameTo(storageFile)
        }
    }
}
