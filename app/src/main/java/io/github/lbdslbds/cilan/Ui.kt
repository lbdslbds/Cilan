package io.github.lbdslbds.cilan

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.*
import android.widget.*

abstract class Ui : Activity() {
    val night get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val ink by lazy { Ink(night) }
    val screen get() = resources.configuration.screenWidthDp
    val roomy get() = screen >= 720
    val bigType get() = resources.configuration.fontScale > 1.18f
    fun dp(n: Int) = if (n <= 0) n else (n * resources.displayMetrics.density + .5f).toInt()

    fun box(fill: Int, round: Int = 18, stroke: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(round).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    fun View.pad(x: Int, y: Int = x, end: Int = x, bottom: Int = y) = setPadding(dp(x),dp(y),dp(end),dp(bottom))

    fun <T : View> T.tap(description: String? = null, action: () -> Unit): T = apply {
        if (description != null) contentDescription = description
        isFocusable = true
        setOnClickListener { action() }
        foreground = RippleDrawable(ColorStateList.valueOf(0x22679f92), null, box(Color.WHITE, 16))
    }

    fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun panel(shade: Int = ink.card, inset: Int = 18) = col().apply {
        background = box(shade, 20)
        pad(inset)
    }
    fun <T : View> LinearLayout.put(v: T, w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT,
                                  flex: Float = 0f, top: Int = 0, left: Int = 0, right: Int = 0): T {
        val params = LinearLayout.LayoutParams(dp(w), dp(h), flex)
        params.setMargins(dp(left), dp(top), dp(right), 0)
        addView(v, params)
        return v
    }

    fun label(value: String, size: Int = 15, shade: Int = ink.text, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(shade)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            setLineSpacing(0f, 1.14f)
            gravity = Gravity.CENTER_VERTICAL
        }

    fun LinearLayout.words(value: String, size: Int = 15, shade: Int = ink.text,
                          bold: Boolean = false, top: Int = 0) = put(label(value,size,shade,bold),top=top)
    fun LinearLayout.rule(top: Int = 12) = put(View(this@Ui).apply { setBackgroundColor(ink.border) },h=1,top=top)
    fun LinearLayout.gap(height: Int) = put(Space(this@Ui),h=height)
    fun LinearLayout.section(title: String, other: String = "", action: () -> Unit = {}) {
        val bar = put(row(), top=13)
        bar.minimumHeight = dp(46)
        bar.put(label(title,18,ink.text,true),0,flex=1f)
        if (other.isNotEmpty()) bar.put(label(other,13,ink.accent,true).apply {
            minimumHeight = dp(46); pad(8,0,2,0); tap(action=action)
        },WRAP_CONTENT)
    }

    fun icon(which: String, shade: Int = ink.accent, size: Int = 22) = Glyph(this,which,shade,size)
    fun LinearLayout.tool(which: String, desc: String, shade: Int = ink.accent, size: Int = 22,
                          side: Int = 46, action: () -> Unit): Glyph =
        put(icon(which,shade,size).tap(desc, action),side,side)

    fun pill(text: String, symbol: String = "", fill: Int = ink.mint, shade: Int = ink.accent,
             height: Int = 44, action: () -> Unit) = row().apply {
        minimumHeight = dp(height)
        gravity = Gravity.CENTER
        background = box(fill, 14)
        pad(12,8)
        if (symbol.isNotEmpty()) put(icon(symbol,shade,18),20,22,right=5)
        put(label(text,14,shade,true).apply { gravity = Gravity.CENTER },WRAP_CONTENT)
        tap(text,action)
    }

    fun LinearLayout.listing(title: String, subtitle: String, action: () -> Unit) {
        val bar = put(row())
        bar.pad(2,12)
        val pair = bar.put(col(),0,flex=1f)
        pair.words(title,17,ink.text,true)
        pair.words(subtitle,13,ink.subtle,top=4).apply {
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        bar.put(icon("next",ink.hint,17),24,26,left=12)
        bar.tap("$title，$subtitle",action)
    }

    fun EditText.changes(listener: (String) -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = listener(s?.toString().orEmpty())
        })
    }
    fun field(value: String, placeholder: String) = EditText(this).apply {
        background = null
        setTextColor(ink.text); setHintTextColor(ink.hint)
        textSize = 17f
        setText(value)
        setSelection(value.length)
        hint = placeholder
        pad(0,5)
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }
}
