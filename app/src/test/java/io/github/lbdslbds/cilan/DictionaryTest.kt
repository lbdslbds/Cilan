package io.github.lbdslbds.cilan

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class DictionaryTest {
    private val root = File("build/dictionary")
    private fun using(block: (Dictionary) -> Unit) {
        fun pages(f: RandomAccessFile) = Pages { pos, bytes -> f.seek(pos); f.readFully(bytes) }
        RandomAccessFile(File(root, "words.clx"), "r").use { en ->
            RandomAccessFile(File(root, "han.clx"), "r").use { zh ->
                block(Dictionary(pages(en), pages(zh)) { File(root, "spell.clx").inputStream() })
            }
        }
    }

    @Test fun lookupBothDirections() = using { d ->
        val e = d.get(normalize("  ＡＰＰＬＥ  "))!!
        assertTrue(e.meaning.contains("苹果"))
        assertTrue(e.uk.startsWith("/") && e.us.startsWith("/"))
        assertEquals("apple", d.lookup("苹果").hits.first().key)
        assertEquals("technology", d.get("technology")!!.key)
        assertEquals("machine learning", d.lookup("机器学习").hits.first().key)
        assertEquals("生医", d.get("protein")!!.field)
        assertEquals("学术", d.get("confidence interval")!!.field)
        assertEquals("技术", d.get("algorithm")!!.field)
        assertEquals("protein", d.lookup("蛋白质").hits.first().key)
        assertTrue(d.suggest("algori").any { it.key == "algorithm" })
        assertEquals("research", d.get("research")!!.key)
        assertTrue(d.lookup("a".repeat(2000)).hits.isEmpty())
        assertTrue(d.lookup(" ").hits.isEmpty())
    }

    @Test fun typoAndAmbiguousWords() = using { d ->
        for ((bad, good) in listOf("helo" to "hello", "protien" to "protein",
            "teh" to "the", "recieve" to "receive", "applle" to "apple", "langauge" to "language",
            "algoritm" to "algorithm", "computre" to "computer", "dictionry" to "dictionary",
            "hello" to null)) {
            assertEquals(bad, good, d.lookup(bad).fixes.firstOrNull())
        }
        assertTrue(d.lookup("teh").hits.isNotEmpty())
    }

    @Test fun segmentationAndQueryEncoding() {
        val text = "你好🌊".repeat(101) + "\n" + "x".repeat(1200)
        val parts = segments(text)
        assertEquals(2, parts.size)
        assertTrue(parts.flatten().all { it.toByteArray().size <= 500 })
        assertEquals(text, parts.joinToString("\n") { it.joinToString("") })
        assertTrue(translationUrl("你好& ?", true).endsWith("q=%E4%BD%A0%E5%A5%BD%26%20%3F&langpair=zh-CN%7Cen"))
        assertTrue(translationUrl("hello", false).endsWith("en%7Czh-CN"))
        assertTrue(detectChinese("我在学 Python"))
        assertFalse(detectChinese("What is a neuron?"))
        assertTrue(sourceUrl("machine learning", false).endsWith("/machine-learning"))
    }

    @Test fun translationResponseContract() {
        // Response fields captured for two public sample sentences. No live quota needed.
        val en = """{"responseData":{"translatedText":"哪趟火车去机场？","match":0.85},"quotaFinished":false,"responseStatus":200}"""
        val zh = """{"responseData":{"translatedText":"I love reading.","match":0.85},"quotaFinished":false,"responseStatus":200}"""
        assertEquals("哪趟火车去机场？", parseTranslation(en))
        assertEquals("I love reading.", parseTranslation(zh))
        assertThrows(Limit::class.java) { parseTranslation("""{"responseStatus":429,"quotaFinished":true}""") }
        assertThrows(java.io.IOException::class.java) {
            parseTranslation("""{"responseStatus":200,"responseData":{"translatedText":null}}""")
        }
    }
}
