package io.github.lbdslbds.cilan

import android.graphics.Typeface
import android.text.Html
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.text.SpannedString
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import java.util.regex.Pattern

// Immutable text can be shared by TextView and the rotation state without retaining the HTML.
data class DisplayEntry(val title: String, val id: String, val body: SpannedString, val sounds: List<Sound>)

private class Accent : CharacterStyle() {
    override fun updateDrawState(tp: TextPaint) { tp.color = tp.linkColor }
}

// Only feed a small set of attribute-free formatting tags to Android's text parser.
// In particular, hyperlinks, image URLs, styles and executable markup never reach a WebView.
object Article {
    private val token = Pattern.compile(
        """(?is)<(head|script|style|audio|video|iframe)\b[^>]*>.*?</\1\s*>|<!--.*?-->|<(/?)([a-z][\w:-]*)\b([^>]*)>""")
    private val classes = Regex("""(?i)\bclass\s*=\s*["']([^"']+)["']""")
    private val hwd = Regex("""(?is)<h1\b[^>]*>(.*?)</h1>""")
    private val simple = setOf("b","i","em","strong","sup","sub","u","small")
    private val blocks = setOf("div","li","p","section","h1","h2","h3","tr","br")

    private fun style(attrs: String): String {
        val css = classes.find(attrs)?.groupValues?.get(1) ?: return ""
        for (name in css.splitToSequence(' ')) when (name) {
            "pos", "sensenum", "hwd" -> return "b"
            "lbl", "cit", "quote", "example" -> return "i"
            "pron" -> return "strong"
        }
        return ""
    }

    // Walk the original input once, copying text and allowlisted tags directly to one buffer.
    fun markup(html: String, title: String): String {
        val duplicate = hwd.find(html)?.takeIf {
            token.matcher(it.groupValues[1]).replaceAll("").trim().equals(title,true)
        }?.range
        val tag = token.matcher(html)
        val stack = ArrayDeque<String>()
        val out = StringBuilder(minOf(html.length,16 * 1024))
        var copied = 0
        var breaks = 0
        while (tag.find()) {
            if (tag.start() < copied) continue
            if (tag.start() > copied) {
                out.append(html,copied,tag.start())
                breaks = 0
            }
            if (duplicate != null && tag.start() == duplicate.first) {
                copied = duplicate.last + 1
                continue
            }
            copied = tag.end()
            val kind = tag.group(3)?.lowercase() ?: continue
            val closing = tag.start(2) != tag.end(2)
            val format = when {
                kind in blocks -> {
                    if (out.isNotEmpty() && breaks < 2) { out.append("<br>"); breaks++ }
                    continue
                }
                kind in simple -> kind
                kind != "span" -> continue
                closing -> stack.removeLastOrNull().orEmpty()
                html[tag.end() - 2] == '/' -> continue
                else -> style(tag.group(4).orEmpty()).also(stack::addLast)
            }
            if (format.isNotEmpty()) {
                out.append(if (closing) "</" else "<").append(format).append('>')
                breaks = 0
            }
        }
        out.append(html,copied,html.length)
        return out.toString()
    }

    // Prepared off the UI thread. No Activity, Context or theme color is kept in the result.
    fun prepare(entry: Entry): DisplayEntry {
        val text = Html.fromHtml(markup(entry.html,entry.title),Html.FROM_HTML_MODE_COMPACT)
        val parsed = text as? SpannableStringBuilder ?: SpannableStringBuilder(text)
        val end = parsed.indexOfLast { !it.isWhitespace() } + 1
        if (end < parsed.length) parsed.delete(end,parsed.length)
        val start = parsed.indexOfFirst { !it.isWhitespace() }
        if (start > 0) parsed.delete(0,start)
        for (span in parsed.getSpans(0, parsed.length, StyleSpan::class.java)) {
            if (span.style == Typeface.BOLD) parsed.setSpan(Accent(),
                parsed.getSpanStart(span), parsed.getSpanEnd(span), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return DisplayEntry(entry.title,entry.id,SpannedString(parsed),entry.sounds)
    }
}

fun MainActivity.article(heading: LinearLayout, bodyPanel: LinearLayout, data: DisplayEntry) {
    val panel = heading.put(col(), top=22)
    panel.words(data.title,34,ink.text,true).apply { typeface = Typeface.SERIF }
    val sounds = panel.put(col(),top=12)
    fun showAudio(list: List<Sound>) {
        sounds.removeAllViews()
        if (list.isEmpty()) {
            sounds.words("此词条暂无可用的 Collins 录音",13,ink.sub)
            return
        }
        val perLine = if (resources.configuration.fontScale > 1.5f) 1 else 2
        list.chunked(perLine).forEachIndexed { index, group ->
            val controls = sounds.put(row(),top=if (index > 0) 8 else 0)
            group.forEach { source ->
                controls.put(button(source.accent,"play") { play(source) },WRAP_CONTENT,right=6)
            }
        }
    }
    if (data.sounds.isNotEmpty()) showAudio(data.sounds)
    else if (data.id.isNotBlank()) {
        sounds.put(button("词典发音","play") {
            retrieveAudio(data.id) { list ->
                showAudio(list)
                if (list.size == 1) play(list.single())
            }
        },WRAP_CONTENT)
    }
    if (!wide) bodyPanel.put(android.view.View(this).apply { setBackgroundColor(ink.field) },h=1,top=18)
    bodyPanel.words("",17,top=if (wide) 0 else 16).apply {
        setLinkTextColor(ink.accent)
        text = if (data.body.isEmpty()) "词条中没有可显示的释义" else data.body
        setLineSpacing(dp(3).toFloat(),1.19f)
        gravity = Gravity.START
    }
    bodyPanel.words(CREDIT,11,ink.sub,top=26)
}
