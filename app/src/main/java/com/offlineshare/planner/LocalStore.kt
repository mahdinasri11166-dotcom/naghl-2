package com.offlineshare.planner

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class NoteItem(val id: String, val title: String, val body: String, val updatedAt: Long)
data class PlanEvent(
    val id: String,
    val title: String,
    val note: String,
    val dayEpoch: Long, // start of day millis local
    val hour: Int,
    val minute: Int,
    val remind: Boolean
)

object LocalStore {
    private fun p(ctx: Context) = ctx.getSharedPreferences("naghl_planner", Context.MODE_PRIVATE)

    fun loadNotes(ctx: Context): MutableList<NoteItem> {
        val arr = JSONArray(p(ctx).getString("notes", "[]"))
        val list = mutableListOf<NoteItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(NoteItem(o.getString("id"), o.optString("title"), o.optString("body"), o.optLong("updatedAt")))
        }
        return list.sortedByDescending { it.updatedAt }.toMutableList()
    }

    fun saveNotes(ctx: Context, notes: List<NoteItem>) {
        val arr = JSONArray()
        notes.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("updatedAt", it.updatedAt))
        }
        p(ctx).edit().putString("notes", arr.toString()).apply()
    }

    fun upsertNote(ctx: Context, note: NoteItem) {
        val list = loadNotes(ctx)
        val i = list.indexOfFirst { it.id == note.id }
        if (i >= 0) list[i] = note else list.add(0, note)
        saveNotes(ctx, list)
    }

    fun deleteNote(ctx: Context, id: String) {
        saveNotes(ctx, loadNotes(ctx).filter { it.id != id })
    }

    fun loadEvents(ctx: Context): MutableList<PlanEvent> {
        val arr = JSONArray(p(ctx).getString("events", "[]"))
        val list = mutableListOf<PlanEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(
                PlanEvent(
                    o.getString("id"),
                    o.optString("title"),
                    o.optString("note"),
                    o.optLong("dayEpoch"),
                    o.optInt("hour"),
                    o.optInt("minute"),
                    o.optBoolean("remind", false)
                )
            )
        }
        return list.sortedWith(compareBy({ it.dayEpoch }, { it.hour }, { it.minute })).toMutableList()
    }

    fun saveEvents(ctx: Context, events: List<PlanEvent>) {
        val arr = JSONArray()
        events.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("title", it.title).put("note", it.note)
                    .put("dayEpoch", it.dayEpoch).put("hour", it.hour).put("minute", it.minute)
                    .put("remind", it.remind)
            )
        }
        p(ctx).edit().putString("events", arr.toString()).apply()
    }

    fun upsertEvent(ctx: Context, e: PlanEvent) {
        val list = loadEvents(ctx)
        val i = list.indexOfFirst { it.id == e.id }
        if (i >= 0) list[i] = e else list.add(e)
        saveEvents(ctx, list)
    }

    fun deleteEvent(ctx: Context, id: String) {
        saveEvents(ctx, loadEvents(ctx).filter { it.id != id })
    }

    fun newId(): String = UUID.randomUUID().toString()
}
