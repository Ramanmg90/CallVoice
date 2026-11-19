package com.example.callvoice

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/**
 * آموزش صدا، داخل سرویس و روی همان مسیر صوتی (ایرپاد/بلوتوث) که در سواری استفاده می‌شود.
 *  ۱) DISCOVER: ۵ بار «Hey Robo» با دیکشنری آزاد؛ می‌فهمیم موتور تشخیص از تلفظ تو چه می‌شنود.
 *  ۲) CALIBRATE: ۵ بار دیگر با گرامر واقعی؛ اطمینان و درصد تشخیص را اندازه می‌گیریم.
 *  ۳) NOISE: ۱۰ ثانیه حرف عادی؛ بیدارشدن‌های اشتباه را می‌شماریم.
 */
class WakeTrainer(private val svc: CallService) {

    enum class Phase { IDLE, DISCOVER, CALIBRATE, NOISE, DONE, FAILED }

    companion object {
        const val DISCOVER_N = 5
        const val CALIBRATE_N = 5
        const val NOISE_SECONDS = 10
        private const val MAX_TRIES = 12

        @Volatile var phase = Phase.IDLE
        @Volatile var step = 0
        @Volatile var total = 0
        @Volatile var listening = false
        @Volatile var message = ""
        @Volatile var secondsLeft = 0
        @Volatile var failReason = ""
        @Volatile var result: WakeProfile? = null

        val busy: Boolean
            get() = phase == Phase.DISCOVER || phase == Phase.CALIBRATE || phase == Phase.NOISE

        fun reset() {
            phase = Phase.IDLE
            step = 0
            total = 0
            listening = false
            message = ""
            secondsLeft = 0
            failReason = ""
            result = null
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var active = false
    private var gen = 0
    private var speech: SpeechService? = null
    private var tries = 0

    private val discovered = mutableListOf<Utterance>()
    private var learned: List<String> = emptyList()
    private val calPos = mutableListOf<Utterance>()
    private var calMiss = 0
    private val negConfs = mutableListOf<Double>()
    private var negSpeech = 0

    // ---------- کنترل از بیرون ----------
    fun start() {
        if (active) return
        if (svc.model == null) {
            failReason = "The voice model is not ready yet."
            phase = Phase.FAILED
            return
        }
        active = true
        discovered.clear(); calPos.clear(); negConfs.clear()
        learned = emptyList(); calMiss = 0; negSpeech = 0; tries = 0
        svc.assistant.pause()
        failReason = ""
        result = null
        phase = Phase.DISCOVER
        step = 0
        total = DISCOVER_N
        message = "Getting the microphone ready"
        svc.openAudio { if (active) h.postDelayed({ nextDiscover() }, 400) }
    }

    /** کاربر لغو کرد. */
    fun cancel() {
        if (!active) return
        phase = Phase.IDLE
        stop(true)
    }

    /** تماس آمد: آموزش را رها کن و کاری به دستیار نداشته باش (جریان تماس خودش مدیریت می‌کند). */
    fun abortForCall() {
        if (!active) return
        failReason = "A call came in, so training stopped."
        phase = Phase.FAILED
        stop(false)
    }

    fun destroy() {
        if (!active) return
        phase = Phase.IDLE
        stop(false)
    }

    // ---------- مرحله ۱ ----------
    private fun nextDiscover() {
        if (!active) return
        if (++tries > MAX_TRIES) {
            fail("I could not hear a clear “Hey Robo”. Check that your headset mic works and try again in a quieter place.")
            return
        }
        ask("Say “Hey Robo”", null, 7000, { o ->
            val u = Wake.parse(o)
            if (u != null && u.words <= 4 && (u.dur <= 0.0 || u.dur <= 2.5)) {
                stopListening()
                discovered.add(u)
                step++
                message = "Got it"
                h.postDelayed({ if (step >= DISCOVER_N) finishDiscover() else nextDiscover() }, 900)
            }
        }, {
            stopListening()
            message = "I did not hear anything. Try again."
            h.postDelayed({ nextDiscover() }, 700)
        })
    }

    private fun finishDiscover() {
        val groups = discovered.groupBy { it.text }
        var phrases = groups.filter { it.value.size >= 2 }.keys
            .sortedByDescending { groups.getValue(it).size }.take(4)
        if (phrases.isEmpty()) {
            phrases = discovered.sortedByDescending { it.conf }.map { it.text }.distinct().take(3)
        }
        learned = phrases
        phase = Phase.CALIBRATE
        step = 0
        total = CALIBRATE_N
        tries = 0
        nextCalibrate()
    }

    // ---------- مرحله ۲ ----------
    private fun nextCalibrate() {
        if (!active) return
        if (step >= CALIBRATE_N) {
            startNoise()
            return
        }
        if (++tries > MAX_TRIES * 2) {
            fail("I kept missing your wake word. Try again closer to the mic.")
            return
        }
        ask("Say “Hey Robo” again", Wake.grammar(learned), 7000, { o ->
            val raw = o.optString("text").trim()
            if (raw.isNotEmpty()) {
                stopListening()
                val u = Wake.parse(o)
                if (u != null && u.text in learned) {
                    calPos.add(u)
                    message = "Got it"
                } else {
                    calMiss++
                    message = "Not recognized"
                }
                step++
                h.postDelayed({ nextCalibrate() }, 900)
            }
        }, {
            stopListening()
            calMiss++
            step++
            message = "I did not hear it"
            h.postDelayed({ nextCalibrate() }, 700)
        })
    }

    // ---------- مرحله ۳ ----------
    private fun startNoise() {
        phase = Phase.NOISE
        step = 0
        total = 1
        secondsLeft = NOISE_SECONDS
        ask(
            "Now talk normally for $NOISE_SECONDS seconds. Say anything except “Hey Robo”.",
            Wake.grammar(learned), NOISE_SECONDS * 1000, { o ->
                negSpeech++
                val u = Wake.parse(o)
                if (u != null && u.text in learned) negConfs.add(u.conf)
            }, {
                stopListening()
                finish()
            }
        )
        h.postDelayed({ countdown() }, 1450)
    }

    private fun countdown() {
        if (!active || phase != Phase.NOISE) return
        if (secondsLeft > 0) secondsLeft--
        h.postDelayed({ countdown() }, 1000)
    }

    private fun finish() {
        val profile = Wake.build(
            learned, discovered.map { it.dur }, calPos, calMiss, negConfs, negSpeech
        )
        Store.setWakeProfile(svc, profile)
        result = profile
        message = ""
        phase = Phase.DONE
        stop(true)
    }

    private fun fail(reason: String) {
        failReason = reason
        phase = Phase.FAILED
        stop(true)
    }

    // ---------- گوش دادن ----------
    private fun ask(
        prompt: String, grammar: String?, timeoutMs: Int,
        onHit: (JSONObject) -> Unit, onSilence: () -> Unit
    ) {
        message = prompt
        listening = false
        beep()
        h.postDelayed({ if (active) listen(grammar, timeoutMs, onHit, onSilence) }, 450)
    }

    private fun listen(
        grammar: String?, timeoutMs: Int,
        onHit: (JSONObject) -> Unit, onSilence: () -> Unit
    ) {
        val m = svc.model ?: return
        stopListening()
        val my = ++gen
        try {
            val rec = if (grammar == null) Recognizer(m, 16000f) else Recognizer(m, 16000f, grammar)
            rec.setWords(true)
            val sp = SpeechService(rec, 16000f)
            speech = sp
            listening = true
            sp.startListening(object : RecognitionListener {
                private fun deliver(hyp: String?) {
                    if (hyp == null) return
                    val o = try { JSONObject(hyp) } catch (_: Exception) { return }
                    h.post { if (active && gen == my) onHit(o) }
                }
                override fun onPartialResult(hypothesis: String?) {}
                override fun onResult(hypothesis: String?) { deliver(hypothesis) }
                override fun onFinalResult(hypothesis: String?) { deliver(hypothesis) }
                override fun onError(e: Exception?) { e?.printStackTrace() }
                override fun onTimeout() {
                    h.post { if (active && gen == my) onSilence() }
                }
            }, timeoutMs)
        } catch (e: Exception) {
            e.printStackTrace()
            fail("Could not open the microphone.")
        }
    }

    private fun stopListening() {
        gen++
        listening = false
        try {
            speech?.cancel()
            speech?.shutdown()
        } catch (_: Exception) {}
        speech = null
    }

    private fun stop(resume: Boolean) {
        active = false
        stopListening()
        h.removeCallbacksAndMessages(null)
        if (resume) {
            if (svc.assistant.enabled) svc.assistant.resume() else svc.closeBluetoothAudio(true)
        }
    }

    private fun beep() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 150)
            svc.handler.postDelayed({
                try { tg.release() } catch (_: Exception) {}
            }, 500)
        } catch (_: Exception) {}
    }
}
