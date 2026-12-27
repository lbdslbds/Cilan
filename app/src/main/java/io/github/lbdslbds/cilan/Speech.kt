package io.github.lbdslbds.cilan

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Do not bind a speech engine until the first tap. Never substitute US for UK or vice versa. */
class Speech(private val activity: Activity, private val status: (Boolean) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: (() -> Unit)? = null
    private var epoch = 0
    private var active = ""
    private val expire = Runnable { close() }
    private var issue: AlertDialog? = null

    fun play(text: String, region: String, rate: Float) {
        if (text.isBlank()) return
        stop()
        val locale = when (region) { "UK" -> Locale.UK; "US" -> Locale.US; else -> Locale.SIMPLIFIED_CHINESE }
        val name = when (region) { "UK" -> "英式英语"; "US" -> "美式英语"; else -> "普通话" }
        status(true)
        val action = fun() {
            val engine = tts ?: return
            val voice = engine.voices.orEmpty().asSequence().filter {
                it.locale.language == locale.language && it.locale.country == locale.country &&
                    !it.isNetworkConnectionRequired &&
                    !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }.maxByOrNull { it.quality }
            if (voice == null || engine.setVoice(voice) == TextToSpeech.ERROR) {
                unavailable(name)
                return
            }
            engine.setSpeechRate(rate)
            val lines = segments(text, 2400).flatten()
            val id = (++epoch).toString()
            active = id
            for ((index, part) in lines.withIndex()) {
                val key = if (index == lines.lastIndex) id else "$id:$index"
                if (engine.speak(part, TextToSpeech.QUEUE_ADD, null, key) == TextToSpeech.ERROR) {
                    unavailable(name)
                    return
                }
            }
        }
        if (ready) { runCatching { action() }.onFailure { unavailable(name) }; return }
        pending = { runCatching { action() }.onFailure { unavailable(name) } }
        if (tts != null) return
        val initEpoch = ++initialization
        tts = TextToSpeech(activity.applicationContext) { code ->
            main.post {
                if (initialization != initEpoch) return@post
                if (code != TextToSpeech.SUCCESS) { unavailable(name); return@post }
                ready = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String) = Unit
                    override fun onDone(id: String) { main.post { if (active == id) stop() } }
                    @Deprecated("Engine callback")
                    override fun onError(id: String) {
                        main.post { if (active == id.substringBefore(':')) unavailable("所选语言") }
                    }
                })
                val queued = pending
                pending = null
                queued?.invoke()
            }
        }
    }

    private var initialization = 0

    private fun unavailable(name: String) {
        close()
        if (activity.isFinishing || activity.isDestroyed) return
        issue = AlertDialog.Builder(activity).setTitle("请检查语音包")
            .setMessage("系统语音引擎无法离线朗读$name。请在系统的「文字转语音」设置中安装对应语音包或更换引擎。")
            .setNegativeButton("关闭", null).setPositiveButton("语音设置") { _, _ ->
                runCatching { activity.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                    .onFailure { activity.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
            }.show()
    }

    fun stop() {
        pending = null
        active = ""
        main.removeCallbacks(expire)
        if (ready) runCatching { tts?.stop() }
        if (tts != null) main.postDelayed(expire, 15000L)
        status(false)
    }

    fun close() {
        stop()
        main.removeCallbacks(expire)
        initialization++
        ready = false
        runCatching { tts?.shutdown() }
        tts = null
        issue?.dismiss()
        issue = null
    }
}
