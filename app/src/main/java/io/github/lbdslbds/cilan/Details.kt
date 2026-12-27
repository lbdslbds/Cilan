package io.github.lbdslbds.cilan

import android.app.AlertDialog
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup.LayoutParams.*
import android.widget.LinearLayout

fun MainActivity.details(root: LinearLayout, text: String) {
    val key = normalize(text)
    val loading = root.words("正在查词…",14,ink.subtle)
    load({ d ->
        val data = d.lookup(key)
        if (data.hits.size == 1 && !containsHan(key) && prefs.getBoolean("history",true))
            library.record(data.hits.first())
        data
    }) { match ->
        root.removeView(loading)
        if (match.fixes.isNotEmpty()) {
            val suggestions = root.put(panel(ink.sand,14))
            suggestions.words("可能想查 · 点按纠正",13,ink.copper,true)
            for (candidate in match.fixes) {
                val link = suggestions.put(row())
                link.minimumHeight = dp(44)
                link.put(label(candidate,18,ink.text,true),0,flex=1f)
                link.put(icon("arrow",ink.copper,19),24,22)
                link.tap("纠正为 $candidate") { feedback(link); openText(candidate) }
            }
            root.gap(12)
        }
        if (match.hits.isEmpty()) {
            val empty = root.put(panel())
            empty.words("本机词库未收录",19,ink.text,true)
            empty.words("可以检查拼写，或在翻译页查看整句译文。",14,ink.subtle,top=7)
            empty.put(pill("翻译这段文字","translate") { setSource(text); go(Page.TRANSLATE) },top=14)
            if (match.similar.isNotEmpty()) {
                root.section("相近的词条")
                match.similar.forEach { e -> root.listing(e.word,e.brief) { openText(e.key) } }
            }
            if (!containsHan(key)) links(root,key)
        } else if (containsHan(key)) {
            root.words("「$text」的英文表达",18,ink.text,true)
            val items = root.put(panel(inset=15),top=12)
            items.pad(16,4)
            for ((index,e) in match.hits.withIndex()) {
                if (index != 0) items.rule(0)
                items.listing(e.word,e.brief) { openText(e.key) }
            }
            val play = root.put(row(),top=12)
            play.put(pill("朗读中文","sound") { speak(text,"CN") },0,flex=1f)
            play.put(pill("中译英","translate") { setSource(text); go(Page.TRANSLATE) },0,flex=1f,left=10)
        } else {
            resultCard(root,match.hits.first())
        }
    }
}

private fun MainActivity.resultCard(root: LinearLayout, e: Entry) {
    val primary: LinearLayout
    val extras: LinearLayout
    if (roomy) {
        val both = root.put(row())
        both.gravity = android.view.Gravity.TOP
        primary = both.put(col(),0,flex=1.2f)
        extras = both.put(col(),0,flex=1f,left=20)
    } else { primary = root; extras = root }
    val card = primary.put(panel())
    val tools = card.put(row())
    tools.put(label(e.category,13,ink.accent,true),0,flex=1f)
    tools.tool("copy","复制单词",ink.subtle,20,42) { copy(e.word) }
    val slot = tools.put(row(),WRAP_CONTENT)
    fun star(saved: Boolean) {
        slot.removeAllViews()
        slot.tool(if (saved) "saved" else "save",if (saved) "移出生词本" else "加入生词本",ink.accent,24,44) {
            feedback(slot)
            io.execute { library.mark(e,!saved) }
            star(!saved)
            toast(if (saved) "已移出生词本" else "已加入生词本")
        }
    }
    load({ library.saved(e.key) }) { star(it) }
    card.words(e.word,when {e.word.length > 23 -> 25; e.word.length > 14 -> 29; else -> 36 }).apply {
        typeface = Typeface.SERIF
        setTextIsSelectable(true)
    }
    for ((region,ipa) in listOf("UK" to e.uk, "US" to e.us)) {
        val selected = accent == region
        val bar = card.put(row(),top=8)
        val locale = if (region == "UK") "英式" else "美式"
        bar.background = box(if (selected) ink.mint else ink.paper,14)
        bar.minimumHeight = dp(48)
        bar.pad(12,8)
        bar.put(label(locale,13,ink.accent,true),WRAP_CONTENT)
        bar.put(label(ipa.ifBlank { "暂无音标" },if (ipa.isBlank()) 13 else 16,
            if (ipa.isBlank()) ink.hint else ink.text),0,flex=1f,left=12,right=6)
        bar.put(icon("sound",ink.accent,21),24,24)
        bar.tap("朗读" + locale + "发音 " + ipa) { speak(e.word,region) }
    }
    card.gap(8)
    if (e.gloss.isNotBlank()) {
        card.words(if (e.field == "通用") "常用释义" else e.category + "释义",13,ink.accent,true,12)
        card.words(e.gloss,19,ink.text,true,6).setTextIsSelectable(true)
    }
    val body = e.meaning.lines().filter { it.isNotBlank() }.map {
        it.replace("[医]", "医学 · ").replace("[计]", "计算机 · ").replace("[化]", "化学 · ")
    }.distinct().joinToString("\n")
    if (body.isNotBlank() && body != e.gloss) {
        card.words("词典释义",13,ink.accent,true,14)
        card.words(body,16,ink.text,top=6).apply {
            setTextIsSelectable(true)
            setLineSpacing(dp(4).toFloat(),1.1f)
        }
    }
    if (e.example.isNotBlank()) {
        val example = extras.put(panel(ink.mint),top=if (roomy) 0 else 12)
        val bar = example.put(row())
        bar.put(label("例句",14,ink.accent,true),0,flex=1f)
        bar.tool("sound","朗读例句",ink.accent,20,42) { speak(e.example) }
        example.words(e.example,17).setTextIsSelectable(true)
        example.words(e.translation,14,ink.subtle,top=7)
    }
    val plural = if (e.meaning.startsWith("n.") && !e.meaning.contains("\nv")) "复数" else "复数或第三人称"
    val codes = mapOf("0" to "原形","s" to plural,"i" to "现在分词","p" to "过去式",
        "d" to "过去分词","3" to "第三人称","r" to "比较级","t" to "最高级")
    val inflections = e.forms.split('/').mapNotNull { pair ->
        val code = pair.substringBefore(':')
        val term = pair.substringAfter(':',"")
        if (code !in codes || term.isBlank() || term == e.key) null else term to codes[code]
    }.distinctBy { it.first }
    if (inflections.isNotEmpty()) {
        val forms = extras.put(panel(),top=12)
        forms.words("词形变化",14,ink.accent,true)
        forms.words(inflections.joinToString("\n") { (term,name) -> "$name   $term" },15,ink.text,top=9).apply {
            setLineSpacing(dp(3).toFloat(),1.1f)
            setTextIsSelectable(true)
        }
    }
    links(extras,e.key)
    extras.put(pill("带入翻译","translate",ink.card) { setSource(e.word); go(Page.TRANSLATE) },top=12)
}

private fun MainActivity.links(root: LinearLayout, key: String) {
    root.section("查阅原词典")
    val row = root.put(if (bigType) col() else row())
    for ((i,name) in listOf("牛津词典","柯林斯词典").withIndex()) {
        val btn = pill(name,"exit",ink.card,ink.accent,49) { browse(sourceUrl(key,i == 0)) }
        if (bigType) row.put(btn,top=i*8) else row.put(btn,0,flex=1f,left=i*10)
    }
    root.words("将在浏览器中打开官方词条",12,ink.subtle,top=10)
}

fun MainActivity.libraryView(root: LinearLayout, stars: Boolean) {
    val bar = root.put(row())
    bar.put(label(if (stars) "收藏的词条保存在本机" else "本机仅保留最近 100 个词条",13,ink.subtle),0,flex=1f)
    val body = root.put(col(),top=12)
    fun display(index: Int) {
        offset = index
        load({ library.list(stars,16,index) }) { list ->
            body.removeAllViews()
            if (list.isEmpty()) {
                if (index > 0) { display(0); return@load }
                val empty = body.put(panel())
                empty.put(icon(if (stars) "save" else "recent",ink.accent,30),40,44)
                empty.words(if (stars) "还没有生词" else "暂时没有查询记录",19,ink.text,true,10)
                empty.words(if (stars) "点击词条右上角的书签，就能在这里复习。" else "查过的英文词条会显示在这里，可在设置中关闭。",14,ink.subtle,top=8)
                empty.put(pill("去查词","search") { go(Page.HOME,root=true) },top=19)
            } else showPage(body,list,index,::display)
        }
    }
    if (!stars) bar.put(pill("清空","",ink.card) {
        AlertDialog.Builder(this).setTitle("清空历史记录？").setMessage("生词本会保留。")
            .setNegativeButton("取消",null).setPositiveButton("清空") { _,_ ->
                io.execute { library.clearRecent() }
                display(0)
            }.show()
    },WRAP_CONTENT)
    display(offset)
}
