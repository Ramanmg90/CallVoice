package com.example.callvoice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Contact(val name: String, val number: String)

data class Event(val type: String, val label: String, val ts: Long)

object Store {
    const val MAX = 10
    const val MAX_EVENTS = 40

    const val EV_INCOMING = "incoming"
    const val EV_ANSWERED = "answered"
    const val EV_REJECTED = "rejected"
    const val EV_OUTGOING = "outgoing"

    private fun p(c: Context) = c.getSharedPreferences("robocall", Context.MODE_PRIVATE)

    fun assistantOn(c: Context) = p(c).getBoolean("assistant", false)
    fun setAssistant(c: Context, v: Boolean) = p(c).edit().putBoolean("assistant", v).apply()

    fun contacts(c: Context): List<Contact> {
        val out = mutableListOf<Contact>()
        try {
            val arr = JSONArray(p(c).getString("contacts", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Contact(o.getString("name"), o.getString("number")))
            }
        } catch (_: Exception) {}
        return out
    }

    private fun save(c: Context, list: List<Contact>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("name", it.name).put("number", it.number)) }
        p(c).edit().putString("contacts", arr.toString()).apply()
    }

    /** null یعنی موفق؛ در غیر این صورت متن خطا */
    fun addContact(c: Context, rawName: String, rawNumber: String): String? {
        val name = rawName.trim().lowercase().replace(Regex("\\s+"), " ")
        val number = rawNumber.replace(Regex("[\\s\\-()]"), "")
        if (!Regex("^[a-z ]{2,20}$").matches(name)) return "Name: English letters only (2-20)"
        if (!Regex("^\\+?[0-9]{5,15}$").matches(number)) return "Invalid phone number"
        val list = contacts(c).toMutableList()
        if (list.size >= MAX) return "Maximum $MAX contacts"
        if (list.any { it.name == name }) return "This name already exists"
        list.add(Contact(name, number))
        save(c, list)
        return null
    }

    fun removeContact(c: Context, name: String) {
        save(c, contacts(c).filter { it.name != name })
    }

    // ---------- حساسیت کلمه‌ی بیدارکننده ----------
    fun wakeConf(c: Context): Double =
        p(c).getFloat("wakeConf", Config.WAKE_MIN_CONF.toFloat()).toDouble()

    fun setWakeConf(c: Context, v: Double) =
        p(c).edit().putFloat("wakeConf", v.toFloat()).apply()

    // ---------- تاریخچه‌ی فعالیت ----------
    @Synchronized
    fun log(c: Context, type: String, label: String) {
        val list = history(c).toMutableList()
        list.add(0, Event(type, label, System.currentTimeMillis()))
        while (list.size > MAX_EVENTS) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("t", it.type).put("l", it.label).put("ts", it.ts))
        }
        p(c).edit().putString("events", arr.toString()).apply()
    }

    fun history(c: Context): List<Event> {
        val out = mutableListOf<Event>()
        try {
            val arr = JSONArray(p(c).getString("events", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Event(o.getString("t"), o.getString("l"), o.getLong("ts")))
            }
        } catch (_: Exception) {}
        return out
    }

    fun clearHistory(c: Context) = p(c).edit().remove("events").apply()

    // ---------- پروفایل صدا ----------
    fun wakeProfile(c: Context): WakeProfile? {
        val raw = p(c).getString("wakeProfile", null) ?: return null
        return try {
            val o = JSONObject(raw)
            val arr = o.getJSONArray("phrases")
            val phrases = (0 until arr.length()).map { arr.getString(it) }
            if (phrases.isEmpty()) return null
            WakeProfile(
                phrases, o.getDouble("t"), o.getDouble("minDur"), o.getDouble("maxDur"),
                o.getString("quality"), o.getInt("matched"), o.getInt("attempts"),
                o.getInt("falseTriggers"), o.getLong("ts")
            )
        } catch (_: Exception) { null }
    }

    fun setWakeProfile(c: Context, w: WakeProfile) {
        val o = JSONObject()
            .put("phrases", JSONArray(w.phrases))
            .put("t", w.threshold).put("minDur", w.minDur).put("maxDur", w.maxDur)
            .put("quality", w.quality).put("matched", w.matched).put("attempts", w.attempts)
            .put("falseTriggers", w.falseTriggers).put("ts", w.ts)
        p(c).edit().putString("wakeProfile", o.toString()).apply()
    }

    fun clearWakeProfile(c: Context) = p(c).edit().remove("wakeProfile").apply()
}
