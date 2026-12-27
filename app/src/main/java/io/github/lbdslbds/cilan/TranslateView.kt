package io.github.lbdslbds.cilan

import android.app.AlertDialog
import android.content.Intent
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.*
import android.widget.LinearLayout

fun MainActivity.translateView(root: LinearLayout) {
    val modes = root.put(row())
    modes.pad(4)
    modes.background = box(ink.card,16)
    for ((i, mode) in listOf("联网翻译","本机翻译").withIndex()) {
        val active = (i == 1) == offline
        modes.put(pill(mode,"", if (active) ink.mint else ink.card,if (active) ink.accent else ink.subtle) {
            if (!active) {
                result = ""
                offline = !offline
                prefs.edit().putBoolean("offline",offline).apply()
                render()
            }
        }.apply { isSelected = active },0,flex=1f)
    }
    val switch = root.put(row(),top=10)
    val from = switch.put(label("",16,ink.text,true),0,flex=1f)
    from.gravity = Gravity.CENTER
    switch.tool("swap","交换翻译方向",ink.accent,21,48) {
        if (result.isNotEmpty()) {
            draft = result.take(3000)
            result = ""
        }
        fromChinese = !fromChinese
        manual = true
        render()
    }.background = box(ink.mint,20)
    val to = switch.put(label("",16,ink.text,true),0,flex=1f)
    to.gravity = Gravity.CENTER
    fun directions() {
        from.text = (if (fromChinese) "中文" else "英语") + if (manual) "" else " · 自动"
        to.text = if (fromChinese) "英语" else "中文"
    }
    directions()
    from.tap { manual = !manual; if (!manual) fromChinese = detectChinese(draft); result = ""; render() }

    val inputArea: LinearLayout
    val outputArea: LinearLayout
    if (roomy) {
        val split = root.put(row(),top=12)
        split.gravity = Gravity.TOP
        inputArea = split.put(col(),0,flex=1f)
        outputArea = split.put(col(),0,flex=1f,left=16)
    } else { inputArea = root; outputArea = root }
    val source = inputArea.put(panel(inset=16),top=12)
    val edit = source.put(field(draft,"输入或粘贴要翻译的文字")).apply {
        minLines = 4
        maxLines = 8
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        filters = arrayOf(InputFilter.LengthFilter(3000))
        gravity = Gravity.TOP or Gravity.START
        contentDescription = "翻译原文"
        setLineSpacing(dp(4).toFloat(),1.05f)
        setOnTouchListener { v, event ->
            if (v.canScrollVertically(-1) || v.canScrollVertically(1))
                v.parent.requestDisallowInterceptTouchEvent(event.actionMasked != android.view.MotionEvent.ACTION_UP)
            false
        }
    }
    source.rule(8)
    val bar = source.put(row(),top=3)
    bar.tool("sound","朗读原文") {
        if (draft.isBlank()) toast("请先输入原文") else speak(draft,if (fromChinese) "CN" else accent)
    }
    bar.tool("copy","复制原文",ink.subtle,19) { if (draft.isNotBlank()) copy(draft) }
    val count = bar.put(label(draft.length.toString()+" / 3000",12,ink.hint),0,flex=1f)
    count.gravity = Gravity.END or Gravity.CENTER_VERTICAL
    bar.tool("clear","清空原文",ink.hint,20) { manual = false; edit.setText(""); edit.requestFocus() }

    val command = inputArea.put(col(),top=12)
    val info = inputArea.words(if (offline) "由手机系统处理，需已安装的中英翻译服务。" else
        "由 MyMemory 提供翻译。请勿提交保密内容。",12,ink.subtle,top=9)
    if (!offline) info.tap("了解联网翻译隐私条款") { browse("https://mymemory.translated.net/terms-and-conditions") }
    val output = outputArea.put(col(),top=12)
    fun translated() {
        output.removeAllViews()
        if (result.isEmpty()) return
        val card = output.put(panel(ink.mint,16))
        val tools = card.put(row())
        tools.put(label("译文",15,ink.accent,true),0,flex=1f)
        tools.tool("copy","复制译文",ink.accent,20) { copy(result) }
        tools.tool("sound","朗读译文") { speak(result,if (fromChinese) accent else "CN") }
        card.words(result,18,ink.text,top=4).apply {
            setTextIsSelectable(true)
            setLineSpacing(dp(5).toFloat(),1.06f)
        }
        val audio = output.put(row(),top=10)
        for ((region,title) in listOf("UK" to "英式","US" to "美式")) {
            audio.put(pill(title+"朗读","sound",ink.card) {
                speak(if (fromChinese) result else draft,region)
            },0,flex=1f,left=if (region == "US") 8 else 0)
        }
        val english = if (fromChinese) result else draft
        val tokens = Regex("[A-Za-z]{3,}(?:[-'][A-Za-z]+)*").findAll(english)
            .map { it.value.lowercase() }.distinct().take(24).toList()
        if (tokens.isEmpty()) return
        val savedResult = result
        load({ d -> tokens.mapNotNull { d.get(it) }.sortedByDescending {
            if (it.gloss.isNotEmpty()) 1000000 else it.rank.coerceAtMost(40000)
        }.take(5) }) { list ->
            if (result == savedResult && list.isNotEmpty()) {
                output.section("句中查词")
                val words = output.put(panel(inset=14))
                words.pad(16,3)
                list.forEach { e -> words.listing(e.word,e.brief) { go(Page.LOOKUP,e.key) } }
            }
        }
    }
    fun busy(value: Boolean) {
        command.visibility = if (value) View.GONE else View.VISIBLE
        if (value) {
            output.removeAllViews()
            output.put(pill("正在翻译 · 取消","clear") {
                translations.cancel()
                cancelBusy?.invoke()
                cancelBusy = null
            })
        }
    }
    fun runTranslation() {
        hideInput()
        result = ""
        busy(true)
        cancelBusy = { busy(false); output.removeAllViews() }
        translations.translate(draft.trim(),fromChinese,offline) { value, error ->
            busy(false)
            cancelBusy = null
            result = value.orEmpty()
            translated()
            if (error != null) {
                val fallback = output.put(panel(ink.sand))
                fallback.words(error,15,ink.copper)
                fallback.put(pill("用其他应用翻译","exit",ink.card,ink.copper) {
                    val target = Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT,draft)
                    try {
                        startActivity(target)
                    } catch (_: android.content.ActivityNotFoundException) {
                        AlertDialog.Builder(this).setTitle("未找到其他翻译应用")
                            .setMessage("可以复制原文后打开微软必应翻译。网页不会自动收到原文，你可以选择是否粘贴。")
                            .setNegativeButton("取消",null)
                            .setPositiveButton("复制并打开") { _,_ ->
                                copy(draft)
                                browse("https://www.bing.com/translator")
                            }.show()
                    }
                },top=12)
            }
        }
    }
    command.put(pill("翻译","translate",ink.button,ink.onButton,53) {
        if (draft.isBlank()) { toast("请先输入需要翻译的文字"); return@pill }
        if (!offline && !prefs.getBoolean("onlineConsent",false)) {
            AlertDialog.Builder(this).setTitle("使用 MyMemory 联网翻译？")
                .setMessage("点击翻译后，原文会发往第三方 MyMemory，其服务可能保留请求内容。请勿提交个人隐私、未发表论文或保密资料。仅在本次或之后手动点击翻译时发送，可在设置中撤回。")
                .setNegativeButton("取消",null)
                .setNeutralButton("服务条款") { _,_ -> browse("https://mymemory.translated.net/terms-and-conditions") }
                .setPositiveButton("同意并翻译") { _,_ ->
                    prefs.edit().putBoolean("onlineConsent",true).apply()
                    runTranslation()
                }.show()
        } else runTranslation()
    }.apply { contentDescription = "开始翻译" })
    edit.changes {
        translations.cancel()
        cancelBusy = null
        busy(false)
        draft = it
        result = ""
        output.removeAllViews()
        if (draft.isBlank()) manual = false
        if (!manual) fromChinese = detectChinese(draft)
        directions()
        count.text = it.length.toString() + " / 3000"
    }
    translated()
}
