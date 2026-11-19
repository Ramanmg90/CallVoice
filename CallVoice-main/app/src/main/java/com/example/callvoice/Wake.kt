package com.example.callvoice

import org.json.JSONObject
import kotlin.math.max

/** پروفایل صدای کاربر: عبارت‌هایی که موتور تشخیص از تلفظ او می‌شنود و آستانه‌ی اندازه‌گیری‌شده. */
data class WakeProfile(
    val phrases: List<String>,
    val threshold: Double,
    val minDur: Double,
    val maxDur: Double,
    val quality: String,
    val matched: Int,
    val attempts: Int,
    val falseTriggers: Int,
    val ts: Long
)

/** یک جمله‌ی تشخیص‌داده‌شده: متن، میانگین اطمینان و مدت گفتن (ثانیه). */
data class Utterance(val text: String, val conf: Double, val dur: Double) {
    val words: Int get() = text.split(" ").size
}

object Wake {

    fun parse(o: JSONObject): Utterance? {
        val text = o.optString("text")
            .replace("[unk]", "").trim().lowercase().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return null
        var sum = 0.0
        var n = 0
        var first = -1.0
        var last = -1.0
        val arr = o.optJSONArray("result")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val w = arr.getJSONObject(i)
                if (w.optString("word") == "[unk]") continue
                sum += w.optDouble("conf", 1.0)
                n++
                val s = w.optDouble("start", -1.0)
                val e = w.optDouble("end", -1.0)
                if (first < 0 && s >= 0) first = s
                if (e >= 0) last = e
            }
        }
        val conf = if (n > 0) sum / n else 1.0
        val dur = if (first >= 0 && last > first) last - first else 0.0
        return Utterance(text, conf, dur)
    }

    fun grammar(phrases: List<String>): String =
        phrases.joinToString(",", "[", ",\"[unk]\"]") { "\"$it\"" }

    /**
     * آستانه را بین «بیشترین اطمینان صدای نامربوط» و «کمترین اطمینان صدای خود کاربر» می‌گذارد.
     */
    fun build(
        phrases: List<String>,
        learnDurs: List<Double>,
        pos: List<Utterance>,
        misses: Int,
        negConfs: List<Double>,
        negSpeech: Int
    ): WakeProfile {
        val attempts = pos.size + misses
        val confs = pos.map { it.conf }
        val posMin = if (confs.isEmpty()) 0.5 else confs.minOf { it }
        val posMean = if (confs.isEmpty()) 0.5 else confs.average()
        val negMax = if (negConfs.isEmpty()) 0.0 else negConfs.maxOf { it }

        val t = when {
            negSpeech < 2 -> max(0.35, posMin * 0.85)          // صدای نامربوط کم بود، محتاط
            negConfs.isEmpty() -> max(0.25, posMin * 0.85)     // هیچ بیداری اشتباهی نبود
            negMax < posMin -> negMax + (posMin - negMax) * 0.45
            else -> max(negMax + 0.02, (posMin + posMean) / 2) // هم‌پوشانی: صدا واضح جدا نمی‌شود
        }.coerceIn(0.2, 0.85)

        val durs = (learnDurs + pos.map { it.dur }).filter { it > 0.0 }
        val minDur = if (durs.size >= 3) max(0.15, durs.minOf { it } * 0.6) else 0.15
        val maxDur = if (durs.size >= 3) minOf(3.0, durs.maxOf { it } * 1.8) else 3.0

        val recall = if (attempts == 0) 0.0 else pos.size.toDouble() / attempts
        val separated = negConfs.isEmpty() || negMax < posMin
        val quality = when {
            recall >= 0.8 && separated -> "Good"
            recall >= 0.6 -> "Fair"
            else -> "Weak"
        }
        return WakeProfile(
            phrases, t, minDur, maxDur, quality, pos.size, attempts,
            negConfs.size, System.currentTimeMillis()
        )
    }
}
