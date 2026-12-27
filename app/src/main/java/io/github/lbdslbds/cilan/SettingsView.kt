package io.github.lbdslbds.cilan

import android.app.AlertDialog
import android.app.UiModeManager
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import org.json.JSONObject

fun MainActivity.settingsView(root: LinearLayout) {
    val options = root.put(panel())
    options.words("朗读偏好",14,ink.accent,true)
    fun choose(label: String, entries: List<String>, active: Int, change: (Int) -> Unit) {
        options.listing(label,entries[active]) {
            AlertDialog.Builder(this).setTitle(label).setSingleChoiceItems(entries.toTypedArray(),active) { box,index ->
                box.dismiss()
                change(index)
                render()
            }.setNegativeButton("取消",null).show()
        }
    }
    choose("默认英文口音",listOf("美式英语","英式英语"),if (accent == "US") 0 else 1) {
        prefs.edit().putString("accent",if (it == 0) "US" else "UK").apply()
    }
    val rates = listOf(.5f,.75f,1f,1.25f,1.5f)
    choose("朗读语速",rates.map { "$it ×" },rates.indexOf(speed).coerceAtLeast(0)) {
        prefs.edit().putFloat("speed",rates[it]).apply()
    }
    options.words("仅使用系统中已安装的对应离线语音。",13,ink.subtle)
    options.put(pill("试听","sound") { speak("Welcome to Cilan. The weather is lovely today.") },WRAP_CONTENT,top=12)
    options.rule(17)
    options.words("外观与隐私",14,ink.accent,true,17)
    val modes = listOf(UiModeManager.MODE_NIGHT_AUTO,UiModeManager.MODE_NIGHT_NO,UiModeManager.MODE_NIGHT_YES)
    choose("外观",listOf("跟随系统","浅色","深色"),prefs.getInt("theme",0)) {
        prefs.edit().putInt("theme",it).apply()
        getSystemService(UiModeManager::class.java)?.setApplicationNightMode(modes[it])
    }
    fun toggle(name: String, key: String) {
        val enabled = prefs.getBoolean(key,true)
        options.listing(name,if (enabled) "已开启 · 点击关闭" else "已关闭 · 点击开启") {
            prefs.edit().putBoolean(key,!enabled).apply()
            if (!enabled) feedback(options)
            render()
        }
    }
    toggle("收藏与纠错触感","buzz")
    toggle("保存查词历史","history")
    if (prefs.getBoolean("onlineConsent",false)) {
        options.listing("撤回联网翻译授权","下次联网翻译前重新询问") {
            prefs.edit().remove("onlineConsent").apply()
            render()
        }
    }
    val info = root.put(panel(),top=14)
    val stats = assets.open("stats.json").bufferedReader().use { JSONObject(it.readText()) }
    info.words("词澜  1.0.0",18,ink.text,true)
    info.words("本机词库含 " + stats.getInt("词条") + " 个词条，其中 " +
        stats.getInt("双音标") + " 个提供英美双音标。",14,ink.subtle,top=8)
    info.words("词义与词形来自 ECDICT，音标来自 ipa-dict 及词澜专题词表。不同词性的发音可能不同。专题、释义和机器翻译仅供语言学习。",14,ink.subtle,top=8)
    info.words("查词历史和生词仅保存在本机。整句翻译不写入历史。联网翻译由 MyMemory 提供，外部词典通过浏览器打开。",14,ink.subtle,top=8)
    info.listing("数据许可","ECDICT  ·  ipa-dict") {
        val text = assets.open("licenses.txt").bufferedReader().use { it.readText() }
        AlertDialog.Builder(this).setTitle("词库许可").setMessage(text).setPositiveButton("关闭",null).show()
    }
    info.listing("MyMemory 服务条款","查看隐私政策与使用限制") {
        browse("https://mymemory.translated.net/terms-and-conditions")
    }
    info.listing("项目主页","GitHub  ·  lbdslbds/Cilan") { browse("https://github.com/lbdslbds/Cilan") }
}
