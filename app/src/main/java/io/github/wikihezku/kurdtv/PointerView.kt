package io.github.wikihezku.kurdtv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

// An on-screen mouse pointer moved with the remote's arrow keys
class PointerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    var pointerX = 0f
        private set
    var pointerY = 0f
        private set

    private val size = 26f * resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * resources.displayMetrics.density
        strokeJoin = Paint.Join.ROUND
    }
    private val arrow = Path()

    init {
        isFocusable = false
        isClickable = false
    }

    // Starts in the middle of the screen
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pointerX = w / 2f
        pointerY = h / 2f
    }

    // Moves the pointer and returns how far it was held back at each edge
    fun moveBy(dx: Float, dy: Float): Pair<Float, Float> {
        if (width <= 0 || height <= 0) return Pair(0f, 0f)
        val nx = pointerX + dx
        val ny = pointerY + dy
        pointerX = nx.coerceIn(0f, (width - 1).toFloat())
        pointerY = ny.coerceIn(0f, (height - 1).toFloat())
        invalidate()
        return Pair(nx - pointerX, ny - pointerY)
    }

    override fun onDraw(canvas: Canvas) {
        val x = pointerX
        val y = pointerY
        arrow.reset()
        arrow.moveTo(x, y)
        arrow.lineTo(x, y + size)
        arrow.lineTo(x + size * 0.28f, y + size * 0.74f)
        arrow.lineTo(x + size * 0.46f, y + size * 1.08f)
        arrow.lineTo(x + size * 0.6f, y + size * 1.0f)
        arrow.lineTo(x + size * 0.42f, y + size * 0.68f)
        arrow.lineTo(x + size * 0.74f, y + size * 0.68f)
        arrow.close()
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, outline)
    }
}
