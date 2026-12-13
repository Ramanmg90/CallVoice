package com.example.callvoice

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.text.InputType
import android.text.format.DateUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private enum class Tab(val label: String, val icon: Int) {
        HOME("Home", R.drawable.ic_home),
        CONTACTS("Contacts", R.drawable.ic_users),
        ACTIVITY("Activity", R.drawable.ic_clock),
        SETTINGS("Settings", R.drawable.ic_sliders)
    }

    private class NavItem(val pill: FrameLayout, val icon: ImageView, val label: TextView)

    companion object {
        private const val REQ_PERMS = 1
        private const val REQ_PICK = 2
        private const val REQ_SONGS = 3
    }

    private val h = Handler(Looper.getMainLooper())
    private val pages = HashMap<Tab, View>()
    private val navItems = HashMap<Tab, NavItem>()
    private var current = Tab.HOME

    // Home
    private lateinit var chip: StatusChip
    private lateinit var ring1: View
    private lateinit var ring2: View
    private lateinit var powerBtn: LinearLayout
    private lateinit var powerIcon: ImageView
    private lateinit var powerLabel: TextView
    private lateinit var wave: WaveformView
    private lateinit var stateTitle: TextView
    private lateinit var stateDesc: TextView
    private lateinit var permBanner: LinearLayout
    private lateinit var serviceValue: StatusValue
    private lateinit var permValue: StatusValue
    private lateinit var modelValue: StatusValue
    private lateinit var gadgetValue: StatusValue
    private lateinit var recentCard: LinearLayout
    private lateinit var recentList: LinearLayout

    // Music
    private lateinit var musicNow: TextView
    private lateinit var musicPlayLabel: TextView
    private lateinit var musicList: LinearLayout
    private var musicListOpen = false

    // Contacts
    private lateinit var contactsSubtitle: TextView
    private lateinit var contactsCard: LinearLayout
    private lateinit var nameEdit: EditText
    private lateinit var numberEdit: EditText
    private lateinit var formError: TextView

    // Activity
    private lateinit var activityCard: LinearLayout
    private lateinit var clearBtn: TextView

    // Settings
    private lateinit var assistantSwitch: Switch
    private lateinit var gadgetSettingsValue: StatusValue
    private lateinit var trainCard: LinearLayout
    private var lastProfileTs = -2L

    private var pulse1: ObjectAnimator? = null
    private var pulse2: ObjectAnimator? = null
    private var pulsing = false
    private var lastRunning: Boolean? = null
    private var lastReady: Boolean? = null
    private var lastHistory: List<Event>? = null
    private var syncing = false
    private var tick = 0

    private val perms: Array<String>
        get() = Perms.required()

    private val poll = object : Runnable {
        override fun run() {
            tick++
            refresh(tick % 30 == 0)
            h.postDelayed(this, 1000)
        }
    }

    private fun hasPerms() = perms.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    // ====================================================================
    // Shell: pages + bottom navigation
    // ====================================================================
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Palette.BG
        window.navigationBarColor = Palette.SURFACE

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.BG)
        }
        val content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(buildNav(), LinearLayout.LayoutParams(MATCH, WRAP))

        pages[Tab.HOME] = scrollPage(buildHome())
        pages[Tab.CONTACTS] = scrollPage(buildContacts())
        pages[Tab.ACTIVITY] = scrollPage(buildActivity())
        pages[Tab.SETTINGS] = scrollPage(buildSettings())
        for (t in Tab.values()) {
            val p = pages.getValue(t)
            p.visibility = View.GONE
            content.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        setContentView(root)
        rebuildContacts()

        val start = (savedInstanceState?.getInt("tab") ?: 0).coerceIn(0, Tab.values().size - 1)
        selectTab(Tab.values()[start], animate = false)

        if (intent.getBooleanExtra("autostart", false) && hasPerms() && !CallService.running) {
            startForegroundService(Intent(this, CallService::class.java))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current.ordinal)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (current != Tab.HOME) selectTab(Tab.HOME) else super.onBackPressed()
    }

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(24), dp(20), dp(28))
    }

    private fun scrollPage(col: LinearLayout): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(col, FrameLayout.LayoutParams(MATCH, WRAP))
    }

    private fun buildNav(): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ColorDrawable(Palette.SURFACE)
        }
        wrap.addView(divider())
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (t in Tab.values()) {
            val icon = iconView(t.icon, 22, Palette.TEXT_DIM)
            val pill = FrameLayout(this).apply {
                addView(icon, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            }
            val label = txt(t.label, 12f, Palette.TEXT_DIM, Fonts.medium)
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(10), 0, dp(10))
                background = pressable(Color.TRANSPARENT, 0)
                isClickable = true
                isFocusable = true
                contentDescription = t.label
                setOnClickListener { selectTab(t) }
            }
            item.addView(pill, lp(w = dp(60), h = dp(30)))
            item.addView(label, lp(top = 4))
            bar.addView(item, lp(w = 0, weight = 1f))
            navItems[t] = NavItem(pill, icon, label)
        }
        wrap.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        return wrap
    }

    private fun selectTab(t: Tab, animate: Boolean = true) {
        current = t
        for ((tab, page) in pages) {
            if (tab == t) {
                if (page.visibility != View.VISIBLE) {
                    page.animate().cancel()
                    page.visibility = View.VISIBLE
                    if (animate) {
                        page.alpha = 0f
                        page.animate().alpha(1f).setDuration(160).start()
                    } else page.alpha = 1f
                }
            } else {
                page.animate().cancel()
                page.visibility = View.GONE
            }
        }
        for ((tab, n) in navItems) {
            val sel = tab == t
            n.pill.background =
                if (sel) shape(tint(Palette.ACCENT, 34), 15) else ColorDrawable(Color.TRANSPARENT)
            n.icon.imageTintList = ColorStateList.valueOf(if (sel) Palette.ACCENT else Palette.TEXT_DIM)
            n.label.setTextColor(if (sel) Palette.TEXT else Palette.TEXT_DIM)
            n.label.typeface = if (sel) Fonts.bold else Fonts.medium
        }
        refresh(true)
    }

    // ====================================================================
    // Home
    // ====================================================================
    private fun buildHome(): LinearLayout {
        val col = column()
        col.gravity = Gravity.CENTER_HORIZONTAL

        // --- app bar ---
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bar.addView(badge(R.drawable.ic_ride, Palette.ACCENT, 44, 24))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(txt("RoboCall", 22f, Palette.TEXT, Fonts.bold))
            addView(txt("by Roboram", 12f, Palette.TEXT_DIM))
        }
        bar.addView(titles, lp(w = 0, weight = 1f, start = 12))
        chip = StatusChip(this)
        bar.addView(chip)
        col.addView(bar, lp(w = MATCH))

        // --- ignition button ---
        val stage = FrameLayout(this)
        col.addView(stage, lp(w = dp(260), h = dp(260), top = 12))
        ring1 = View(this).apply {
            background = shape(Color.TRANSPARENT, strokeColor = Palette.ACCENT, strokeDp = 2, oval = true)
            alpha = 0f
        }
        ring2 = View(this).apply {
            background = shape(Color.TRANSPARENT, strokeColor = Palette.OK, strokeDp = 2, oval = true)
            alpha = 0f
        }
        stage.addView(ring1, FrameLayout.LayoutParams(dp(168), dp(168), Gravity.CENTER))
        stage.addView(ring2, FrameLayout.LayoutParams(dp(168), dp(168), Gravity.CENTER))

        powerIcon = iconView(R.drawable.ic_power, 52, Palette.ACCENT)
        powerLabel = txt("Start", 15f, Palette.ACCENT, Fonts.bold, 0.06f)
        powerBtn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            elevation = dp(8).toFloat()
            isClickable = true
            isFocusable = true
            addView(powerIcon)
            addView(powerLabel, lp(top = 6))
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }.start()
                toggle()
            }
        }
        stage.addView(powerBtn, FrameLayout.LayoutParams(dp(168), dp(168), Gravity.CENTER))

        // --- status ---
        wave = WaveformView(this)
        col.addView(wave, lp(w = dp(132), h = dp(32), top = 6))
        stateTitle = txt("", 20f, Palette.TEXT, Fonts.medium)
        col.addView(stateTitle, lp(top = 14))
        stateDesc = txt("", 14f, Palette.TEXT_DIM).apply {
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.15f)
        }
        col.addView(stateDesc, lp(w = MATCH, top = 6))

        // --- permission banner ---
        permBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(tint(Palette.WARN, 22), 20, tint(Palette.WARN, 90), 1)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        val bannerHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bannerHead.addView(badge(R.drawable.ic_shield, Palette.WARN))
        bannerHead.addView(
            cardTitle("Permissions needed", "Phone, microphone, contacts and Bluetooth."),
            lp(w = 0, weight = 1f, start = 14)
        )
        permBanner.addView(bannerHead)
        permBanner.addView(
            primaryButton(R.drawable.ic_shield, "Grant access") { requestPermissions(perms, REQ_PERMS) },
            lp(w = MATCH, top = 14)
        )
        col.addView(permBanner, lp(w = MATCH, top = 24))

        // --- voice commands ---
        val cmds = card()
        cmds.addView(cardTitle("Voice commands", "Say these out loud."))
        cmds.addView(
            listRow(R.drawable.ic_phone, Palette.OK, "“answer”", "Picks up the incoming call", null),
            lp(w = MATCH, top = 16)
        )
        cmds.addView(
            listRow(R.drawable.ic_phone_off, Palette.BAD, "“reject”", "Declines the incoming call", null),
            lp(w = MATCH, top = 14)
        )
        cmds.addView(
            listRow(R.drawable.ic_mic, Palette.ACCENT, "“Hey Robo”, then “Call my father”", "Places a call to a saved contact", null),
            lp(w = MATCH, top = 14)
        )
        col.addView(cmds, lp(w = MATCH, top = 20))

        // --- music ---
        col.addView(buildMusic(), lp(w = MATCH, top = 20))

        // --- system check ---
        serviceValue = StatusValue(this)
        permValue = StatusValue(this)
        modelValue = StatusValue(this)
        gadgetValue = StatusValue(this)
        val sys = card()
        sys.addView(cardTitle("System check"))
        sys.addView(checkRow(R.drawable.ic_activity, "Service", serviceValue), lp(w = MATCH, top = 8))
        sys.addView(checkRow(R.drawable.ic_shield, "Permissions", permValue), lp(w = MATCH))
        sys.addView(checkRow(R.drawable.ic_cpu, "Voice model", modelValue), lp(w = MATCH))
        sys.addView(checkRow(R.drawable.ic_monitor, "OLED display", gadgetValue), lp(w = MATCH))
        col.addView(sys, lp(w = MATCH, top = 20))

        // --- recent activity ---
        recentCard = card()
        val recentHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        recentHead.addView(cardTitle("Recent activity"), lp(w = 0, weight = 1f))
        recentHead.addView(txt("See all", 14f, Palette.ACCENT, Fonts.medium).apply {
            setPadding(dp(10), dp(8), 0, dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { selectTab(Tab.ACTIVITY) }
        })
        recentCard.addView(recentHead)
        recentList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        recentCard.addView(recentList, lp(w = MATCH, top = 4))
        col.addView(recentCard, lp(w = MATCH, top = 20))

        return col
    }

    // ====================================================================
    // Music
    // ====================================================================
    private fun buildMusic(): LinearLayout {
        val box = card()
        box.addView(cardTitle("Music", "Plays your songs in random order."))
        musicNow = txt("", 14f, Palette.TEXT_DIM, Fonts.medium)
        box.addView(musicNow, lp(w = MATCH, top = 12))

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val play = primaryButton(R.drawable.ic_power, "Play") {
            music(if (MusicPlayer.playing) "MUSIC_PAUSE" else "MUSIC_PLAY")
        }
        musicPlayLabel = play.getChildAt(1) as TextView
        controls.addView(play, lp(w = 0, weight = 1f, end = 5))
        controls.addView(
            secondaryButton(R.drawable.ic_chevron_right, "Next") { music("MUSIC_NEXT") },
            lp(w = 0, weight = 1f, start = 5)
        )
        box.addView(controls, lp(w = MATCH, top = 12))
        box.addView(
            secondaryButton(R.drawable.ic_plus, "Add songs") { pickSongs() },
            lp(w = MATCH, top = 10)
        )

        musicList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(musicList, lp(w = MATCH, top = 8))
        rebuildSongs()
        return box
    }

    private fun music(action: String) {
        if (Playlist.songs(this).isEmpty()) {
            Toast.makeText(this, "Add some songs first", Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasPerms()) {
            requestPermissions(perms, REQ_PERMS)
            return
        }
        val i = Intent(this, CallService::class.java).setAction(action)
        if (CallService.running) startService(i) else startForegroundService(i)
        h.postDelayed({ refreshMusic() }, 300)
    }

    private fun pickSongs() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("audio/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, REQ_SONGS)
    }

    private fun addSongs(data: Intent) {
        val picked = mutableListOf<Uri>()
        val clip = data.clipData
        if (clip != null) for (n in 0 until clip.itemCount) picked.add(clip.getItemAt(n).uri)
        else data.data?.let { picked.add(it) }

        val list = Playlist.songs(this).toMutableList()
        for (uri in picked) {
            if (list.size >= Playlist.MAX) {
                Toast.makeText(this, "Maximum ${Playlist.MAX} songs", Toast.LENGTH_SHORT).show()
                break
            }
            if (list.any { it.uri == uri.toString() }) continue
            try {
                // تا بعد از بستن اپ هم اجازه‌ی خواندن فایل بماند
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                list.add(Song(uri.toString(), songName(uri)))
            } catch (e: SecurityException) { e.printStackTrace() }
        }
        Playlist.save(this, list)
        musicListOpen = true
        rebuildSongs()
    }

    private fun songName(uri: Uri): String = try {
        contentResolver.query(
            uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Song"
    } catch (e: Exception) { "Song" }

    private fun removeSong(song: Song) {
        Playlist.save(this, Playlist.songs(this).filter { it.uri != song.uri })
        try {
            contentResolver.releasePersistableUriPermission(
                Uri.parse(song.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {}
        rebuildSongs()
    }

    private fun rebuildSongs() {
        musicList.removeAllViews()
        val songs = Playlist.songs(this)
        if (songs.isEmpty()) return
        musicList.addView(
            txt(if (musicListOpen) "Hide songs" else "Show ${songs.size} songs", 14f, Palette.ACCENT, Fonts.medium).apply {
                setPadding(0, dp(10), 0, dp(10))
                isClickable = true
                isFocusable = true
                setOnClickListener { musicListOpen = !musicListOpen; rebuildSongs() }
            }
        )
        if (!musicListOpen) return
        for (s in songs) {
            val remove = iconView(R.drawable.ic_trash, 20, Palette.TEXT_DIM).apply {
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                setPadding(dp(10), dp(10), dp(10), dp(10))
                isClickable = true
                isFocusable = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                contentDescription = "Remove ${s.name}"
                setOnClickListener { removeSong(s) }
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(txt(s.name, 14f, Palette.TEXT).apply { maxLines = 2 }, lp(w = 0, weight = 1f))
                addView(remove, LinearLayout.LayoutParams(dp(40), dp(40)))
            }
            musicList.addView(row, lp(w = MATCH, top = 4))
        }
    }

    private fun refreshMusic() {
        val running = CallService.running
        val playing = running && MusicPlayer.playing
        val now = if (running) MusicPlayer.current else null
        musicPlayLabel.text = if (playing) "Pause" else "Play"
        musicNow.text = now ?: "${Playlist.songs(this).size} songs in your list"
    }

    // ====================================================================
    // Contacts
    // ====================================================================
    private fun buildContacts(): LinearLayout {
        val col = column()
        val title = pageTitle("Contacts", "Names you can call by voice.")
        contactsSubtitle = title.getChildAt(1) as TextView
        col.addView(title, lp(w = MATCH))

        contactsCard = card()
        col.addView(contactsCard, lp(w = MATCH, top = 20))

        val form = card()
        form.addView(cardTitle("Add a contact", "Use the name you will say out loud."))
        nameEdit = field(
            "Name in English, e.g. father", R.drawable.ic_user,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        numberEdit = field("Phone number", R.drawable.ic_phone, InputType.TYPE_CLASS_PHONE)
        form.addView(nameEdit, lp(w = MATCH, top = 16))
        form.addView(numberEdit, lp(w = MATCH, top = 10))
        formError = txt("", 13f, Palette.BAD).apply { visibility = View.GONE }
        form.addView(formError, lp(w = MATCH, top = 10))

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(
            secondaryButton(R.drawable.ic_user_plus, "From phone") { pickContact() },
            lp(w = 0, weight = 1f, end = 5)
        )
        buttons.addView(
            primaryButton(R.drawable.ic_plus, "Add") { addContact() },
            lp(w = 0, weight = 1f, start = 5)
        )
        form.addView(buttons, lp(w = MATCH, top = 14))
        col.addView(form, lp(w = MATCH, top = 16))
        return col
    }

    private fun field(hint: String, iconRes: Int, type: Int) = EditText(this).apply {
        this.hint = hint
        setHintTextColor(Palette.TEXT_FAINT)
        setTextColor(Palette.TEXT)
        textSize = 15f
        inputType = type
        setSingleLine(true)
        minimumHeight = dp(52)
        background = shape(Palette.SURFACE_HI, 14, Palette.OUTLINE, 1)
        setPadding(dp(14), dp(14), dp(14), dp(14))
        setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        compoundDrawablePadding = dp(12)
        compoundDrawableTintList = ColorStateList.valueOf(Palette.TEXT_DIM)
        setOnFocusChangeListener { v, focused ->
            v.background = if (focused) shape(Palette.SURFACE_HI, 14, Palette.ACCENT, 2)
            else shape(Palette.SURFACE_HI, 14, Palette.OUTLINE, 1)
        }
    }

    private fun showError(msg: String?) {
        if (msg == null) {
            formError.visibility = View.GONE
        } else {
            formError.text = msg
            formError.visibility = View.VISIBLE
        }
    }

    private fun addContact() {
        val err = Store.addContact(this, nameEdit.text.toString(), numberEdit.text.toString())
        if (err != null) {
            showError(err)
            return
        }
        showError(null)
        nameEdit.setText("")
        numberEdit.setText("")
        nameEdit.clearFocus()
        numberEdit.clearFocus()
        rebuildContacts()
        Toast.makeText(this, "Contact added", Toast.LENGTH_SHORT).show()
    }

    private fun pickContact() {
        try {
            startActivityForResult(
                Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI),
                REQ_PICK
            )
        } catch (e: Exception) {
            Toast.makeText(this, "No contacts app found", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SONGS && resultCode == RESULT_OK && data != null) {
            addSongs(data)
            return
        }
        if (requestCode != REQ_PICK || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            val cols = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            contentResolver.query(uri, cols, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return
                val name = (c.getString(0) ?: "").trim().lowercase()
                val number = c.getString(1) ?: ""
                numberEdit.setText(number)
                if (Regex("^[a-z ]{2,20}$").matches(name)) {
                    nameEdit.setText(name)
                    showError(null)
                } else {
                    nameEdit.setText("")
                    nameEdit.requestFocus()
                    showError("Type the name in English letters so the voice engine can recognize it.")
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Could not read that contact", Toast.LENGTH_SHORT).show()
        }
    }

    private fun rebuildContacts() {
        val list = Store.contacts(this)
        contactsSubtitle.text = "${list.size} of ${Store.MAX} saved. Say “call my” and the name."
        contactsCard.removeAllViews()
        if (list.isEmpty()) {
            contactsCard.addView(
                emptyState(
                    R.drawable.ic_users, "No contacts yet",
                    "Add a name below, then say “Hey Robo” and “Call my father”."
                )
            )
            return
        }
        list.forEachIndexed { i, c ->
            if (i > 0) contactsCard.addView(divider(), lp(w = MATCH, h = 1, top = 12, bottom = 12))
            contactsCard.addView(contactRow(c))
        }
    }

    private fun contactRow(c: Contact): LinearLayout {
        val shown = c.name.replaceFirstChar { it.uppercase() }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val avatar = FrameLayout(this).apply {
            background = shape(tint(Palette.ACCENT, 34), oval = true)
            addView(
                txt(shown.take(1), 17f, Palette.ACCENT, Fonts.bold),
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER)
            )
        }
        row.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)))
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(txt(shown, 16f, Palette.TEXT, Fonts.medium))
            addView(txt(c.number, 13f, Palette.TEXT_DIM), lp(top = 1))
            addView(txt("Say “call my ${c.name}”", 12f, Palette.TEXT_DIM), lp(top = 2))
        }
        row.addView(texts, lp(w = 0, weight = 1f, start = 14))
        val del = FrameLayout(this).apply {
            background = pressable(Color.TRANSPARENT, oval = true, ripple = tint(Palette.BAD, 50))
            isClickable = true
            isFocusable = true
            contentDescription = "Remove $shown"
            addView(
                iconView(R.drawable.ic_trash, 20, Palette.TEXT_DIM),
                FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            )
            setOnClickListener {
                confirm("Remove $shown?", "You will no longer be able to call $shown by voice.", "Remove") {
                    Store.removeContact(this@MainActivity, c.name)
                    rebuildContacts()
                }
            }
        }
        row.addView(del, lp(w = dp(44), h = dp(44), start = 6))
        return row
    }

    // ====================================================================
    // Activity
    // ====================================================================
    private fun buildActivity(): LinearLayout {
        val col = column()
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(pageTitle("Activity", "Calls handled by voice."), lp(w = 0, weight = 1f))
        clearBtn = txt("Clear", 14f, Palette.ACCENT, Fonts.medium).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                confirm("Clear activity?", "This removes the call history from this phone.", "Clear") {
                    Store.clearHistory(this@MainActivity)
                    refresh(true)
                }
            }
        }
        head.addView(clearBtn)
        col.addView(head, lp(w = MATCH))
        activityCard = card()
        col.addView(activityCard, lp(w = MATCH, top = 20))
        return col
    }

    private fun eventRow(e: Event): LinearLayout {
        val (icon, color, title) = when (e.type) {
            Store.EV_ANSWERED -> Triple(R.drawable.ic_phone, Palette.OK, "Answered by voice")
            Store.EV_REJECTED -> Triple(R.drawable.ic_phone_off, Palette.BAD, "Rejected by voice")
            Store.EV_OUTGOING -> Triple(R.drawable.ic_phone_outgoing, Palette.ACCENT, "Called by voice")
            else -> Triple(R.drawable.ic_phone_incoming, Palette.WARN, "Incoming call")
        }
        val whenText = DateUtils.getRelativeTimeSpanString(
            e.ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
        ).toString()
        return listRow(
            icon, color, title, e.label.replaceFirstChar { it.uppercase() },
            txt(whenText, 12f, Palette.TEXT_DIM)
        )
    }

    private fun rebuildActivity(hist: List<Event>) {
        activityCard.removeAllViews()
        recentList.removeAllViews()
        clearBtn.visibility = if (hist.isEmpty()) View.GONE else View.VISIBLE
        recentCard.visibility = if (hist.isEmpty()) View.GONE else View.VISIBLE
        if (hist.isEmpty()) {
            activityCard.addView(
                emptyState(
                    R.drawable.ic_clock, "No activity yet",
                    "Calls you answer, reject or place by voice show up here."
                )
            )
            return
        }
        hist.forEachIndexed { i, e ->
            if (i > 0) activityCard.addView(divider(), lp(w = MATCH, h = 1, top = 12, bottom = 12))
            activityCard.addView(eventRow(e))
        }
        hist.take(3).forEachIndexed { i, e ->
            recentList.addView(eventRow(e), lp(w = MATCH, top = if (i == 0) 12 else 14))
        }
    }

    // ====================================================================
    // Settings
    // ====================================================================
    private fun buildSettings(): LinearLayout {
        val col = column()
        col.addView(pageTitle("Settings"), lp(w = MATCH))

        // --- voice assistant ---
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        assistantSwitch = Switch(this).apply {
            thumbTintList = ColorStateList(states, intArrayOf(Palette.ACCENT, Palette.TEXT_DIM))
            trackTintList = ColorStateList(
                states, intArrayOf(tint(Palette.ACCENT, 110), tint(Palette.TEXT_DIM, 70))
            )
            setOnCheckedChangeListener { _, on -> if (!syncing) setAssistant(on) }
        }
        val ast = card()
        ast.addView(
            listRow(
                R.drawable.ic_mic, Palette.ACCENT, "Hey Robo mode",
                "Hands-free calling by voice", assistantSwitch
            )
        )
        ast.addView(
            txt(
                "Say “Hey Robo”, then “Call my father”. Answer “Yes” or “No”. Say “Bye Robo” to stop.",
                13f, Palette.TEXT_DIM
            ).apply { setLineSpacing(0f, 1.15f) },
            lp(w = MATCH, top = 14)
        )
        col.addView(ast, lp(w = MATCH, top = 20))

        // --- voice training (filled by rebuildTrainCard) ---
        trainCard = card()
        col.addView(trainCard, lp(w = MATCH, top = 16))

        // --- gadget ---
        gadgetSettingsValue = StatusValue(this)
        val gad = card()
        gad.addView(
            listRow(
                R.drawable.ic_monitor, Palette.ACCENT, "OLED display",
                "Shows who is calling", gadgetSettingsValue
            )
        )
        gad.addView(
            secondaryButton(R.drawable.ic_refresh, "Search for gadget") {
                if (CallService.running) {
                    startService(Intent(this, CallService::class.java).setAction("RESCAN"))
                    Toast.makeText(this, "Searching for the gadget", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Turn on Ride Mode first", Toast.LENGTH_SHORT).show()
                }
            },
            lp(w = MATCH, top = 16)
        )
        col.addView(gad, lp(w = MATCH, top = 16))

        // --- shortcuts ---
        val sc = card()
        sc.addView(cardTitle("Shortcuts"))
        var first = true
        if (Build.VERSION.SDK_INT >= 33) {
            sc.addView(
                linkRow(
                    R.drawable.ic_ride, Palette.OK, "Add Ride Mode tile",
                    "Start it from Quick Settings"
                ) { addTile() },
                lp(w = MATCH, top = 8)
            )
            first = false
        }
        sc.addView(
            linkRow(
                R.drawable.ic_battery, Palette.WARN, "Battery and autostart",
                "Set Battery saver to No restrictions and turn on Autostart"
            ) {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:$packageName"))
                )
            },
            lp(w = MATCH, top = if (first) 8 else 0)
        )
        col.addView(sc, lp(w = MATCH, top = 16))

        // --- footer ---
        val foot = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        foot.addView(txt("RoboCall ${versionName()}  made with", 12f, Palette.TEXT_DIM))
        foot.addView(iconView(R.drawable.ic_heart, 14, Palette.BAD), lp(start = 5, end = 5))
        foot.addView(txt("by Roboram", 12f, Palette.TEXT_DIM))
        col.addView(foot, lp(w = MATCH, top = 24))
        return col
    }

    private fun manualSensitivity(): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(divider(), lp(w = MATCH, h = 1, top = 16, bottom = 16))
        box.addView(txt("Manual sensitivity", 15f, Palette.TEXT, Fonts.medium))
        val bar = SeekBar(this).apply {
            max = 100
            progress = (((Store.wakeConf(this@MainActivity) - 0.2) / 0.6) * 100).toInt().coerceIn(0, 100)
            progressTintList = ColorStateList.valueOf(Palette.ACCENT)
            thumbTintList = ColorStateList.valueOf(Palette.ACCENT)
            progressBackgroundTintList = ColorStateList.valueOf(Palette.OUTLINE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) Store.setWakeConf(this@MainActivity, 0.2 + (p / 100.0) * 0.6)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        box.addView(bar, lp(w = MATCH, top = 8))
        val ends = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ends.addView(txt("Wakes easily", 12f, Palette.TEXT_DIM), lp(w = 0, weight = 1f))
        ends.addView(txt("Fewer false wakes", 12f, Palette.TEXT_DIM))
        box.addView(ends, lp(w = MATCH))
        return box
    }

    private fun rebuildTrainCard() {
        val prof = Store.wakeProfile(this)
        lastProfileTs = prof?.ts ?: -1L
        trainCard.removeAllViews()

        val status = StatusValue(this)
        if (prof == null) status.set(StatusValue.Kind.IDLE, "Default")
        else status.set(
            when (prof.quality) {
                "Good" -> StatusValue.Kind.OK
                "Fair" -> StatusValue.Kind.WARN
                else -> StatusValue.Kind.BAD
            },
            prof.quality
        )
        trainCard.addView(
            listRow(
                R.drawable.ic_user, Palette.ACCENT, "My voice profile",
                if (prof == null) "Not trained yet" else "Trained " + DateUtils.getRelativeTimeSpanString(
                    prof.ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
                ),
                status
            )
        )

        val body = if (prof == null)
            "Say “Hey Robo” a few times so RoboCall learns how you say it and what to ignore. It takes about a minute."
        else
            "Heard as ${prof.phrases.joinToString(", ") { "“$it”" }}. " +
                "Caught ${prof.matched} of ${prof.attempts} times, " +
                "${prof.falseTriggers} false wake-ups, threshold ${Math.round(prof.threshold * 100)} percent."
        trainCard.addView(
            txt(body, 13f, Palette.TEXT_DIM).apply { setLineSpacing(0f, 1.15f) },
            lp(w = MATCH, top = 14)
        )

        if (prof == null) trainCard.addView(manualSensitivity(), lp(w = MATCH))

        trainCard.addView(
            primaryButton(R.drawable.ic_mic, if (prof == null) "Train my voice" else "Train again") {
                TrainingDialog(this) { refresh(true) }.show()
            },
            lp(w = MATCH, top = 16)
        )
        if (prof != null) {
            trainCard.addView(
                secondaryButton(R.drawable.ic_refresh, "Reset to default", Palette.TEXT_DIM) {
                    confirm(
                        "Reset voice profile?",
                        "RoboCall goes back to the default “Hey Robo” settings.",
                        "Reset"
                    ) {
                        Store.clearWakeProfile(this)
                        if (CallService.running) {
                            startService(Intent(this, CallService::class.java).setAction("WAKE_RELOAD"))
                        }
                        rebuildTrainCard()
                    }
                },
                lp(w = MATCH, top = 12)
            )
        }
    }

    private fun linkRow(
        icon: Int, color: Int, title: String, subtitle: String, onClick: () -> Unit
    ): LinearLayout {
        val row = listRow(icon, color, title, subtitle, iconView(R.drawable.ic_chevron_right, 20, Palette.TEXT_DIM))
        row.background = pressable(Color.TRANSPARENT, 12)
        row.isClickable = true
        row.isFocusable = true
        row.setPadding(0, dp(10), 0, dp(10))
        row.setOnClickListener { onClick() }
        return row
    }

    private fun addTile() {
        try {
            getSystemService(android.app.StatusBarManager::class.java)
                .requestAddTileService(
                    ComponentName(this, RideTile::class.java),
                    "Ride Mode",
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_ride),
                    mainExecutor
                ) { }
        } catch (e: Exception) {
            Toast.makeText(
                this, "Add it manually: swipe down, tap Edit, drag Ride Mode", Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    private fun setAssistant(on: Boolean) {
        Store.setAssistant(this, on)
        if (CallService.running) {
            startService(
                Intent(this, CallService::class.java)
                    .setAction(if (on) "ASSISTANT_ON" else "ASSISTANT_OFF")
            )
        } else if (on) {
            Toast.makeText(this, "Turn on Ride Mode to activate it", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirm(title: String, message: String, action: String, onYes: () -> Unit) {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(action) { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ====================================================================
    // Behaviour
    // ====================================================================
    private fun toggle() {
        if (CallService.running) {
            stopService(Intent(this, CallService::class.java))
            h.postDelayed({ refresh(true) }, 300)
        } else if (hasPerms()) {
            startForegroundService(Intent(this, CallService::class.java))
            h.postDelayed({ refresh(true) }, 400)
        } else {
            requestPermissions(perms, REQ_PERMS)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasPerms() && !CallService.running) {
            startForegroundService(Intent(this, CallService::class.java))
        }
        h.postDelayed({ refresh(true) }, 400)
    }

    private fun refresh(force: Boolean = false) {
        refreshMusic()
        val running = CallService.running
        val ready = CallService.modelReady
        val granted = hasPerms()

        // hero + chip: rebuilt only when the state actually changes
        if (force || lastRunning != running || lastReady != ready) {
            lastRunning = running
            lastReady = ready
            if (running) {
                if (ready) chip.set("Listening", Palette.OK) else chip.set("Starting", Palette.WARN)
                stateTitle.text = "Ride Mode is on"
                stateDesc.text = if (ready) "Listening for incoming calls.\nYou can close this screen."
                else "Loading the voice model.\nThe first start takes a few seconds."
                powerLabel.text = "Stop"
                powerLabel.setTextColor(Palette.ON_ACCENT)
                powerIcon.imageTintList = ColorStateList.valueOf(Palette.ON_ACCENT)
                powerBtn.background = RippleDrawable(
                    ColorStateList.valueOf(tint(Color.BLACK, 40)),
                    GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(Color.parseColor("#34D399"), Color.parseColor("#22D3EE"))
                    ).apply { setShape(GradientDrawable.OVAL) },
                    shape(Color.WHITE, oval = true)
                )
                powerBtn.contentDescription = "Stop Ride Mode"
                startPulse()
            } else {
                chip.set("Off", Palette.TEXT_DIM)
                stateTitle.text = "Ride Mode is off"
                stateDesc.text = "Turn it on to answer and reject\ncalls by voice."
                powerLabel.text = "Start"
                powerLabel.setTextColor(Palette.ACCENT)
                powerIcon.imageTintList = ColorStateList.valueOf(Palette.ACCENT)
                powerBtn.background = pressable(
                    Palette.SURFACE_HI, strokeColor = Palette.ACCENT, strokeDp = 2, oval = true,
                    ripple = tint(Palette.ACCENT, 50)
                )
                powerBtn.contentDescription = "Start Ride Mode"
                stopPulse()
            }
            wave.setActive(running && ready)
        }

        permBanner.visibility = if (granted) View.GONE else View.VISIBLE

        // system check
        serviceValue.set(
            if (running) StatusValue.Kind.OK else StatusValue.Kind.IDLE,
            if (running) "Running" else "Stopped"
        )
        permValue.set(
            if (granted) StatusValue.Kind.OK else StatusValue.Kind.BAD,
            if (granted) "Granted" else "Needed"
        )
        when {
            !running -> modelValue.set(StatusValue.Kind.IDLE, "Idle")
            ready -> modelValue.set(StatusValue.Kind.OK, "Ready")
            else -> modelValue.set(StatusValue.Kind.WARN, "Loading")
        }
        val gs = GadgetClient.state
        val gKind = when {
            gs == "Connected" -> StatusValue.Kind.OK
            gs == "Off" -> StatusValue.Kind.IDLE
            gs.endsWith("…") -> StatusValue.Kind.WARN
            else -> StatusValue.Kind.BAD
        }
        val gText = if (gs == "BT unavailable") "Bluetooth off" else gs
        gadgetValue.set(gKind, gText)
        gadgetSettingsValue.set(gKind, gText)

        // assistant switch mirrors the stored setting
        val on = Store.assistantOn(this)
        if (assistantSwitch.isChecked != on) {
            syncing = true
            assistantSwitch.isChecked = on
            syncing = false
        }

        // voice profile card
        val profTs = Store.wakeProfile(this)?.ts ?: -1L
        if (profTs != lastProfileTs) rebuildTrainCard()

        // history lists
        val hist = Store.history(this)
        if (force || hist != lastHistory) {
            lastHistory = hist
            rebuildActivity(hist)
        }
    }

    private fun makePulse(v: View, delay: Long) = ObjectAnimator.ofPropertyValuesHolder(
        v,
        PropertyValuesHolder.ofFloat(View.SCALE_X, 0.95f, 1.45f),
        PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.95f, 1.45f),
        PropertyValuesHolder.ofFloat(View.ALPHA, 0.6f, 0f)
    ).apply {
        duration = 2000
        startDelay = delay
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        start()
    }

    private fun startPulse() {
        if (pulsing) return
        pulsing = true
        pulse1 = makePulse(ring1, 0)
        pulse2 = makePulse(ring2, 1000)
    }

    private fun stopPulse() {
        if (!pulsing) return
        pulsing = false
        pulse1?.cancel()
        pulse2?.cancel()
        ring1.alpha = 0f
        ring2.alpha = 0f
    }

    override fun onResume() {
        super.onResume()
        h.post(poll)
    }

    override fun onPause() {
        super.onPause()
        h.removeCallbacks(poll)
    }
}
