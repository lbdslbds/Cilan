package io.github.lbdslbds.cilan

import android.graphics.*
import android.view.View
import kotlin.math.min

private fun path(draw: Path.() -> Unit) = Path().apply(draw)

class Glyph(ui: Ui, kind: String, shade: Int) : View(ui) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = shade
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.85f
    }
    private val shape = path {
        when (kind) {
            "book" -> {
                moveTo(3f,5f); quadTo(8f,4f,12f,7f); quadTo(16f,4f,21f,5f)
                lineTo(21f,17f); quadTo(16f,16f,12f,19f); quadTo(8f,16f,3f,17f)
                close(); moveTo(12f,7f); lineTo(12f,19f)
            }
            "find" -> {
                addCircle(10f,10f,6.8f,Path.Direction.CW)
                moveTo(15f,15f); lineTo(21f,21f)
            }
            "close" -> { moveTo(6f,6f); lineTo(18f,18f); moveTo(18f,6f); lineTo(6f,18f) }
            "key" -> {
                addCircle(7.5f,15.5f,5f,Path.Direction.CW)
                moveTo(11f,12f); lineTo(20f,3f); lineTo(22f,5f)
                moveTo(16.5f,6.5f); lineTo(19f,9f)
            }
            "arrow" -> {
                moveTo(4f,12f); lineTo(20f,12f)
                moveTo(13f,5f); lineTo(20f,12f); lineTo(13f,19f)
            }
            "back" -> {
                moveTo(20f,12f); lineTo(4f,12f)
                moveTo(11f,5f); lineTo(4f,12f); lineTo(11f,19f)
            }
            "down" -> { moveTo(6f,9f); lineTo(12f,15f); lineTo(18f,9f) }
            "play" -> {
                moveTo(3f,9f); lineTo(7f,9f); lineTo(12f,5f); lineTo(12f,19f)
                lineTo(7f,15f); lineTo(3f,15f); close()
                moveTo(16f,9f); quadTo(19f,12f,16f,15f)
                moveTo(19f,6f); quadTo(25f,12f,19f,18f)
            }
        }
    }
    override fun onDraw(canvas: Canvas) {
        val side = min(width,height)
        val size = min(side, (resources.displayMetrics.density * 24).toInt())
        canvas.translate((width-size)/2f,(height-size)/2f)
        canvas.scale(size/24f,size/24f)
        canvas.drawPath(shape,paint)
    }
}

/** A book opening into a landscape. All pigments come from the current system palette. */
class Landscape(ui: Ui) : View(ui) {
    private val ink = ui.ink
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val hills = listOf(
        path {
            moveTo(0f,60f); cubicTo(60f,60f,83f,111f,163f,98f)
            cubicTo(248f,88f,268f,34f,360f,59f); lineTo(360f,164f); lineTo(0f,164f); close()
        } to ink.third,
        path {
            moveTo(0f,105f); cubicTo(46f,105f,72f,65f,139f,87f)
            cubicTo(258f,127f,267f,76f,360f,72f); lineTo(360f,164f); lineTo(0f,164f); close()
        } to ink.second,
        path {
            moveTo(0f,111f); cubicTo(89f,79f,136f,145f,232f,112f)
            cubicTo(282f,95f,324f,85f,360f,99f); lineTo(360f,164f); lineTo(0f,164f); close()
        } to ink.accent,
        path {
            moveTo(0f,120f); cubicTo(92f,102f,127f,150f,219f,130f)
            cubicTo(281f,118f,320f,106f,360f,126f); lineTo(360f,164f); lineTo(0f,164f); close()
        } to ink.onTint
    )
    private val page = path {
        moveTo(177f,78f); quadTo(153f,57f,119f,62f); lineTo(119f,101f)
        quadTo(150f,96f,177f,117f); close()
        moveTo(183f,78f); quadTo(206f,58f,241f,62f); lineTo(241f,101f)
        quadTo(209f,96f,183f,117f); close()
    }
    private val binding = path {
        moveTo(110f,72f); lineTo(110f,109f); quadTo(146f,104f,178f,125f)
        quadTo(212f,104f,250f,109f); lineTo(250f,72f)
    }
    private val birds = path {
        moveTo(75f,43f); quadTo(81f,42f,85f,48f); quadTo(89f,38f,98f,37f)
        moveTo(101f,29f); quadTo(106f,29f,109f,33f); quadTo(112f,27f,118f,26f)
        moveTo(153f,44f); quadTo(159f,44f,165f,50f); quadTo(168f,42f,175f,40f)
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        clip.rewind()
        val radius = resources.displayMetrics.density * 30
        clip.addRoundRect(0f,0f,w.toFloat(),h.toFloat(),radius,radius,Path.Direction.CW)
    }
    override fun onDraw(c: Canvas) {
        c.clipPath(clip)
        c.drawColor(ink.tint)
        c.save()
        c.scale(width/360f,height/164f)
        brush.style = Paint.Style.FILL
        brush.color = ink.third
        c.save()
        c.scale(360f*height/(164f*width),1f,267f,50f)
        c.drawCircle(267f,50f,24f,brush)
        c.restore()
        hills.forEachIndexed { index, (shape, shade) ->
            brush.color = shade
            brush.alpha = 52 + index * 47
            c.drawPath(shape,brush)
        }
        c.restore()
        val scale = min(width/330f,height/146f)
        c.translate(width*.5f-180*scale,height*.51f-82*scale)
        c.scale(scale,scale)
        brush.color = ink.onAccent
        brush.style = Paint.Style.STROKE
        brush.strokeJoin = Paint.Join.ROUND
        brush.strokeCap = Paint.Cap.ROUND
        brush.strokeWidth = 3f
        c.drawPath(binding,brush)
        brush.style = Paint.Style.FILL
        c.drawPath(page,brush)
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 2f
        brush.color = ink.onTint
        c.drawPath(birds,brush)
    }
}
