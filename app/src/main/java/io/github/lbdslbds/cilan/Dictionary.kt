package io.github.lbdslbds.cilan

import java.io.InputStream
import java.nio.ByteBuffer
import java.text.Normalizer
import java.util.zip.InflaterInputStream
import kotlin.math.abs
import kotlin.math.min

private val spaces = Regex("\\s+")
private val simpleWord = Regex("[a-z]{2,28}")
fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC)
    .trim().replace('’', '\'').lowercase().replace(spaces, " ")
fun containsHan(text: String) = text.any { it in '\u3400'..'\u9fff' }

data class Entry(
    val key: String, val word: String, val meaning: String, val uk: String, val us: String,
    val field: String, val gloss: String, val example: String, val translation: String,
    val forms: String, val rank: Int
) {
    val brief get() = gloss.ifBlank { meaning.substringBefore('\n') }
    val category get() = when (field) {
        "学术" -> "学术论文"
        "生医" -> "生物医药"
        "技术" -> "信息技术"
        else -> "通用英语"
    }
    companion object {
        fun parse(row: String): Entry {
            val s = row.split('\t')
            return Entry(s[0], s[1], s[2].replace("\\n", "\n"), s[3], s[4], s[5], s[6],
                s[7], s[8], s[9], s[10].toInt())
        }
    }
}

data class Lookup(val hits: List<Entry>, val fixes: List<String> = emptyList(),
                  val similar: List<Entry> = emptyList())

/** Binary search reads 112-byte directory records, then inflates a single 64-row block.
 * Only the most recent page is retained. Use from the serial dictionary worker. */
class Pages(private val read: (Long, ByteArray) -> Unit) {
    private val dir = ByteArray(112)
    private val meta = ByteBuffer.wrap(dir)
    private val count: Int
    private var cached = -1
    private var lines = emptyList<String>()
    init {
        read(0, dir)
        require(meta.getInt(0) == 0x434c5831)
        count = meta.getInt(4)
    }

    private fun record(i: Int) = read(12L + 112L * i, dir)
    private fun pageFor(key: String): Int {
        var a = 0
        var b = count
        while (a + 1 < b) {
            val at = (a + b) ushr 1
            record(at)
            val start = String(dir, 0, dir.indexOf(0), Charsets.UTF_8)
            if (start <= key) a = at else b = at
        }
        return a
    }

    private fun page(i: Int): List<String> {
        if (i != cached) {
            record(i)
            val size = meta.getInt(108)
            require(size in 1..262144)
            val compressed = ByteArray(size)
            read(meta.getInt(104).toLong(), compressed)
            lines = InflaterInputStream(compressed.inputStream()).bufferedReader().use { it.readLines() }
            cached = i
        }
        return lines
    }

    fun exact(key: String): String? {
        val prefix = key + "\t"
        return page(pageFor(key)).firstOrNull { it.startsWith(prefix) }
    }

    fun prefix(key: String, limit: Int): List<String> {
        val result = ArrayList<String>()
        for (idx in pageFor(key) until count) {
            for (row in page(idx)) {
                if (row.startsWith(key)) {
                    result.add(row)
                    if (result.size >= limit) return result
                } else if (row > key) return result
            }
        }
        return result
    }
}

class Dictionary(private val english: Pages, private val chinese: Pages,
                 private val spelling: () -> InputStream) {
    fun get(key: String) = english.exact(key)?.let { Entry.parse(it) }

    fun suggest(key: String): List<Entry> {
        if (key.isBlank() || key.length > 96) return emptyList()
        if (containsHan(key)) return chinese.prefix(key, 6).flatMap {
            it.substringAfter('\t').split('|').take(if (it.startsWith("$key\t")) 5 else 1)
        }.distinct().take(6).mapNotNull(::get)
        return english.prefix(key, 64).map { Entry.parse(it) }
            .sortedWith(compareBy<Entry> { it.key != key }.thenBy { it.rank }.thenBy { it.key.length }).take(6)
    }

    fun lookup(key: String): Lookup {
        if (key.isBlank() || key.length > 96) return Lookup(emptyList())
        if (containsHan(key)) {
            val hits = chinese.exact(key)?.substringAfter('\t')?.split('|')?.mapNotNull(::get).orEmpty()
            return Lookup(hits, similar = if (hits.isEmpty()) suggest(key) else emptyList())
        }
        val hit = get(key)
        val fixes = if ((hit == null || hit.rank >= 30000) && simpleWord.matches(key))
            spelling().buffered(16384).use { corrections(key, it, hit != null) } else emptyList()
        return Lookup(listOfNotNull(hit), fixes, if (hit == null) suggest(key) else emptyList())
    }
}

// Bounded optimal string alignment. Three reused rows handle adjacent transpositions.
// The lexicon stream is ordered by frequency, so equal costs preserve useful suggestions.
internal fun corrections(key: String, src: InputStream, strict: Boolean): List<String> {
    val shortcuts = mapOf("teh" to "the", "helo" to "hello", "appel" to "apple",
        "aple" to "apple", "hellp" to "hello", "computor" to "computer", "recieve" to "receive",
        "protien" to "protein", "adress" to "address", "speling" to "spelling")
    val limit = if (strict || key.length < 5) 1 else 2
    val target = key.toByteArray()
    val n = target.size
    var older = IntArray(n + 1)
    var last = IntArray(n + 1)
    var next = IntArray(n + 1)
    val word = ByteArray(32)
    val best = mutableListOf<Pair<Int, String>>()
    shortcuts[key]?.let { best.add(0 to it) }
    while (true) {
        val len = src.read()
        if (len < 0) break
        require(len in 2..28)
        var offset = 0
        while (offset < len) {
            val read = src.read(word, offset, len - offset)
            require(read > 0)
            offset += read
        }
        if (abs(len - n) > limit || (word[0] != target[0] && word[len-1] != target[n-1])) continue
        for (j in 0..n) last[j] = j
        var viable = true
        for (i in 1..len) {
            var low = i
            next[0] = i
            for (j in 1..n) {
                var d = min(min(last[j], next[j - 1]) + 1,
                    last[j - 1] + if (word[i - 1] == target[j - 1]) 0 else 1)
                if (i > 1 && j > 1 && word[i - 1] == target[j - 2] && word[i - 2] == target[j - 1])
                    d = min(d, older[j - 2] + 1)
                next[j] = d
                low = min(low, d)
            }
            if (low > limit) { viable = false; break }
            val swap = older
            older = last
            last = next
            next = swap
        }
        if (!viable || last[n] !in 1..limit) continue
        val cost = 4 * last[n] + (if (word[0] == target[0]) 0 else 2) +
            (if (n > 2 && word[1] == target[1]) 0 else 1)
        if (best.size == 3 && cost >= best.last().first) continue
        val candidate = String(word, 0, len, Charsets.US_ASCII)
        if (best.none { it.second == candidate }) {
            best.add(cost to candidate)
            best.sortBy { it.first }
            if (best.size > 3) best.removeAt(3)
        }
    }
    return best.map { it.second }.take(if (strict) 1 else 3)
}
