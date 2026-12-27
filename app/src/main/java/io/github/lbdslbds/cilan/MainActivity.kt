package io.github.lbdslbds.cilan

import android.app.AlertDialog
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.view.ViewGroup.LayoutParams.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class MainActivity : Ui() {
    private val access by lazy { Access(applicationContext) }
    private val http = CollinsHttp()
    var api = Collins(http)
    private val io = ThreadPoolExecutor(0,1,6,TimeUnit.SECONDS,LinkedBlockingQueue())
    private var generation = 0
    private var loading = false
    private var player: MediaPlayer? = null
    private var dialog: AlertDialog? = null
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var message: TextView
    private lateinit var input: EditText
    private lateinit var leftResult: LinearLayout
    private lateinit var results: LinearLayout
    private var books = emptyList<Book>()
    private var configuring = false
    private var query = ""
    private var entry: DisplayEntry? = null
    private var listening = false

    private val observeExit = OnBackInvokedCallback { stopAudio(); cancel() }
    private val back = object : OnBackAnimationCallback {
        override fun onBackProgressed(event: BackEvent) {
            val sign = if (event.swipeEdge == BackEvent.EDGE_RIGHT) -1 else 1
            scroll.translationX = dp(38) * event.progress * sign
            scroll.alpha = 1f - event.progress * .2f
        }
        override fun onBackCancelled() {
            scroll.animate().translationX(0f).alpha(1f).setDuration(145).start()
        }
        override fun onBackInvoked() {
            if (configuring) home() else {
                query = input.text.toString()
                entry = null
                home()
            }
        }
    }

    private fun listen(enabled: Boolean) {
        if (listening == enabled) return
        listening = enabled
        if (enabled) onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,back)
        else onBackInvokedDispatcher.unregisterOnBackInvokedCallback(back)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (!BuildConfig.DEBUG && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2) {
            ResidentBudget.ensureApplied(applicationContext)
        }
        val root = col().apply {
            setBackgroundColor(ink.paper)
            isFocusableInTouchMode = true
            setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(safe.left,safe.top,safe.right,safe.bottom)
                insets
            }
        }
        scroll = root.put(ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
        },h=0,flex=1f)
        val frame = FrameLayout(this)
        scroll.addView(frame,FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT))
        content = col()
        val gutter = if (screen < 360) 16 else if (wide) 32 else 24
        content.pad(gutter,14,gutter,30)
        frame.addView(content,FrameLayout.LayoutParams(
            if (screen > 980) dp(930) else MATCH_PARENT, WRAP_CONTENT,Gravity.CENTER_HORIZONTAL))
        setContentView(root)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_SYSTEM_NAVIGATION_OBSERVER,observeExit)
        if (state == null) receive(intent) else {
            query = state.getString("query","")
            entry = lastNonConfigurationInstance as? DisplayEntry
            if (access.code == null || state.getBoolean("settings")) setup() else home()
        }
    }

    override fun onRetainNonConfigurationInstance(): Any? = entry

    override fun onSaveInstanceState(state: Bundle) {
        state.putBoolean("settings", configuring)
        state.putString("query", if (configuring) query else input.text.toString().take(96))
        super.onSaveInstanceState(state)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action in listOf(Intent.ACTION_SEND, Intent.ACTION_PROCESS_TEXT)) receive(intent)
    }

    private fun receive(intent: Intent) {
        val name = when (intent.action) {
            Intent.ACTION_SEND -> Intent.EXTRA_TEXT
            Intent.ACTION_PROCESS_TEXT -> Intent.EXTRA_PROCESS_TEXT
            else -> null
        }
        val shared = name?.let { intent.getCharSequenceExtra(it)?.toString()?.trim() }.orEmpty()
        query = shared.takeIf(::validWord).orEmpty()
        entry = null
        if (access.code == null) setup() else home()
        if (name != null && query.isEmpty()) status("请选择单词或短语")
    }

    private fun hideKeyboard() {
        currentFocus?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken,0) }
        content.rootView.requestFocus()
    }

    private fun header(settings: Boolean) {
        hideKeyboard()
        cancel()
        stopAudio()
        dialog?.dismiss()
        configuring = settings
        content.removeAllViews()
        scroll.animate().cancel()
        scroll.translationX = 0f
        scroll.alpha = 1f
        scroll.scrollTo(0,0)
        val bar = content.put(row())
        if (settings && access.code != null) {
            bar.put(icon("back").tap("返回查词") { home() },48,48)
            bar.put(label("词典设置",21,ink.text,true),0,flex=1f,left=4)
        } else {
            bar.put(icon("book",ink.onAccent).apply { background = box(ink.accent,13) },40,40)
            bar.put(label("词澜",24,ink.text,true),WRAP_CONTENT,left=11)
            bar.put(label("Collins Dictionary",13,ink.sub),0,flex=1f,left=10)
            if (!settings) bar.put(icon("key").tap("词典设置") {
                query = input.text.toString().trim().take(96)
                setup()
            },48,48)
        }
        listen(if (settings) access.code != null else entry != null)
    }

    private fun illustratedForm(): LinearLayout {
        val slot = content.put(if (wide) row() else col(),top=if (wide) 22 else 30)
        val art = Landscape(this)
        if (wide) {
            slot.put(art,0,208,1f,right=30)
            return slot.put(col(),0,flex=1.16f)
        }
        slot.put(art,h=(screen * .41f).toInt().coerceIn(126,216))
        return slot.put(col(),top=28)
    }

    private fun status(value: String = "", problem: Boolean = true) {
        message.text = value
        message.setTextColor(if (problem) ink.error else ink.accent)
        message.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
    }

    private fun LinearLayout.statusLine() {
        message = words("",14,top=10).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
    }

    private fun setup() {
        header(true)
        val replacing = access.code != null
        val form = if (replacing) content.put(col(),top=26) else illustratedForm()
        form.words(if (replacing) "更换 API 密钥" else "连接柯林斯词典",26,ink.text,true)
        form.words(if (replacing) "当前词典 · " + currentName() else
            "输入 Collins API 密钥，使用已授权的词典在线查词。",15,ink.sub,top=10)
        if (!replacing && query.isNotEmpty()) form.words("待查询  ·  $query",16,ink.accent,true,12)
        val group = form.put(row(),top=22)
        group.background = box(ink.field,20)
        group.pad(17,5,14,5)
        group.minimumHeight = dp(60)
        group.put(icon("key",ink.sub),23,23,right=12)
        input = group.put(field(true),0,flex=1f)
        input.setOnEditorActionListener { _,_,event ->
            if (event == null || event.action == KeyEvent.ACTION_DOWN) connect()
            true
        }
        form.statusLine()
        form.put(button(if (replacing) "验证并更换" else "连接词典","arrow",true,::connect),top=16)
        form.put(label("申请 Collins API 密钥  ↗",15,ink.accent,true).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(52)
            tap("申请 Collins API 密钥") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(APPLY))) }
                    .onFailure { status("无法打开网页，请先安装浏览器") }
            }
        },top=5)
        form.words("密钥在本机加密保存，仅用于访问 Collins。",13,ink.sub,top=8)
            .gravity = Gravity.CENTER
        if (replacing) form.put(label("移除密钥",15,ink.error,true).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(50)
            tap("移除密钥") {
                dialog = AlertDialog.Builder(this@MainActivity).setTitle("移除本机密钥？")
                    .setMessage("下次查词需要重新连接 Collins。")
                    .setNegativeButton("取消",null).setPositiveButton("移除") { _,_ ->
                        cancel()
                        try {
                            access.forget()
                        } catch (_: Exception) {
                            status("未能完整移除密钥，请解锁设备后重试")
                            return@setPositiveButton
                        }
                        books = emptyList()
                        entry = null
                        query = ""
                        setup()
                    }.show()
            }
        },top=16)
    }

    private fun connect() {
        if (loading) return
        val key = input.text.toString().trim()
        if (!validKey(key)) return status("请输入有效的 Collins API 密钥")
        hideKeyboard()
        request("正在验证密钥…",{ api.books(key) }) { list ->
            val selected = list.firstOrNull { it.code == access.code }
                ?: list.firstOrNull { it.code == "english" } ?: list.first()
            try {
                access.save(key,selected.code)
            } catch (_: Exception) {
                status("本机密钥存储不可用，请解锁设备后重试")
                return@request
            }
            input.text.clear()
            books = list
            entry = null
            home()
        }
    }

    private fun currentName() = books.firstOrNull { it.code == access.code }?.name ?: access.code.orEmpty()

    private fun home() {
        header(false)
        val split = if (wide && entry != null)
            content.put(row().apply { gravity = Gravity.TOP },top=18) else null
        val form = when {
            entry == null -> illustratedForm()
            split != null -> split.put(col(),0,flex=1f,right=28)
            else -> content.put(col(),top=12)
        }
        if (entry == null) form.words("查词",27,ink.text,true)
        val selector = form.put(row(),top=4)
        selector.minimumHeight = dp(48)
        selector.put(label(currentName(),15,ink.accent,true),0,flex=1f)
        selector.put(icon("down"),22,22)
        selector.tap("切换词典") {
            if (books.isNotEmpty()) choose(books)
            else request("正在获取词典…",{ api.books(access.read()) },::choose)
        }
        val group = form.put(row(),top=4)
        group.background = box(ink.field,32)
        group.pad(20,6,6,6)
        input = group.put(field(false),0,flex=1f)
        input.setText(query)
        input.setSelection(query.length)
        input.setOnEditorActionListener { _,_,event ->
            if (event == null || event.action == KeyEvent.ACTION_DOWN) search()
            true
        }
        val clear = group.put(icon("close",ink.sub).tap("清空") {
            cancel()
            stopAudio()
            val reset = entry != null
            query = ""
            entry = null
            if (reset) home() else input.text.clear()
            status()
            listen(false)
            input.requestFocus()
            getSystemService(InputMethodManager::class.java)?.showSoftInput(input,0)
        },46,48)
        clear.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                clear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
        })
        group.put(icon("find",ink.onAccent).apply { background = box(ink.accent,24) }.tap("查询",::search),48,48)
        form.statusLine()
        leftResult = form.put(col())
        results = if (split == null) content.put(col()) else split.put(col().apply {
            background = box(ink.card,24)
            pad(22,18)
        },0,flex=1.24f)
        entry?.let { article(leftResult,results,it) }
        if (entry == null) {
            form.words("查词时会将输入内容发送至 Collins。",13,ink.sub,top=16)
            content.words(CREDIT,11,ink.sub,top=36).gravity = Gravity.CENTER
        }
    }

    private fun choose(list: List<Book>) {
        books = list
        dialog = AlertDialog.Builder(this).setTitle("选择 Collins 词典")
            .setSingleChoiceItems(list.map { it.name }.toTypedArray(), list.indexOfFirst { it.code == access.code }) { d,i ->
                d.dismiss()
                if (access.code != list[i].code) {
                    query = input.text.toString().trim().take(96)
                    access.select(list[i].code)
                    entry = null
                    home()
                }
            }.setNegativeButton("取消",null).show()
    }

    private fun search() {
        if (loading) return
        val term = input.text.toString().trim()
        if (!validWord(term)) return status("请输入单词或短语")
        val code = access.code ?: return setup()
        stopAudio()
        hideKeyboard()
        query = term
        leftResult.removeAllViews()
        results.removeAllViews()
        results.visibility = View.GONE
        entry = null
        listen(false)
        request("正在查询 Collins…",{ Article.prepare(api.lookup(access.read(),code,term)) }) {
            entry = it
            home()
        }
    }

    fun retrieveAudio(id: String, done: (List<Sound>) -> Unit) {
        val code = access.code ?: return
        request("正在获取录音…",{ api.sounds(access.read(),code,id) },done)
    }

    private fun <T> request(title: String, work: () -> T, done: (T) -> Unit) {
        if (loading) return
        val token = ++generation
        loading = true
        input.isEnabled = false
        status(title,false)
        io.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (token != generation || isDestroyed || isFinishing) return@runOnUiThread
                loading = false
                input.isEnabled = true
                status()
                result.fold(done) { failure ->
                    status((failure as? Notice)?.detail ?: "请求未完成，请检查密钥设置后重试")
                }
            }
        }
    }

    private fun cancel() {
        generation++
        if (loading) {
            loading = false
            input.isEnabled = true
            status()
            io.queue.clear()
            http.cancel()
        }
    }

    fun play(source: Sound) {
        stopAudio()
        val audio = MediaPlayer()
        player = audio
        status("正在加载 Collins 录音…",false)
        runCatching {
            audio.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            audio.setOnPreparedListener { if (player === it) { status(); it.start() } }
            audio.setOnCompletionListener { if (player === it) stopAudio() }
            audio.setOnErrorListener { sound,_,_ ->
                if (player === sound) { stopAudio(); status("Collins 录音暂时无法播放") }
                true
            }
            // Playback never receives the API key. Only allow prevalidated publisher MP3 URLs.
            audio.setDataSource(source.url)
            audio.prepareAsync()
        }.onFailure { stopAudio(); status("Collins 录音暂时无法播放") }
    }

    private fun stopAudio() {
        player?.release()
        player = null
    }

    override fun onStop() {
        if (player != null) status()
        stopAudio()
        super.onStop()
    }

    override fun onDestroy() {
        dialog?.dismiss()
        cancel()
        stopAudio()
        io.shutdownNow()
        listen(false)
        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(observeExit)
        super.onDestroy()
    }
}
