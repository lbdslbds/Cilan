package io.github.lbdslbds.cilan

import android.content.Context
import android.icu.util.ULocale
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.view.translation.TranslationContext
import android.view.translation.TranslationManager
import android.view.translation.TranslationRequest
import android.view.translation.TranslationRequestValue
import android.view.translation.TranslationSpec
import android.view.translation.Translator
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import javax.net.ssl.HttpsURLConnection

class Translations(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var ticket = 0
    private var task: Future<*>? = null
    private var session: Translator? = null
    private var signal: CancellationSignal? = null
    private var timer: Runnable? = null

    fun cancel() {
        ticket++
        timer?.let { main.removeCallbacks(it) }
        timer = null
        task?.cancel(true)
        task = null
        signal?.cancel()
        signal = null
        runCatching { session?.destroy() }
        session = null
    }

    fun close() { cancel(); worker.shutdownNow() }

    fun translate(text: String, fromChinese: Boolean, local: Boolean, done: (String?, String?) -> Unit) {
        cancel()
        val id = ticket
        fun finish(value: String?, error: String?) {
            if (ticket != id) return
            cancel()
            done(value, error)
        }
        val noModel = "手机未提供可用的中英离线翻译包。可检查系统语言设置，或手动选择联网翻译。"
        timer = Runnable { finish(null, if (local) noModel else "连接超时，请稍后重试。") }
        main.postDelayed(timer!!, if (local) 12000L else 45000L)
        if (!local) {
            task = worker.submit {
                try {
                    val result = segments(text).joinToString("\n") { line ->
                        line.joinToString(if (fromChinese) " " else "") {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException()
                            request(it, fromChinese)
                        }
                    }
                    main.post { finish(result, null) }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                } catch (ex: Exception) {
                    val message = when (ex) {
                        is Limit -> "MyMemory 的免费额度已用完，请稍后重试或选择本机翻译。"
                        is SocketTimeoutException -> "连接超时，请稍后重试。"
                        else -> "未获得译文，请检查网络或尝试本机翻译。"
                    }
                    main.post { finish(null, message) }
                }
            }
            return
        }
        val manager = context.getSystemService(TranslationManager::class.java)
            ?: return finish(null, noModel)
        val en = TranslationSpec(ULocale.ENGLISH, TranslationSpec.DATA_FORMAT_TEXT)
        val zh = TranslationSpec(ULocale.SIMPLIFIED_CHINESE, TranslationSpec.DATA_FORMAT_TEXT)
        val spec = if (fromChinese) TranslationContext.Builder(zh, en) else TranslationContext.Builder(en, zh)
        val input = TranslationRequest.Builder().setTranslationRequestValues(
            listOf(TranslationRequestValue.forText(text))).build()
        try {
            manager.createOnDeviceTranslator(spec.build(), context.mainExecutor) { translator ->
                if (id != ticket) {
                    runCatching { translator?.destroy() }
                } else if (translator == null) {
                    finish(null, noModel)
                } else {
                    session = translator
                    val active = CancellationSignal()
                    signal = active
                    try {
                        translator.translate(input, active, context.mainExecutor) { response ->
                            val translated = response.translationResponseValues[0]?.text?.toString()
                            if (translated.isNullOrBlank()) finish(null, noModel)
                            else finish(translated, null)
                        }
                    } catch (_: RuntimeException) { finish(null, noModel) }
                }
            }
        } catch (_: RuntimeException) { finish(null, noModel) }
    }

    private fun request(part: String, fromChinese: Boolean): String {
        val connection = URL(translationUrl(part, fromChinese)).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 12000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "Cilan-Android/1.0 (github.com/lbdslbds/Cilan)")
            if (connection.responseCode == 429) throw Limit()
            if (connection.responseCode != 200) throw IOException()
            val data = connection.inputStream.use { it.readNBytes(262145) }
            if (data.size > 262144) throw IOException()
            return parseTranslation(String(data, Charsets.UTF_8))
        } finally { connection.disconnect() }
    }
}

internal class Limit : IOException()

internal fun parseTranslation(payload: String): String {
    val body = JSONObject(payload)
    if (body.optBoolean("quotaFinished") || body.optInt("responseStatus") == 429) throw Limit()
    if (body.optInt("responseStatus") != 200) throw IOException()
    val translated = body.optJSONObject("responseData")?.opt("translatedText") as? String
        ?: throw IOException()
    return translated.trim().replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .ifBlank { throw IOException() }
}
