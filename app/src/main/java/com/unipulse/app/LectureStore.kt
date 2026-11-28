package com.unipulse.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One weekly lecture. [day] is 1 = Saturday ... 7 = Friday. */
data class Lecture(
    val id: Int,
    val title: String,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val room: String,
    val soundUri: String = ""
)

private const val PREFS_NAME = "unipulse"
private const val KEY_LECTURES = "lectures"

fun dayName(day: Int): String =
    listOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة").getOrElse(day - 1) { "—" }

fun saveLectures(context: Context, lectures: List<Lecture>) {
    val array = JSONArray()
    lectures.forEach { l ->
        array.put(JSONObject().apply {
            put("id", l.id)
            put("title", l.title)
            put("day", l.day)
            put("hour", l.hour)
            put("minute", l.minute)
            put("room", l.room)
            put("soundUri", l.soundUri)
        })
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_LECTURES, array.toString())
        .apply()
}

fun loadLectures(context: Context): List<Lecture> {
    return try {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LECTURES, "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Lecture(
                id = o.getInt("id"),
                title = o.getString("title"),
                day = o.getInt("day"),
                hour = o.getInt("hour"),
                minute = o.getInt("minute"),
                room = o.optString("room"),
                soundUri = o.optString("soundUri")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}
