package io.github.lbdslbds.cilan

import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8

fun encode(s: String) = URLEncoder.encode(s, UTF_8.name()).replace("+", "%20")

// Split on paragraphs first. Each API query must fit 500 bytes, including UTF-8 punctuation.
// Prefer sentence ends, then whitespace. Never cut a UTF-16 surrogate pair.
fun segments(text: String, maxBytes: Int = 500): List<List<String>> {
    require(maxBytes >= 4)
    return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        buildList {
            var begin = 0
            while (begin < line.length) {
                var end = begin
                var n = 0
                var sentence = begin
                var space = begin
                while (end < line.length) {
                    val c = line.codePointAt(end)
                    n += when { c < 128 -> 1; c < 2048 -> 2; c < 65536 -> 3; else -> 4 }
                    if (n > maxBytes) break
                    end += Character.charCount(c)
                    if (c in 0..65535 && c.toChar() in "。！？!?" ||
                        c == 46 && (end == line.length || line[end].isWhitespace())) sentence = end
                    if (Character.isWhitespace(c)) space = end
                }
                val stop = when {
                    end == line.length -> end
                    sentence > begin -> sentence
                    space > begin -> space
                    else -> end
                }
                line.substring(begin, stop).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                begin = stop
            }
        }
    }.toList()
}

fun detectChinese(text: String): Boolean {
    val han = text.count { it in '\u3400'..'\u9fff' }
    val latin = text.count { it in 'a'..'z' || it in 'A'..'Z' }
    return han > 0 && han * 5 >= latin
}

fun translationUrl(text: String, fromChinese: Boolean): String {
    val pair = if (fromChinese) "zh-CN|en" else "en|zh-CN"
    return "https://api.mymemory.translated.net/get?q=" + encode(text) + "&langpair=" + encode(pair)
}

fun sourceUrl(key: String, oxford: Boolean): String {
    val word = encode(key.replace(' ', '-'))
    return if (oxford) "https://www.oxfordlearnersdictionaries.com/definition/english/$word"
    else "https://www.collinsdictionary.com/dictionary/english/$word"
}
