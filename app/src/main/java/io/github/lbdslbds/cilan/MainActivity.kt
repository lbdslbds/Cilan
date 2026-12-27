package io.github.lbdslbds.cilan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.*
import android.view.ViewGroup.LayoutParams.*
import android.widget.*
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.min

enum class Page { HOME, TRANSLATE, STARS, RECENT, LOOKUP, TOPIC, SETTINGS }
data class Route(val page: Page, val key: String = "")

class MainActivity : Ui() {
    val prefs by lazy { getSharedPreferences("cilan", MODE_PRIVATE) }
    val accent get() = prefs.getString("accent","US") ?: "US"
    val speed get() = prefs.getFloat("speed",1f)
    val main = Handler(Looper.getMainLooper())
    val library by lazy { Library(applicationContext) }
    private val source by lazy { BundledDictionary(assets) }
    val io = ThreadPoolExecutor(0,1,8,TimeUnit.SECONDS, LinkedBlockingQueue())
    val translations by lazy { Translations(applicationContext) }
    private lateinit var stopButton: View
    private val speech by lazy { Speech(this) { playing ->
        if (::stopButton.isInitialized) stopButton.visibility = if (playing) View.VISIBLE else View.GONE
    } }
    private lateinit var content: LinearLayout
    private lateinit var scroller: ScrollView
    private lateinit var nav: LinearLayout
    private val routes = mutableListOf(Route(Page.HOME))
    val route get() = routes.last()
    var generation = 0
        private set
    var draft = ""
    var result = ""
    var fromChinese = false
    var manual = false
    var offline = false
    var offset = 0
    var cancelBusy: (() -> Unit)? = null
    private var listening = false
    private val observeExit = OnBackInvokedCallback { speech.stop(); translations.cancel() }
    private val back = object : OnBackAnimationCallback {
        override fun onBackProgressed(event: BackEvent) {
            val sign = if (event.swipeEdge == BackEvent.EDGE_RIGHT) -1 else 1
            scroller.translationX = dp(42) * event.progress * sign
            scroller.alpha = 1f - event.progress * .24f
        }
        override fun onBackCancelled() {
            scroller.animate().translationX(0f).alpha(1f).setDuration(130).start()
        }
        override fun onBackInvoked() { pop() }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = col().apply {
            setBackgroundColor(ink.paper)
            isFocusableInTouchMode = true
            setOnApplyWindowInsetsListener { v, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(safe.left,safe.top,safe.right,safe.bottom)
                if (::nav.isInitialized)
                    nav.visibility = if (insets.isVisible(WindowInsets.Type.ime())) View.GONE else View.VISIBLE
                insets
            }
        }
        val limit = min(dp(930), resources.displayMetrics.widthPixels)
        scroller = root.put(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        },h=0,flex=1f)
        val frame = FrameLayout(this)
        scroller.addView(frame,FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT))
        content = col()
        val gutter = if (roomy) 30 else if (screen < 360) 14 else 20
        content.pad(gutter,8,gutter,26)
        frame.addView(content,FrameLayout.LayoutParams(if (roomy && screen > 940) limit else MATCH_PARENT,
            WRAP_CONTENT,Gravity.CENTER_HORIZONTAL))
        root.rule(0)
        nav = root.put(row())
        nav.setBackgroundColor(ink.card)
        setContentView(root)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_SYSTEM_NAVIGATION_OBSERVER,observeExit)
        offline = prefs.getBoolean("offline", false)
        if (state != null) {
            val pages = state.getStringArrayList("pages").orEmpty()
            val keys = state.getStringArrayList("keys").orEmpty()
            if (pages.isNotEmpty()) {
                routes.clear()
                pages.forEachIndexed { index, page -> routes.add(Route(Page.valueOf(page),keys[index])) }
            }
            draft = state.getString("draft","")
            result = state.getString("result","")
            fromChinese = state.getBoolean("cn")
            manual = state.getBoolean("manual")
            offset = state.getInt("offset")
        } else acceptText(intent)
        render()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putStringArrayList("pages",ArrayList(routes.map { it.page.name }))
        out.putStringArrayList("keys",ArrayList(routes.map { it.key }))
        out.putString("draft",draft)
        out.putString("result",result.take(16000))
        out.putBoolean("cn",fromChinese)
        out.putBoolean("manual",manual)
        out.putInt("offset",offset)
    }

    override fun onNewIntent(value: Intent) {
        super.onNewIntent(value)
        setIntent(value)
        acceptText(value)
        render()
    }

    private fun acceptText(intent: Intent) {
        val key = when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> Intent.EXTRA_PROCESS_TEXT
            Intent.ACTION_SEND -> Intent.EXTRA_TEXT
            else -> return
        }
        val text = runCatching { intent.getCharSequenceExtra(key)?.toString() }.getOrNull()?.trim().orEmpty()
        if (text.isEmpty()) return
        routes.clear()
        routes.add(Route(Page.HOME))
        if (sentence(text)) {
            setSource(text)
            routes.add(Route(Page.TRANSLATE))
        } else routes.add(Route(Page.LOOKUP,text))
    }

    fun sentence(text: String) = text.length > 96 || text.contains('\n') ||
        text.any { it in "。！？，?!" } || (text.endsWith('.') && text.contains(' ')) ||
        text.count { it == ' ' } >= 4 ||
        (containsHan(text) && text.length > 16)

    fun setSource(text: String) {
        draft = text.take(3000)
        if (draft.length != text.length) toast("已保留前 3000 个字符")
        fromChinese = detectChinese(draft)
        manual = false
        result = ""
    }

    fun openText(text: String) {
        if (text.isBlank()) return
        if (sentence(text.trim())) {
            setSource(text.trim())
            go(Page.TRANSLATE)
        } else go(Page.LOOKUP,text.trim())
    }

    fun go(page: Page, key: String = "", root: Boolean = false) {
        offset = 0
        val next = Route(page,key)
        if (root) {
            routes.clear()
            routes.add(Route(Page.HOME))
        }
        if (next != route) {
            if (page == Page.LOOKUP && route.page == page) routes.removeAt(routes.lastIndex)
            if (routes.size >= 9) routes.removeAt(1)
            routes.add(next)
        }
        render()
    }
    private fun pop() {
        if (routes.size > 1) routes.removeAt(routes.lastIndex)
        render()
    }

    fun render() {
        generation++
        hideInput()
        cancelBusy = null
        translations.cancel()
        speech.stop()
        scroller.animate().cancel()
        scroller.translationX = 0f
        scroller.alpha = 1f
        scroller.scrollTo(0,0)
        content.removeAllViews()
        if (listening != (routes.size > 1)) {
            listening = !listening
            if (listening) onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,back)
            else onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
        }
        header()
        navigation()
        when (route.page) {
            Page.HOME, Page.LOOKUP -> dictionaryView(content)
            Page.TRANSLATE -> translateView(content)
            Page.STARS, Page.RECENT -> libraryView(content,route.page == Page.STARS)
            Page.TOPIC -> topicView(content,route.key)
            Page.SETTINGS -> settingsView(content)
        }
    }

    private fun header() {
        val bar = content.put(row())
        if (route.page in listOf(Page.TOPIC,Page.SETTINGS,Page.LOOKUP))
            bar.tool("back","返回",ink.text,23,42) { pop() }
        else if (route.page == Page.HOME) {
            bar.put(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) },37,37,right=9)
        }
        val title = when (route.page) {
            Page.TRANSLATE -> "中英互译"
            Page.STARS -> "生词本"
            Page.RECENT -> "历史记录"
            Page.TOPIC -> fieldName(route.key)
            Page.SETTINGS -> "设置"
            else -> "词澜"
        }
        bar.put(label(title,if (route.page == Page.HOME) 23 else 21,ink.text,true),0,flex=1f)
        stopButton = bar.tool("stop","停止朗读",ink.accent,23) { speech.stop() }.apply { visibility = View.GONE }
        if (route.page != Page.SETTINGS) {
            bar.tool("sliders","设置",ink.text) { go(Page.SETTINGS) }
        }
        content.gap(12)
    }

    private fun navigation() {
        nav.removeAllViews()
        val tabs = listOf(Triple(Page.HOME,"book","查词"), Triple(Page.TRANSLATE,"translate","翻译"),
            Triple(Page.STARS,"save","生词本"),Triple(Page.RECENT,"recent","历史"))
        val visible = routes.lastOrNull { r -> tabs.any { it.first == r.page } }?.page
        for ((page,icon,title) in tabs) {
            val active = page == visible
            val tint = if (active) ink.accent else ink.hint
            val tab = nav.put(col(),0,flex=1f)
            tab.pad(0,8,0,7)
            tab.gravity = Gravity.CENTER_HORIZONTAL
            val image = tab.put(icon(icon,tint,22),56,30)
            if (active) image.background = box(ink.mint,15)
            tab.words(title,12,tint,active,3).gravity = Gravity.CENTER
            tab.isSelected = active
            tab.tap(title) { go(page,root=true) }
        }
    }

    fun <T> load(read: (Dictionary) -> T, applyValue: (T) -> Unit) {
        val id = generation
        io.execute {
            val answer = runCatching { read(source.dictionary) }
            main.post {
                if (generation == id && !isDestroyed) answer.fold(applyValue) {
                    toast("无法读取本机词库，请检查安装包是否完整")
                }
            }
        }
    }

    fun speak(word: String, region: String = accent) = speech.play(word,region,speed)
    fun toast(message: String) = Toast.makeText(this,message,Toast.LENGTH_SHORT).show()
    fun hideInput() {
        currentFocus?.clearFocus()
        window.insetsController?.hide(WindowInsets.Type.ime())
    }
    fun browse(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }.onFailure { toast("请先安装浏览器") }
    }
    fun copy(text: String) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("词澜",text))
    }

    fun feedback(view: View) {
        if (!prefs.getBoolean("buzz",true) || !view.isHapticFeedbackEnabled) return
        val motor = getSystemService(Vibrator::class.java)
        val enabled = Settings.System.getInt(contentResolver,Settings.System.HAPTIC_FEEDBACK_ENABLED,1) != 0
        if (!enabled) return
        val done = runCatching {
            if (motor?.areEnvelopeEffectsSupported() != true) return@runCatching false
            val effect = VibrationEffect.BasicEnvelopeBuilder()
                .addControlPoint(.45f,.70f,14L)
                .addControlPoint(.22f,.58f,12L)
                .addControlPoint(0f,.42f,16L).build()
            motor.vibrate(effect,VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            true
        }.getOrDefault(false)
        if (!done) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    override fun onStop() {
        speech.close()
        translations.cancel()
        cancelBusy?.invoke()
        cancelBusy = null
        super.onStop()
    }

    override fun onDestroy() {
        generation++
        if (listening) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(observeExit)
        translations.close()
        speech.close()
        main.removeCallbacksAndMessages(null)
        io.execute { source.close(); library.close() }
        io.shutdown()
        super.onDestroy()
    }
}
