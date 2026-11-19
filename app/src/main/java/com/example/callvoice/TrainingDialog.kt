package com.example.callvoice

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** صفحه‌ی تمام‌صفحه‌ی آموزش صدا: معرفی، اجرا (سه مرحله) و نتیجه. */
class TrainingDialog(private val act: Activity, private val onClosed: () -> Unit) {

    private val h = Handler(Looper.getMainLooper())
    private val dialog = Dialog(act, android.R.style.Theme_Material_NoActionBar)
    private val root = FrameLayout(act)

    private lateinit var introView: View
    private lateinit var runView: View
    private lateinit var doneView: View
    private lateinit var doneBox: LinearLayout

    private lateinit var stepLabel: TextView
    private lateinit var phaseTitle: TextView
    private lateinit var wave: WaveformView
    private lateinit var instruction: TextView
    private lateinit var hint: TextView
    private lateinit var dotsRow: LinearLayout

    private var started = false
    private var awaiting = false
    private var awaitSince = 0L
    private var doneShown = false
    private var weStartedService = false
    private var dotsKey = ""

    private val tick = object : Runnable {
        override fun run() {
            render()
            h.postDelayed(this, 250)
        }
    }

    fun show() {
        introView = buildIntro()
        runView = buildRun()
        doneView = buildDone()
        root.setBackgroundColor(Palette.BG)
        for (v in listOf(introView, runView, doneView)) {
            v.visibility = View.GONE
            root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        introView.visibility = View.VISIBLE

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Palette.BG))
            statusBarColor = Palette.BG
            navigationBarColor = Palette.BG
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setLayout(MATCH, MATCH)
        }
        dialog.setOnDismissListener { cleanup() }
        dialog.show()
        h.post(tick)
    }

    // ====================================================================
    // Screens
    // ====================================================================
    private fun scroll(col: LinearLayout): ScrollView = ScrollView(act).apply {
        isFillViewport = true
        addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
    }

    private fun page(): LinearLayout = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(act.dp(24), act.dp(40), act.dp(24), act.dp(24))
    }

    private fun buildIntro(): View {
        val a = act
        val col = page()
        col.addView(a.badge(R.drawable.ic_mic, Palette.ACCENT, 56, 28))
        col.addView(a.txt("Train your voice", 26f, Palette.TEXT, Fonts.bold), a.lp(top = 16))
        col.addView(
            a.txt(
                "RoboCall learns how you say “Hey Robo” and how to ignore everything else. It takes about a minute.",
                15f, Palette.TEXT_DIM
            ).apply { setLineSpacing(0f, 1.2f) },
            a.lp(w = MATCH, top = 8)
        )
        col.addView(
            a.listRow(R.drawable.ic_mic, Palette.ACCENT, "Say “Hey Robo” 5 times", "RoboCall learns how you pronounce it.", null),
            a.lp(w = MATCH, top = 28)
        )
        col.addView(
            a.listRow(R.drawable.ic_check, Palette.OK, "Say it 5 more times", "It measures how reliably it hears you.", null),
            a.lp(w = MATCH, top = 16)
        )
        col.addView(
            a.listRow(R.drawable.ic_activity, Palette.WARN, "Talk normally for 10 seconds", "It checks what wakes it up by mistake.", null),
            a.lp(w = MATCH, top = 16)
        )
        val tip = a.card()
        tip.addView(
            a.txt(
                "Wear the headset you ride with. For the best result, train once somewhere quiet and once with some background noise.",
                14f, Palette.TEXT_DIM
            ).apply { setLineSpacing(0f, 1.2f) }
        )
        col.addView(tip, a.lp(w = MATCH, top = 28))
        col.addView(a.primaryButton(R.drawable.ic_mic, "Start training") { begin() }, a.lp(w = MATCH, top = 24))
        col.addView(
            a.secondaryButton(R.drawable.ic_x, "Not now", Palette.TEXT_DIM) { dialog.dismiss() },
            a.lp(w = MATCH, top = 12)
        )
        return scroll(col)
    }

    private fun buildRun(): View {
        val a = act
        val col = page()
        stepLabel = a.txt("", 13f, Palette.TEXT_DIM, Fonts.medium)
        phaseTitle = a.txt("", 24f, Palette.TEXT, Fonts.bold)
        col.addView(stepLabel)
        col.addView(phaseTitle, a.lp(top = 4))

        val center = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        wave = WaveformView(a)
        center.addView(wave, a.lp(w = a.dp(180), h = a.dp(48)))
        instruction = a.txt("", 22f, Palette.TEXT, Fonts.medium).apply {
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.15f)
        }
        center.addView(instruction, a.lp(w = MATCH, top = 28))
        hint = a.txt("", 14f, Palette.TEXT_DIM).apply { gravity = Gravity.CENTER }
        center.addView(hint, a.lp(w = MATCH, top = 10))
        dotsRow = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        center.addView(dotsRow, a.lp(top = 24))
        col.addView(center, a.lp(w = MATCH, h = 0, weight = 1f))

        col.addView(
            a.secondaryButton(R.drawable.ic_x, "Cancel", Palette.TEXT_DIM) { dialog.dismiss() },
            a.lp(w = MATCH)
        )
        return col
    }

    private fun buildDone(): View {
        doneBox = page()
        return scroll(doneBox)
    }

    private fun showOnly(v: View) {
        for (x in listOf(introView, runView, doneView)) {
            x.visibility = if (x === v) View.VISIBLE else View.GONE
        }
    }

    // ====================================================================
    // Flow
    // ====================================================================
    private fun begin() {
        if (!Perms.granted(act)) {
            Toast.makeText(act, "Grant permissions on the Home tab first", Toast.LENGTH_LONG).show()
            dialog.dismiss()
            return
        }
        WakeTrainer.reset()
        started = true
        doneShown = false
        dotsKey = ""
        if (!CallService.running) {
            weStartedService = true
            act.startForegroundService(Intent(act, CallService::class.java))
        }
        awaiting = true
        awaitSince = System.currentTimeMillis()
        showOnly(runView)
    }

    private fun render() {
        if (!started) return

        if (awaiting) {
            if (CallService.running && CallService.modelReady) {
                awaiting = false
                WakeTrainer.reset()
                act.startService(Intent(act, CallService::class.java).setAction("TRAIN_START"))
            } else if (System.currentTimeMillis() - awaitSince > 45_000) {
                awaiting = false
                WakeTrainer.failReason =
                    "The voice model did not load. Check that the model files are inside app/src/main/assets/model."
                WakeTrainer.phase = WakeTrainer.Phase.FAILED
            }
        } else if (WakeTrainer.busy && !CallService.running) {
            WakeTrainer.failReason = "Ride Mode was turned off during training."
            WakeTrainer.phase = WakeTrainer.Phase.FAILED
        }

        when (WakeTrainer.phase) {
            WakeTrainer.Phase.DONE, WakeTrainer.Phase.FAILED -> if (!doneShown) showDone()
            else -> renderRun()
        }
    }

    private fun renderRun() {
        val ph = WakeTrainer.phase
        when (ph) {
            WakeTrainer.Phase.DISCOVER -> {
                stepLabel.text = "Step 1 of 3"
                phaseTitle.text = "Learn how you say it"
            }
            WakeTrainer.Phase.CALIBRATE -> {
                stepLabel.text = "Step 2 of 3"
                phaseTitle.text = "Check how well it hears you"
            }
            WakeTrainer.Phase.NOISE -> {
                stepLabel.text = "Step 3 of 3"
                phaseTitle.text = "Check for false wake-ups"
            }
            else -> {
                stepLabel.text = "Getting ready"
                phaseTitle.text = "Starting"
            }
        }
        instruction.text =
            if (WakeTrainer.message.isEmpty()) "Starting the microphone" else WakeTrainer.message
        hint.text = when (ph) {
            WakeTrainer.Phase.NOISE -> "${WakeTrainer.secondsLeft} seconds left"
            WakeTrainer.Phase.DISCOVER, WakeTrainer.Phase.CALIBRATE ->
                "${WakeTrainer.step} of ${WakeTrainer.total} done"
            else -> "This can take a few seconds the first time."
        }
        wave.setActive(WakeTrainer.listening)

        val key = "$ph-${WakeTrainer.step}-${WakeTrainer.total}"
        if (key != dotsKey) {
            dotsKey = key
            dotsRow.removeAllViews()
            if (ph == WakeTrainer.Phase.DISCOVER || ph == WakeTrainer.Phase.CALIBRATE) {
                for (i in 0 until WakeTrainer.total) {
                    val done = i < WakeTrainer.step
                    val dot = View(act).apply {
                        background = act.shape(if (done) Palette.ACCENT else Palette.OUTLINE, oval = true)
                    }
                    dotsRow.addView(dot, act.lp(w = act.dp(12), h = act.dp(12), start = 5, end = 5))
                }
            }
        }
    }

    private fun showDone() {
        doneShown = true
        wave.setActive(false)
        val a = act
        doneBox.removeAllViews()
        val p = WakeTrainer.result
        if (WakeTrainer.phase == WakeTrainer.Phase.DONE && p != null) {
            val color = when (p.quality) {
                "Good" -> Palette.OK
                "Fair" -> Palette.WARN
                else -> Palette.BAD
            }
            val title = when (p.quality) {
                "Good" -> "Your voice profile is saved"
                "Fair" -> "Saved, with a fair match"
                else -> "Saved, but the match is weak"
            }
            doneBox.addView(a.badge(if (p.quality == "Good") R.drawable.ic_check else R.drawable.ic_info, color, 56, 28))
            doneBox.addView(a.txt(title, 24f, Palette.TEXT, Fonts.bold), a.lp(top = 16))
            doneBox.addView(
                a.txt("RoboCall now listens for you specifically.", 15f, Palette.TEXT_DIM),
                a.lp(top = 6)
            )

            val card = a.card()
            card.addView(
                a.listRow(
                    R.drawable.ic_mic, Palette.ACCENT, "How you say it",
                    p.phrases.joinToString(", ") { "“$it”" }, null
                )
            )
            card.addView(
                a.listRow(
                    R.drawable.ic_check, if (p.matched >= 4) Palette.OK else Palette.WARN,
                    "Caught your wake word", "${p.matched} of ${p.attempts} times", null
                ),
                a.lp(w = MATCH, top = 16)
            )
            val falseText = if (p.falseTriggers == 0) "None while you talked"
            else "${p.falseTriggers} while you talked. The threshold is set above them."
            card.addView(
                a.listRow(
                    R.drawable.ic_shield, if (p.falseTriggers == 0) Palette.OK else Palette.WARN,
                    "False wake-ups", falseText, null
                ),
                a.lp(w = MATCH, top = 16)
            )
            card.addView(
                a.listRow(
                    R.drawable.ic_sliders, Palette.ACCENT, "Wake threshold",
                    "${Math.round(p.threshold * 100)} percent", null
                ),
                a.lp(w = MATCH, top = 16)
            )
            doneBox.addView(card, a.lp(w = MATCH, top = 24))

            if (p.quality != "Good") {
                doneBox.addView(
                    a.txt(
                        "Try again somewhere quieter, a little closer to the mic, and say it the same way each time.",
                        14f, Palette.TEXT_DIM
                    ).apply { setLineSpacing(0f, 1.2f) },
                    a.lp(w = MATCH, top = 16)
                )
            }
            doneBox.addView(a.primaryButton(R.drawable.ic_check, "Done") { dialog.dismiss() }, a.lp(w = MATCH, top = 24))
            doneBox.addView(
                a.secondaryButton(R.drawable.ic_refresh, "Train again") { restart() },
                a.lp(w = MATCH, top = 12)
            )
        } else {
            doneBox.addView(a.badge(R.drawable.ic_x, Palette.BAD, 56, 28))
            doneBox.addView(a.txt("Training stopped", 24f, Palette.TEXT, Fonts.bold), a.lp(top = 16))
            doneBox.addView(
                a.txt(
                    if (WakeTrainer.failReason.isEmpty()) "Something went wrong." else WakeTrainer.failReason,
                    15f, Palette.TEXT_DIM
                ).apply { setLineSpacing(0f, 1.2f) },
                a.lp(w = MATCH, top = 8)
            )
            doneBox.addView(a.primaryButton(R.drawable.ic_refresh, "Try again") { restart() }, a.lp(w = MATCH, top = 28))
            doneBox.addView(
                a.secondaryButton(R.drawable.ic_x, "Close", Palette.TEXT_DIM) { dialog.dismiss() },
                a.lp(w = MATCH, top = 12)
            )
        }
        showOnly(doneView)
    }

    private fun restart() {
        showOnly(runView)
        begin()
    }

    private fun cleanup() {
        h.removeCallbacksAndMessages(null)
        wave.setActive(false)
        if (CallService.running && (WakeTrainer.busy || awaiting)) {
            act.startService(Intent(act, CallService::class.java).setAction("TRAIN_CANCEL"))
        }
        if (weStartedService && CallService.running) {
            act.stopService(Intent(act, CallService::class.java))
        }
        onClosed()
    }
}
