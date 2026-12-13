package com.example.callvoice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject

data class Song(val uri: String, val name: String)

/** لیست آهنگ‌هایی که کاربر انتخاب کرده. */
object Playlist {
    const val MAX = 100 // اندروید تعداد مجوزهای ماندگار فایل را محدود می‌کند

    private fun p(c: Context) = c.getSharedPreferences("music", Context.MODE_PRIVATE)

    fun songs(c: Context): List<Song> = try {
        val arr = JSONArray(p(c).getString("songs", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Song(o.getString("uri"), o.getString("name"))
        }
    } catch (_: Exception) { emptyList() }

    fun save(c: Context, list: List<Song>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        p(c).edit().putString("songs", arr.toString()).apply()
    }
}

/** پخش تصادفی لیست، یکی‌یکی و بدون تکرار تا همه پخش شوند. داخل CallService زندگی می‌کند. */
class MusicPlayer(private val ctx: Context) {

    companion object {
        @Volatile var playing = false
        @Volatile var current: String? = null
    }

    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var player: MediaPlayer? = null
    private var prepared = false
    private var wanted = false      // کاربر می‌خواهد آهنگ پخش شود
    private var focusHold = false   // صدای دیگری موقتاً جلو آمده
    private var callHold = false    // تماس در جریان است
    private val queue = ArrayDeque<Song>()
    private var lastUri: String? = null
    private var fails = 0

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { focusHold = true; apply() }
                AudioManager.AUDIOFOCUS_GAIN -> { focusHold = false; apply() }
            }
        }
        .build()

    // اگر هدست قطع شد، آهنگ از بلندگوی گوشی پخش نشود
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = pause()
    }

    init {
        val f = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(noisy, f, Context.RECEIVER_EXPORTED)
        else ctx.registerReceiver(noisy, f)
    }

    fun play() {
        if (Playlist.songs(ctx).isEmpty()) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        wanted = true
        focusHold = false
        fails = 0
        if (player == null) next() else apply()
    }

    fun pause() {
        wanted = false
        apply()
    }

    fun next() {
        release()
        val all = Playlist.songs(ctx)
        queue.removeAll { it !in all }
        if (queue.isEmpty()) {
            val mixed = all.shuffled().toMutableList()
            // دور جدید با همان آهنگ قبلی شروع نشود
            if (mixed.size > 1 && mixed.first().uri == lastUri) mixed.add(mixed.removeAt(0))
            queue.addAll(mixed)
        }
        val song = queue.removeFirstOrNull() ?: run { stop(); return }
        lastUri = song.uri
        current = song.name
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(attrs)
            mp.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setDataSource(ctx, Uri.parse(song.uri))
            mp.setOnPreparedListener { prepared = true; fails = 0; apply() }
            mp.setOnCompletionListener { next() }
            mp.setOnErrorListener { _, _, _ -> skipBroken(); true }
            mp.prepareAsync()
        } catch (e: Exception) {
            e.printStackTrace()
            skipBroken()
        }
    }

    // فایل پاک‌شده یا خراب: برو بعدی، ولی اگر همه خراب بودند متوقف شو
    private fun skipBroken() {
        if (++fails >= Playlist.songs(ctx).size) stop() else next()
    }

    fun holdForCall(hold: Boolean) {
        callHold = hold
        apply()
    }

    private fun apply() {
        val mp = player
        val should = wanted && !focusHold && !callHold
        playing = should && mp != null
        if (mp == null || !prepared) return
        try {
            if (should && !mp.isPlaying) mp.start()
            else if (!should && mp.isPlaying) mp.pause()
        } catch (e: IllegalStateException) { e.printStackTrace() }
    }

    private fun release() {
        prepared = false
        player?.release()
        player = null
    }

    fun stop() {
        wanted = false
        release()
        queue.clear()
        playing = false
        current = null
        audio.abandonAudioFocusRequest(focus)
    }

    fun destroy() {
        stop()
        ctx.unregisterReceiver(noisy)
    }
}
