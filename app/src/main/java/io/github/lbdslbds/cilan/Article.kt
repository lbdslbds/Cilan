package io.github.lbdslbds.cilan

import android.graphics.Typeface
import android.text.Html
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout

// Only feed a small set of attribute-free formatting tags to Android's text parser.
// In particular, hyperlinks, image URLs, styles and executable markup never reach a WebView.
object Article {
    private val hidden = Regex("""(?is)<(head|script|style|audio|video|iframe)\b[^>]*>.*?</\1\s*>|<!--.*?-->""")
    private val tag = Regex("""(?s)<(/?)([a-zA-Z][\w:-]*)\b([^>]*)>""")
    private val classes = Regex("""(?i)\bclass\s*=\s*["']([^"']+)["']""")
    private val hwd = Regex("""(?is)<h1\b[^>]*>(.*?)</h1>""")
    private val breaks = Regex("""(?:<br>){3,}""")
    private val simple = setOf("b","i","em","strong","sup","sub","u","small")
    private val blocks = setOf("div","li","p","section","h1","h2","h3","tr","br")

    fun markup(html: String, title: String): String {
        var body = hidden.replace(html, "")
        val heading = hwd.find(body)
        if (heading != null && tag.replace(heading.groupValues[1], "").trim().equals(title, true)) {
            body = body.removeRange(heading.range)
        }
        val stack = ArrayDeque<String>()
        val result = tag.replace(body) { match ->
            val (slash, name, attrs) = match.destructured
            val kind = name.lowercase()
            when {
                kind in simple -> "<$slash$kind>"
                kind in blocks -> "<br>"
                kind != "span" -> ""
                slash.isNotEmpty() -> stack.removeLastOrNull()?.let { if (it.isEmpty()) "" else "</$it>" }.orEmpty()
                attrs.endsWith('/') -> ""
                else -> {
                    val css = classes.find(attrs)?.groupValues?.get(1).orEmpty().split(' ')
                    val style = when {
                        css.any { it == "pos" || it == "sensenum" || it == "hwd" } -> "b"
                        css.any { it == "lbl" || it == "cit" || it == "quote" || it == "example" } -> "i"
                        css.contains("pron") -> "strong"
                        else -> ""
                    }
                    stack.addLast(style)
                    if (style.isEmpty()) "" else "<$style>"
                }
            }
        }
        return breaks.replace(result, "<br><br>")
    }

    fun display(entry: Entry, accent: Int): CharSequence {
        val parsed = android.text.SpannableStringBuilder(
            Html.fromHtml(markup(entry.html, entry.title), Html.FROM_HTML_MODE_COMPACT))
        for (span in parsed.getSpans(0, parsed.length, StyleSpan::class.java)) {
            if (span.style == Typeface.BOLD) parsed.setSpan(ForegroundColorSpan(accent),
                parsed.getSpanStart(span), parsed.getSpanEnd(span), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return parsed.trim()
    }
}

fun MainActivity.article(heading: LinearLayout, bodyPanel: LinearLayout, data: Entry) {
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
    val body = Article.display(data,ink.accent)
    bodyPanel.words("",17,top=if (wide) 0 else 16).apply {
        text = body.ifBlank { "词条中没有可显示的释义" }
        setLineSpacing(dp(3).toFloat(),1.19f)
        gravity = Gravity.START
    }
    bodyPanel.words(CREDIT,11,ink.sub,top=26)
}
