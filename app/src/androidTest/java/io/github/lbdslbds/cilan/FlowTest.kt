package io.github.lbdslbds.cilan

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import java.io.File
import java.util.UUID

/** Runs only in the isolated debug package. No license, network, or user data needed. */
class FlowTest : Instrumentation() {
    private lateinit var screen: MainActivity
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    private fun tree(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(tree(root.getChildAt(i)))
    }

    private fun await(label: String, perform: (View) -> Unit = {}) {
        repeat(80) {
            var found = false
            runOnMainSync {
                val views = tree(screen.window.decorView).filter { it.isShown }
                val item = views.firstOrNull { it.contentDescription?.toString() == label }
                    ?: views.firstOrNull { it is TextView && it.text.toString().contains(label) }
                if (item != null) {
                    perform(item)
                    found = true
                }
            }
            if (found) return
            SystemClock.sleep(100)
        }
        error("Missing view " + label)
    }

    private fun picture(name: String) {
        waitForIdleSync()
        SystemClock.sleep(550)
        val bitmap = checkNotNull(uiAutomation.takeScreenshot())
        File(targetContext.filesDir,name + ".png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,it)
        }
        bitmap.recycle()
    }

    private fun pss(): Int {
        waitForIdleSync()
        SystemClock.sleep(800)
        return Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss
    }

    override fun onStart() {
        val report = Bundle()
        try {
            val candidate = UUID.randomUUID().toString()
            val access = Access(targetContext)
            check(access.code == null)
            screen = startActivitySync(Intent(targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            runOnMainSync {
                screen.api = Collins { path,key ->
                    check(key == candidate)
                    when (path) {
                        "" -> """[{"dictionaryCode":"english","dictionaryName":"English · 测试词典"}]"""
                        "/english/search/first?q=wave&format=html" ->
                            """{"entryLabel":"wave","entryId":"wave_1","entryContent":"<div><h1>wave</h1><span class='pron'>/weɪv/</span><audio><source src='https://api.collinsdictionary.com/media/en_gb/sample.mp3'/><source src='https://api.collinsdictionary.com/media/en_us/sample.mp3'/></audio><div><span class='pos'>noun</span><div>A test entry for the layout.</div><span class='example'>界面测试数据，非真实词条。</span></div></div>"}"""
                        else -> error("Unexpected request")
                    }
                }
            }
            await("API 密钥") { (it as EditText).setText(candidate) }
            await("连接词典") { it.performClick() }
            await("查词输入框")
            check(access.read() == candidate)
            val disk = File(targetContext.applicationInfo.dataDir,"shared_prefs/collins.xml").readText()
            check(!disk.contains(candidate))
            report.putInt("search_pss",pss())
            picture("05-search")
            await("查词输入框") { (it as EditText).setText("wave") }
            await("查询") { it.performClick() }
            await("英音")
            await("美音")
            await("/weɪv/")
            await("界面测试数据")
            report.putInt("article_pss",pss())
            picture("06-article")
            await("清空") { it.performClick() }
            await("查词输入框") { check((it as EditText).text.isEmpty()) }
            await("查词时会将输入内容发送至 Collins。")
            await("词典设置") { it.performClick() }
            await("移除密钥")
            access.forget()
            check(access.code == null && runCatching { access.read() }.isFailure)
            report.putString("status","COLLINS_FLOW_OK")
            finish(Activity.RESULT_OK,report)
        } catch (failure: Throwable) {
            report.putString("failure",failure.stackTraceToString().take(1600))
            finish(Activity.RESULT_CANCELED,report)
        }
    }
}
