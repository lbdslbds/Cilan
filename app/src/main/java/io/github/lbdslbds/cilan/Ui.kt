package io.github.lbdslbds.cilan

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.*
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.R.color as C

class Ink(ui: Ui) {
    private fun Ui.tone(light: Int, dark: Int) = getColor(if (night) dark else light)
    val paper = ui.tone(C.system_surface_light, C.system_surface_dark)
    val card = ui.tone(C.system_surface_container_low_light, C.system_surface_container_low_dark)
    val field = ui.tone(C.system_surface_container_high_light, C.system_surface_container_high_dark)
    val text = ui.tone(C.system_on_surface_light, C.system_on_surface_dark)
    val sub = ui.tone(C.system_on_surface_variant_light, C.system_on_surface_variant_dark)
    val accent = ui.tone(C.system_primary_light, C.system_primary_dark)
    val onAccent = ui.tone(C.system_on_primary_light, C.system_on_primary_dark)
    val tint = ui.tone(C.system_primary_container_light, C.system_primary_container_dark)
    val onTint = ui.tone(C.system_on_primary_container_light, C.system_on_primary_container_dark)
    val second = ui.tone(C.system_secondary_light, C.system_secondary_dark)
    val third = ui.tone(C.system_tertiary_light, C.system_tertiary_dark)
    val error = ui.tone(C.system_error_light, C.system_error_dark)
}

abstract class Ui : Activity() {
    val night get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    val ink by lazy { Ink(this) }
    val screen get() = resources.configuration.screenWidthDp
    val wide get() = screen >= 700 && resources.configuration.fontScale < 1.3f
    fun dp(n: Int) = if (n <= 0) n else (n * resources.displayMetrics.density + .5f).toInt()

    fun box(fill: Int, round: Int = 20) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(round).toFloat()
    }

    fun View.pad(x: Int, y: Int = x, end: Int = x, bottom: Int = y) = setPadding(dp(x),dp(y),dp(end),dp(bottom))

    fun <T : View> T.tap(description: String, action: () -> Unit): T = apply {
        contentDescription = description
        isFocusable = true
        setOnClickListener { action() }
        val shade = Color.argb(38, Color.red(ink.text), Color.green(ink.text), Color.blue(ink.text))
        foreground = RippleDrawable(ColorStateList.valueOf(shade), null, box(Color.WHITE, 24))
    }

    fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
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
            setLineSpacing(0f, 1.16f)
            gravity = Gravity.CENTER_VERTICAL
        }

    fun LinearLayout.words(value: String, size: Int = 15, shade: Int = ink.text,
                          bold: Boolean = false, top: Int = 0) = put(label(value,size,shade,bold),top=top)
    fun icon(which: String, shade: Int = ink.accent) = Glyph(this,which,shade)
    fun button(title: String, symbol: String, primary: Boolean = false, action: () -> Unit): LinearLayout {
        val shade = if (primary) ink.onAccent else ink.onTint
        return row().apply {
            minimumHeight = dp(50)
            gravity = Gravity.CENTER
            background = box(if (primary) ink.accent else ink.tint, 28)
            pad(14,9)
            put(icon(symbol,shade),21,21,right=8)
            put(label(title,15,shade,true),WRAP_CONTENT)
            tap(title,action)
        }
    }
    fun field(secret: Boolean): EditText = EditText(this).apply {
        background = null
        setSingleLine(true)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_VARIATION_NORMAL
        typeface = Typeface.DEFAULT
        setTextColor(ink.text)
        setHintTextColor(ink.sub)
        textSize = if (secret) 16f else 18f
        hint = if (secret) "粘贴 Collins API 密钥" else "输入单词或短语"
        contentDescription = if (secret) "API 密钥" else "查词输入框"
        pad(0,8)
        isSaveEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO
        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            if (secret) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_SEARCH
    }
}
