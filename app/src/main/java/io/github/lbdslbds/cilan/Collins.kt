package io.github.lbdslbds.cilan

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.SocketTimeoutException
import javax.net.ssl.HttpsURLConnection

const val CREDIT = "www.collinsdictionary.com © HarperCollins Publishers Ltd 2025"
const val APPLY = "https://blog.collinsdictionary.com/collins-api-apply-for-a-key/"
private const val API = "https://api.collinsdictionary.com/api/v1/dictionaries"
private const val MAX_RESPONSE = 512 * 1024
private val codePattern = Regex("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,99}")
private val wordPattern = Regex("""[\p{L}\p{M}\d.'’·+\-]+(?: [\p{L}\p{M}\d.'’·+\-]+){0,4}""")

fun validWord(input: String) = input.length in 1..96 && input.any { it.isLetter() } &&
    wordPattern.matches(input)
fun validKey(input: String) = input.length in 1..512 && input.all { it.code in 33..126 }
class Notice(val detail: String) : Exception(detail)

data class Book(val code: String, val name: String)
data class Sound(val url: String, val accent: String)
data class Entry(val title: String, val id: String, val html: String, val sounds: List<Sound>)

fun interface Transport {
    fun get(path: String, key: String): String
}

class CollinsHttp : Transport {
    @Volatile private var current: HttpsURLConnection? = null
    fun cancel() { current?.disconnect() }

    override fun get(path: String, key: String): String {
        if (!validKey(key)) throw Notice("请检查 Collins API 密钥")
        val conn = URI.create(API + path).toURL().openConnection() as HttpsURLConnection
        current = conn
        try {
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.connectTimeout = 9000
            conn.readTimeout = 12000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Cache-Control", "no-store")
            conn.setRequestProperty("accessKey", key)
            conn.setRequestProperty("User-Agent", "Cilan/1.1 (Android)")
            val status = conn.responseCode
            checkResponse(status, conn.contentType.orEmpty(), path.isEmpty())
            val out = ByteArrayOutputStream()
            conn.inputStream.use { stream ->
                val block = ByteArray(8192)
                while (true) {
                    val size = stream.read(block)
                    if (size < 0) break
                    if (out.size() + size > MAX_RESPONSE) throw Notice("词条过长，无法完整显示")
                    out.write(block, 0, size)
                }
            }
            return out.toString("UTF-8").removePrefix("\uFEFF")
        } catch (_: SocketTimeoutException) {
            throw Notice("连接 Collins 超时，请稍后重试")
        } catch (_: IOException) {
            throw Notice("无法连接 Collins，请检查网络后重试")
        } finally {
            current = null
            conn.disconnect()
        }
    }
}

fun checkResponse(status: Int, type: String, catalog: Boolean) {
    val issue = when {
        status == 401 -> "密钥无效，请核对 Collins 发来的 API 密钥"
        status == 429 -> "已达到 Collins 请求限制，请稍后再试"
        status >= 500 -> "Collins 服务暂时不可用，请稍后重试"
        type.contains("text/html", true) || status in 300..399 ->
            "Collins 返回了网页或重定向，请检查网络与 API 访问权限"
        status == 403 -> "访问被拒绝，请检查密钥和词典授权"
        status == 404 && !catalog || status == 204 -> "该词典未收录此词条"
        status != 200 -> "Collins 请求失败（HTTP $status）"
        else -> return
    }
    throw Notice(issue)
}

private fun JSONObject.firstText(vararg names: String): String =
    names.firstNotNullOfOrNull { (opt(it) as? String)?.trim()?.takeIf(String::isNotBlank) }.orEmpty()

private fun Any.items(vararg names: String): List<Any> {
    val array = when (this) {
        is JSONArray -> this
        is JSONObject -> names.firstNotNullOfOrNull { optJSONArray(it) } ?: return listOf(this)
        else -> return emptyList()
    }
    return (0 until array.length()).mapNotNull { array.opt(it) }
}

private fun encoded(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private val mp3 = Regex("""https://api\.collinsdictionary\.com/[^\s<>"']+?\.mp3(?:\?[^\s<>"']*)?""",
    RegexOption.IGNORE_CASE)

fun sound(url: String, language: String = ""): Sound? {
    val uri = runCatching { URI(url.replace("&amp;", "&")) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.host != "api.collinsdictionary.com" ||
        uri.userInfo != null || uri.port != -1 || !uri.path.endsWith(".mp3", true)) return null
    val path = uri.path.lowercase().replace('-', '_')
    val label = when (language.lowercase().replace('-', '_')) {
        "uk", "gb", "en_gb", "british" -> "英音"
        "us", "en_us", "american" -> "美音"
        else -> when {
            "/en_gb" in path || "/en_uk" in path -> "英音"
            "/en_us" in path -> "美音"
            else -> "原音"
        }
    }
    return Sound(uri.toASCIIString(), label)
}

class Collins(private val transport: Transport) {
    private fun request(path: String, key: String): Any {
        val data = transport.get(path, key).trim()
        if (!data.startsWith("[") && !data.startsWith("{")) throw Notice("Collins 未返回有效的词典数据")
        return try {
            JSONTokener(data).nextValue()
        } catch (_: org.json.JSONException) {
            throw Notice("Collins 数据不完整，请重试")
        }
    }

    fun books(key: String): List<Book> {
        val list = request("", key).items("dictionaries", "results").mapNotNull { item ->
            val code = when (item) {
                is JSONObject -> item.firstText("dictionaryCode", "dictCode", "code")
                is String -> item.trim()
                else -> return@mapNotNull null
            }
            if (!codePattern.matches(code)) return@mapNotNull null
            val title = (item as? JSONObject)?.firstText("dictionaryName", "dictName", "name", "title")
            Book(code, title?.take(100).orEmpty().ifEmpty { code })
        }.distinctBy { it.code }
        if (list.isEmpty()) throw Notice("未获得可用词典，请核对密钥和 Collins 授权")
        return list
    }

    fun lookup(key: String, code: String, query: String): Entry {
        if (!validWord(query)) throw Notice("请输入单词或短语")
        require(codePattern.matches(code))
        val response = request("/$code/search/first?q=" + encoded(query) + "&format=html", key)
        val item = response.items("entries", "results").firstOrNull() as? JSONObject
            ?: throw Notice("该词典未收录此词条")
        val entry = item.optJSONObject("entry") ?: item
        val html = entry.firstText("entryContent", "content")
        if (html.isBlank()) throw Notice("该词典未返回词条内容")
        return Entry(entry.firstText("entryLabel", "headword").ifBlank { query },
            entry.firstText("entryId"), html,
            mp3.findAll(html).mapNotNull { sound(it.value) }.distinctBy { it.url }.take(8).toList())
    }

    fun sounds(key: String, code: String, id: String): List<Sound> {
        require(codePattern.matches(code) && id.isNotBlank() && id != "." && id != "..")
        val path = "/$code/entries/" + encoded(id) + "/pronunciations"
        return request(path, key).items("pronunciations", "results").filterIsInstance<JSONObject>()
            .mapNotNull { sound(it.firstText("pronunciationUrl"), it.firstText("lang", "language")) }
            .distinctBy { it.url }.take(8)
    }
}
