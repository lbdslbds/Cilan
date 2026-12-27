package io.github.lbdslbds.cilan

import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.*
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import java.time.LocalDate

fun fieldName(tag: String) = when (tag) {
    "学术" -> "学术论文"
    "生医" -> "生物医药"
    else -> "信息技术"
}

fun MainActivity.dictionaryView(root: LinearLayout) {
    val start = route.key
    val search = root.put(row())
    search.background = box(ink.card,19,ink.border)
    search.minimumHeight = dp(60)
    search.pad(13,6,7,6)
    search.put(icon("search",ink.subtle,22),25,40,right=8)
    val input = search.put(field(start,"输入英文或中文"),0,flex=1f).apply {
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        filters = arrayOf(InputFilter.LengthFilter(3000))
        contentDescription = "查词输入框"
        setOnEditorActionListener { _, action, event ->
            if (action == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP)) {
                openText(text.toString())
                true
            } else false
        }
    }
    val clear = search.tool("clear","清空输入",ink.hint,17,34) {
        input.setText("")
        input.requestFocus()
        window.insetsController?.show(WindowInsets.Type.ime())
    }
    clear.visibility = if (start.isEmpty()) View.GONE else View.VISIBLE
    search.tool("arrow","查询",ink.onButton,23,46) {
        if (input.text.isBlank()) {
            input.requestFocus()
            window.insetsController?.show(WindowInsets.Type.ime())
        } else openText(input.text.toString())
    }.background = box(ink.button,14)
    val hits = root.put(col(),top=16)
    val original = root.put(col(),top=16)
    hits.visibility = View.GONE
    if (start.isEmpty()) home(original) else details(original,start)
    var pending: Runnable? = null
    val id = generation
    input.changes { value ->
        clear.visibility = if (value.isEmpty()) View.GONE else View.VISIBLE
        pending?.let { main.removeCallbacks(it) }
        hits.removeAllViews()
        val show = value != start && (start.isNotEmpty() || value.isNotBlank())
        original.visibility = if (show) View.GONE else View.VISIBLE
        hits.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return@changes
        if (value.isBlank()) {
            hits.words("输入新词，或返回查看上一个词条。",14,ink.subtle)
            hits.put(pill("恢复「$start」","back") {
                input.setText(start)
                input.setSelection(start.length)
                hideInput()
            },top=12)
            return@changes
        }
        val key = normalize(value)
        if (!sentence(value)) hits.put(pill("查询「$value」","search",ink.card,ink.accent,50) { openText(value) })
        hits.put(pill("中英互译","translate",ink.mint,ink.accent,48) {
            setSource(value.trim())
            go(Page.TRANSLATE)
        },top=8)
        if (sentence(value)) return@changes
        pending = Runnable {
            if (generation != id) return@Runnable
            load({ it.suggest(key) }) { list ->
                if (input.text.toString() != value) return@load
                if (list.isEmpty()) {
                    hits.words("点「查询」检查拼写，或选择中英互译。",14,ink.subtle,top=16)
                } else {
                    val options = hits.put(panel(inset=12),top=12)
                    list.forEach { e -> options.listing(e.word,e.brief) { openText(e.key) } }
                }
            }
        }
        main.postDelayed(pending!!,140)
    }
}

private fun MainActivity.home(container: LinearLayout) {
    val today = LocalDate.now()
    val daily = listOf("serendipity","neuron","perspective","algorithm","insight","protein","evidence")
    val key = daily[(today.toEpochDay() % daily.size).toInt()]
    val first: LinearLayout
    val rest: LinearLayout
    if (roomy) {
        val split = container.put(row())
        split.gravity = Gravity.TOP
        first = split.put(col(),0,flex=1f)
        rest = split.put(col(),0,flex=1f,left=22)
    } else {
        first = container
        rest = container
    }
    val hero = first.put(col())
    hero.pad(20,17,20,18)
    hero.background = Tide(night,bigType || screen < 400 || (roomy && screen < 870))
    val small = hero.put(row())
    small.put(icon("sun",ink.accent,17),18,21,right=6)
    small.put(label("每日一词",13,ink.accent,true),WRAP_CONTENT)
    val featured = hero.put(col())
    featured.minimumHeight = dp(174)
    val sections = if (roomy) rest else first
    if (roomy) sections.words("专题词库",18,ink.text,true,2).apply { minimumHeight = dp(34) }
    else sections.section("专题词库")
    val tiles = sections.put(row(),top=if (roomy) 8 else 0)
    tiles.isBaselineAligned = false
    for ((i, tag) in listOf("学术","生医","技术").withIndex()) {
        val fill = listOf(ink.blue,ink.mint,ink.sand)[i]
        val shade = listOf(ink.indigo,ink.accent,ink.copper)[i]
        val tile = tiles.put(col(),0,flex=1f,left=if (i == 0) 0 else 9)
        tile.pad(if (screen < 365) 10 else 13,13)
        tile.background = box(fill,16)
        val mark = tile.put(row())
        mark.put(icon(tag,shade,25),26,27)
        mark.put(View(this),0,1,1f)
        mark.put(icon("next",shade,14),14,18)
        tile.words(fieldName(tag),if (screen < 350) 13 else 14,shade,true,12)
        tile.tap(fieldName(tag)) { go(Page.TOPIC,tag) }
    }
    val recent = rest.put(col())
    load({ d -> d.get(key) to library.list(false,4) }) { (entry, seen) ->
        if (entry != null) {
            val size = if (screen < 360 || bigType) 30 else 37
            val title = featured.words(entry.word,size,ink.text,top=10)
            title.typeface = Typeface.SERIF
            val pronunciation = if (accent == "US") entry.us else entry.uk
            val audio = featured.put(row())
            audio.put(label(pronunciation,15,ink.accent),WRAP_CONTENT)
            audio.tool("sound","朗读每日一词",ink.accent,20,42) { speak(entry.word) }
            featured.words(entry.brief,15,ink.text,true,2)
            featured.put(View(this).apply { setBackgroundColor(0x3071998D) },h=1,top=15)
            featured.words(entry.example,15,ink.text,top=13)
            featured.words(entry.translation,13,ink.subtle,top=5)
            hero.tap { go(Page.LOOKUP,entry.key) }
        }
        if (seen.isEmpty()) {
            recent.section("词汇探索")
            val area = recent.put(panel(inset=14))
            area.pad(16,3)
            listOf(Item("research","research","研究；调查"),Item("cell","cell","细胞；单元"),
                Item("database","database","数据库")).forEachIndexed { i,item ->
                if (i > 0) area.rule(0)
                area.listing(item.label,item.gloss) { openText(item.key) }
            }
        } else {
            recent.section("最近查询","查看全部") { go(Page.RECENT,root=true) }
            val area = recent.put(panel(inset=14))
            area.pad(16,3)
            seen.forEachIndexed { i,item ->
                if (i > 0) area.rule(0)
                area.listing(item.label,item.gloss) { openText(item.key) }
            }
        }
    }
}

fun MainActivity.topicView(root: LinearLayout, tag: String) {
    val all = topic(tag)
    val search = root.put(field("","在 " + all.size + " 个精选词条中搜索"))
    search.background = box(ink.card,16,ink.border)
    search.pad(14,14)
    search.isSingleLine = true
    val list = root.put(col(),top=10)
    fun draw(query: String, pos: Int) {
        list.removeAllViews()
        val items = all.filter { it.key.contains(normalize(query)) || it.gloss.contains(query.trim()) }
        if (items.isEmpty()) {
            list.words("精选词条中没有匹配项",15,ink.subtle,top=12)
            list.put(pill("查全部词库","search") { openText(query) },top=14)
        } else showPage(list,items.drop(pos).take(16),pos) { draw(query,it); offset = it }
    }
    draw("",offset)
    search.changes { offset = 0; draw(it,0) }
}

fun MainActivity.showPage(root: LinearLayout, data: List<Item>, at: Int, update: (Int) -> Unit) {
    val panel = root.put(panel(inset=16))
    panel.pad(16,4)
    data.take(15).forEachIndexed { i, item ->
        if (i != 0) panel.rule(0)
        panel.listing(item.label,item.gloss) { go(Page.LOOKUP,item.key) }
    }
    val arrows = root.put(row(),top=12)
    if (at > 0) arrows.put(pill("上一页","back") { update(at - 15); root.scrollToTop() },0,flex=1f)
    if (data.size > 15) arrows.put(pill("下一页","arrow") { update(at + 15); root.scrollToTop() },0,flex=1f,left=8)
}

private fun View.scrollToTop() {
    var v = parent
    while (v != null && v !is android.widget.ScrollView) v = v.parent
    (v as? android.widget.ScrollView)?.smoothScrollTo(0,0)
}
