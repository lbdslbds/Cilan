package io.github.lbdslbds.cilan

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.min

internal fun color(s: String) = Color.parseColor("#$s")

class Ink(dark: Boolean) {
    val paper = color(if (dark) "101918" else "F6F8F6")
    val card = color(if (dark) "1B2826" else "FFFFFF")
    val text = color(if (dark) "F0F6F3" else "162F2C")
    val subtle = color(if (dark) "ABC1BA" else "57706C")
    val hint = color(if (dark) "98AEA8" else "667D79")
    val accent = color(if (dark) "83DFCE" else "086B60")
    val button = color(if (dark) "97E3D4" else "106B61")
    val onButton = color(if (dark) "14322D" else "FFFFFF")
    val border = color(if (dark) "31423E" else "DFE8E3")
    val mint = color(if (dark) "1C3935" else "E3F2EC")
    val blue = color(if (dark) "243448" else "E7EFFA")
    val indigo = color(if (dark) "ABCCFF" else "355E9A")
    val sand = color(if (dark) "403324" else "FCF0DC")
    val copper = color(if (dark) "F2CA87" else "92551D")
}

class Glyph(context: Context, private val glyph: String, private val tint: Int, size: Int) : View(context) {
    private val pixels = resources.displayMetrics.density * size
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.85f
    }
    private val path = Path()
    override fun onDraw(c: Canvas) {
        val scale = min(pixels, min(width, height).toFloat()) / 24f
        c.translate(width / 2f - 12 * scale, height / 2f - 12 * scale)
        c.scale(scale, scale)
        fun line(a: Int, b: Int, x: Int, y: Int) = c.drawLine(a.toFloat(), b.toFloat(), x.toFloat(), y.toFloat(), pen)
        fun circle(a: Int, b: Int, r: Float) = c.drawCircle(a.toFloat(), b.toFloat(), r, pen)
        fun shape(vararg xy: Int, fill: Boolean = false) {
            path.rewind()
            path.moveTo(xy[0].toFloat(), xy[1].toFloat())
            for (i in 2 until xy.size step 2) path.lineTo(xy[i].toFloat(), xy[i+1].toFloat())
            pen.style = if (fill) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
            c.drawPath(path, pen)
            pen.style = Paint.Style.STROKE
        }
        fun box(a: Float, b: Float, x: Float, y: Float) = c.drawRoundRect(a,b,x,y,2f,2f,pen)
        when (glyph) {
            "book" -> {
                path.moveTo(12f,6f)
                path.quadTo(7f,3f,2f,4f); path.lineTo(2f,18f)
                path.quadTo(7f,17f,12f,20f); path.quadTo(17f,17f,22f,18f)
                path.lineTo(22f,4f); path.quadTo(17f,3f,12f,6f); path.close()
                c.drawPath(path,pen); line(12,6,12,20)
            }
            "translate" -> {
                line(2,6,14,6); line(8,3,8,6)
                path.moveTo(12f,6f); path.quadTo(10f,14f,3f,17f)
                path.moveTo(5f,9f); path.quadTo(7f,13f,11f,15f); c.drawPath(path,pen)
                shape(12,21,17,10,22,21); line(14,17,20,17)
            }
            "search" -> { circle(10,10,7.2f); line(16,16,21,21) }
            "arrow" -> { line(4,12,20,12); shape(13,5,20,12,13,19) }
            "next" -> shape(9,6,15,12,9,18)
            "back" -> { line(4,12,20,12); shape(11,5,4,12,11,19) }
            "exit" -> { shape(10,4,20,4,20,14); line(5,19,19,5) }
            "swap" -> { shape(3,8,20,8,16,4); shape(21,16,4,16,8,20) }
            "clear" -> { line(6,6,18,18); line(18,6,6,18) }
            "sliders" -> {
                line(3,7,12,7); circle(15,7,3f); line(18,7,21,7)
                line(3,17,6,17); circle(9,17,3f); line(12,17,21,17)
            }
            "recent" -> {
                c.drawArc(3f,3f,21f,21f,215f,310f,false,pen)
                shape(2,5,2,10,7,10); shape(12,7,12,12,15,14)
            }
            "saved", "save" -> shape(5,4,6,3,18,3,19,4,19,21,12,16,5,21,5,4,fill = glyph == "saved")
            "sound" -> {
                shape(3,9,7,9,12,5,12,19,7,15,3,15,3,9)
                c.drawArc(8f,7f,17f,17f,-42f,84f,false,pen)
                c.drawArc(4f,3f,21f,21f,-43f,86f,false,pen)
            }
            "stop" -> { pen.style = Paint.Style.FILL; box(5f,5f,19f,19f) }
            "copy" -> { box(8f,8f,21f,21f); shape(5,16,3,16,3,3,16,3,16,5) }
            "学术" -> {
                shape(1,9,12,4,23,9,12,14,1,9); shape(5,11,5,17,12,20,19,17,19,11)
                line(22,10,22,16)
            }
            "生医" -> {
                path.moveTo(4f,2f); path.cubicTo(4f,15f,20f,9f,20f,22f)
                path.moveTo(20f,2f); path.cubicTo(20f,15f,4f,9f,4f,22f)
                c.drawPath(path,pen); line(5,5,19,5); line(8,9,16,9); line(8,15,16,15); line(5,19,19,19)
            }
            "技术" -> { shape(7,7,2,12,7,17); shape(17,7,22,12,17,17); line(14,4,10,20) }
            "sun" -> {
                circle(12,12,4.4f)
                repeat(8) { line(12,2,12,4); c.rotate(45f,12f,12f) }
            }
            "check" -> shape(4,13,10,18,20,6)
        }
    }
}

/** A resolution-independent landscape in the margin of the daily word. */
class Tide(private val night: Boolean, private val compact: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    override fun draw(canvas: Canvas) {
        val k = min(bounds.width() / 332f, bounds.height() / 210f)
        val w = bounds.width() / k
        val h = bounds.height() / k
        canvas.save()
        canvas.scale(k,k)
        path.rewind()
        path.addRoundRect(0f,0f,w,h,23f,23f,Path.Direction.CW)
        canvas.clipPath(path)
        canvas.drawColor(color(if (night) "173932" else "DFF1EA"))
        if (compact) {
            canvas.translate(w - 94f,0f)
            canvas.scale(.68f,.68f)
        } else canvas.translate(w - 140f,0f)
        fun fill(light: String, dark: String) {
            paint.style = Paint.Style.FILL
            paint.color = color(if (night) dark else light)
        }
        fill("F3BF6E","BF8E4F")
        canvas.drawCircle(95f,45f,18f,paint)
        fun wave(a: Float, b: Float, y: Float, light: String, dark: String) {
            fill(light,dark)
            path.rewind(); path.moveTo(a,135f)
            path.cubicTo(a+48f,126f,88f,b,140f,y)
            path.lineTo(141f,160f); path.lineTo(a,160f); path.close()
            canvas.drawPath(path,paint)
        }
        wave(-10f,38f,56f,"B3D9CC","265047")
        wave(12f,112f,66f,"8BC5B6","366A5F")
        wave(22f,79f,88f,"549E94","467C70")
        wave(30f,142f,99f,"277B74","538F83")
        fill("DFF1EA","173932")
        path.rewind(); path.moveTo(-10f,118f); path.cubicTo(45f,116f,90f,144f,145f,117f)
        path.lineTo(145f,170f); path.lineTo(-10f,170f); path.close()
        canvas.drawPath(path,paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.35f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = color(if (night) "CFE5D7" else "3E796F")
        for ((x,y) in listOf(42f to 43f,58f to 35f)) {
            path.rewind(); path.moveTo(x-5,y-2);path.quadTo(x-2,y-2,x,y+1);path.quadTo(x+2,y-2,x+5,y-2)
            canvas.drawPath(path,paint)
        }
        canvas.restore()
    }
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Drawable") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
