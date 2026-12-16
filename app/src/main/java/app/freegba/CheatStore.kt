package app.freegba

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Cheat(val name: String, val code: String, val enabled: Boolean)

/** Per-game cheat list stored as JSON. Supports GameShark, Action Replay, CodeBreaker and VBA codes (auto-detected). */
object CheatStore {
    fun load(file: File): List<Cheat> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                Cheat(o.getString("name"), o.getString("code"), o.optBoolean("enabled", true))
            }
        } catch (e: Exception) { emptyList() }
    }

    fun save(file: File, list: List<Cheat>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("name", it.name).put("code", it.code).put("enabled", it.enabled))
        }
        file.writeText(arr.toString())
    }
}
