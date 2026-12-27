package io.github.lbdslbds.cilan

import org.junit.Assert.*
import org.junit.Test

class CollinsTest {
    private fun expectIssue(block: () -> Unit) = assertThrows(Notice::class.java) { block() }

    @Test fun authorizedCatalog() {
        val adapter = Collins { path, _ ->
            assertEquals("", path)
            """[{"dictionaryCode":"english","dictionaryName":"English"},
                {"dictionaryCode":"english"},{"dictCode":"en-zh"},{"code":"../path"}]"""
        }
        assertEquals(listOf(Book("english","English"),Book("en-zh","en-zh")),adapter.books("unit"))
        assertEquals("en",Collins { _,_ -> """{"dictionaries":[{"dictCode":"en"}]}""" }
            .books("unit").single().code)
    }

    @Test fun onlyWordsOrShortPhrases() {
        listOf("你好", "we'll", "two-way", "l’été", "go on", "C++", "e.g.", "DNA").forEach { assertTrue(it,validWord(it)) }
        listOf("", "  ", ".", "hi!", "a/b", "a\nb", "a b c d e f", "z".repeat(97)).forEach {
            assertFalse(it,validWord(it))
            expectIssue { Collins { _,_ -> error("No call expected") }.lookup("x","english",it) }
        }
        assertFalse(validKey("key\r\nheader"))
        assertFalse(validKey("secret key"))
    }

    @Test fun encodedLookupDoesNotSendSuggestionsOrPutSecretsInUrls() {
        var calls = 0
        val client = Collins { path, key ->
            calls++
            assertEquals("unit", key)
            assertEquals("/english/search/first?q=it%27s%20a%20test&format=html",path)
            """{"entryLabel":"fixture","entryContent":"<div><b>test</b></div>","entryId":"word_1"}"""
        }
        val result = client.lookup("unit","english","it's a test")
        assertEquals("fixture",result.title)
        assertEquals("word_1",result.id)
        assertEquals(1,calls)
        assertTrue(result.sounds.isEmpty())
    }

    @Test fun malformedOrBlockedContent() {
        for (value in listOf("[]","{}","{incomplete","<html>challenge page</html>","")) {
            val api = Collins { _,_ -> value }
            expectIssue { api.books("x") }
            expectIssue { api.lookup("x","english","term") }
        }
        checkResponse(200,"application/json",true)
        listOf(204,302,400,401,403,404,429,500,503).forEach { status ->
            expectIssue { checkResponse(status,"application/json",false) }
        }
        assertTrue(expectIssue { checkResponse(200,"text/html",false) }.detail.contains("网页"))
        assertTrue(expectIssue { checkResponse(429,"application/json",false) }.detail.contains("限制"))
    }

    @Test fun safelyExtractBothAccents() {
        val base = "https://api.collinsdictionary.com/media/sounds/"
        val client = Collins { _,_ ->
            """{"entryContent":"<audio><source src='$base/en_gb/a.mp3'/><source src='$base/en_us/a.mp3'/></audio>"}"""
        }
        val result = client.lookup("unit","english","sample")
        assertEquals(listOf("英音","美音"),result.sounds.map { it.accent })
        assertNull(sound("http://api.collinsdictionary.com/media/sounds/a.mp3"))
        assertNull(sound("https://api.collinsdictionary.com.invalid/a.mp3"))
        assertNull(sound("https://api.collinsdictionary.com@invalid.test/a.mp3"))
        assertNull(sound("https://api.collinsdictionary.com/audio.html"))
    }

    @Test fun pronunciationOnlyOnRequest() {
        val client = Collins { path,_ ->
            assertEquals("/english/entries/fixture_1/pronunciations",path)
            """[{"lang":"uk","pronunciationUrl":"https://api.collinsdictionary.com/media/sounds/test.mp3"}]"""
        }
        assertEquals("英音",client.sounds("unit","english","fixture_1").single().accent)
    }

    @Test fun retainsIpaAndTextOnlyFormatting() {
        val cleaned = Article.markup("""<div><h1>test</h1><span class="pron">tɛst</span>
            <span class="pos">noun</span><a href='bad'>word</a><script>bad</script>
            <img src="bad"><audio src="bad">bad</audio><span class="example">example</span></div>""", "test")
        assertTrue(cleaned.contains("<strong>tɛst</strong>"))
        assertTrue(cleaned.contains("<b>noun</b>"))
        assertTrue(cleaned.contains("<i>example</i>"))
        assertTrue(cleaned.contains("word"))
        assertFalse(cleaned.contains("bad"))
        assertFalse(cleaned.contains("test"))
    }

    @Test fun longEntryKeepsTheLastSenseButDropsPublisherMarkup() {
        val source = buildString {
            append("<h1><b>test</b></h1>")
            repeat(48) { i ->
                append("<div class='sense'><span class='entry pos'>noun</span>")
                append("<span><span class='example'>example-$i</span></span></div>")
                append("<audio><source src='unused.mp3'/></audio><!-- omitted -->")
            }
            append("tail")
        }
        val rendered = Article.markup(source,"test")
        assertTrue(rendered.startsWith("<b>noun</b>"))
        assertTrue(rendered.contains("<i>example-47</i>"))
        assertTrue(rendered.endsWith("tail"))
        assertFalse(rendered.contains("unused"))
        assertFalse(rendered.contains("omitted"))
        assertTrue(rendered.length < source.length / 2)
    }
}
