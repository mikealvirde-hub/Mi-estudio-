package com.mike.studio

import android.graphics.*
import kotlin.math.*

object Art {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun reset(color: Int) {
        p.reset(); p.isAntiAlias = true; p.color = color; p.textAlign = Paint.Align.CENTER
    }
    private fun c(hex: String) = Color.parseColor(hex)

    private fun flower(cv: Canvas, x: Float, y: Float, r: Float, hex: String, turn: Float) {
        for (ring in 0..2) {
            reset(c(hex)); p.alpha = 255 - ring * 30
            p.setShadowLayer(6f, 0f, 3f, c("#99000000"))
            val size = r * (1f - ring * 0.28f)
            for (i in 0 until 12) {
                val a = i * PI.toFloat() / 6 + ring * 0.3f + turn
                cv.drawCircle(x + cos(a) * size * 0.65f, y + sin(a) * size * 0.65f, size * 0.32f, p)
            }
        }
        reset(c("#FFD166")); cv.drawCircle(x, y, r * 0.22f, p)
    }

    private fun shape(cv: Canvas, x: Float, y: Float, r: Float, hex: String, points: Int) {
        val path = Path()
        for (i in 0 until points * 2) {
            val a = i * PI.toFloat() / points - PI.toFloat() / 2
            val d = if (i % 2 == 0) r else r * 0.45f
            if (i == 0) path.moveTo(x + cos(a) * d, y + sin(a) * d) else path.lineTo(x + cos(a) * d, y + sin(a) * d)
        }
        path.close()
        reset(c(hex)); p.setShadowLayer(14f, 0f, 0f, c(hex)); cv.drawPath(path, p)
    }

    private fun heart(cv: Canvas, x: Float, y: Float, r: Float, hex: String) {
        val path = Path()
        path.moveTo(x, y + r)
        path.cubicTo(x - r * 1.8f, y - r * 0.2f, x - r * 0.7f, y - r * 1.3f, x, y - r * 0.4f)
        path.cubicTo(x + r * 0.7f, y - r * 1.3f, x + r * 1.8f, y - r * 0.2f, x, y + r)
        reset(c(hex)); p.setShadowLayer(14f, 0f, 4f, c("#88FF2D55")); cv.drawPath(path, p)
    }

    private fun picado(cv: Canvas, colors: List<String>, t: Float) {
        for (i in 0..5) {
            val left = i * 120f + 4f
            val wave = sin(t * 2 + i) * 5f
            val flag = Path()
            flag.moveTo(left, 16f); flag.lineTo(left + 112f, 16f); flag.lineTo(left + 112f, 108f + wave)
            for (k in 3 downTo 0) flag.quadTo(left + k * 28f + 14f, 132f + wave, left + k * 28f, 108f + wave)
            flag.close()
            for (hole in listOf(-28f, 0f, 28f)) flag.addCircle(left + 56f + hole, 56f, 9f, Path.Direction.CW)
            flag.addCircle(left + 56f, 88f + wave, 13f, Path.Direction.CW)
            flag.fillType = Path.FillType.EVEN_ODD
            reset(c(colors[i % colors.size])); p.setShadowLayer(8f, 0f, 4f, c("#88000000")); cv.drawPath(flag, p)
        }
        reset(c("#EEEEEE")); p.strokeWidth = 4f; cv.drawLine(0f, 16f, 720f, 16f, p)
    }

    fun season(cv: Canvas, id: Int, t: Float) {
        val sides = (0..7).map { Pair(if (it % 2 == 0) 42f else 678f, 190f + it * 135f) }
        when (id) {
            1 -> sides.forEachIndexed { i, (x, y) ->
                reset(c("#2F6B45")); p.strokeWidth = 4f; cv.drawLine(x, y - 70f, x, y, p)
                val hex = listOf("#FF4D5E", "#FFD166", "#4ADE80", "#60A5FA")[i % 4]
                reset(c(hex)); p.setShadowLayer(18f + 14f * sin(t * 4 + i), 0f, 0f, c(hex))
                cv.drawOval(RectF(x - 14f, y - 8f, x + 14f, y + 30f), p)
                shape(cv, if (x < 360) x + 55f else x - 55f, (y + t * 60f) % 1280f, 9f, "#FFFFFF", 6)
            }
            2 -> {
                picado(cv, listOf("#FF7A00", "#8B2FC9", "#E91E63"), t)
                sides.forEachIndexed { i, (x, y) -> flower(cv, x, y, 40f + 3f * sin(t * 3 + i), if (i % 3 == 2) "#C026D3" else "#FF8A00", t * 0.2f) }
            }
            3 -> {
                picado(cv, listOf("#00753B", "#F5F5F5", "#CE1126"), t)
                sides.forEachIndexed { i, (x, y) -> shape(cv, x, y, 24f + 5f * sin(t * 3 + i), listOf("#00A651", "#FFFFFF", "#FF2D3F")[i % 3], 8) }
            }
            4 -> {
                picado(cv, listOf("#00B8D9", "#FFD43B", "#FF6B6B"), t)
                sides.forEachIndexed { i, (x, y) -> shape(cv, x, y, 28f, if (i % 2 == 0) "#FFD43B" else "#FF922B", 12) }
            }
            5 -> sides.forEachIndexed { i, (x, y) -> heart(cv, x + sin(t * 2 + i) * 10f, y, 24f + 5f * sin(t * 4 + i), if (i % 2 == 0) "#FF2D55" else "#FF85A1") }
            6 -> {
                picado(cv, listOf("#5B21B6", "#B8860B", "#1D4ED8"), t)
                sides.forEachIndexed { i, (x, y) -> shape(cv, x, y, 22f + 8f * sin(t * 3 + i), "#FFD43B", 5) }
            }
        }
    }

    fun scene(cv: Canvas, id: Int, title: String, subtitle: String, t: Float) {
        val colors = listOf(listOf("#4C1D95", "#DB2777"), listOf("#0F3460", "#0891B2"), listOf("#064E3B", "#B45309"))[id]
        reset(Color.WHITE)
        p.shader = LinearGradient(0f, 0f, 720f, 1280f, c(colors[0]), c(colors[1]), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, 720f, 1280f, p)
        for (i in 0..17) {
            reset(Color.WHITE); p.alpha = 30 + i % 4 * 18
            cv.drawCircle((i * 137f) % 720f, 1280f - (i * 211f + t * (30 + i * 3)) % 1280f, 8f + i % 5 * 6f, p)
        }
        val card = RectF(56f, 430f, 664f, 850f)
        reset(c("#E6111827")); p.setShadowLayer(50f, 0f, 24f, c("#CC000000")); cv.drawRoundRect(card, 48f, 48f, p)
        reset(Color.WHITE); p.style = Paint.Style.STROKE; p.strokeWidth = 8f
        val shift = sin(t) * 300f
        p.shader = LinearGradient(56f + shift, 430f, 664f + shift, 850f, c("#FFD166"), c("#FF4D8D"), Shader.TileMode.MIRROR)
        cv.drawRoundRect(card, 48f, 48f, p)
        fun line(text: String, y: Float, size: Float, color: Int) {
            reset(color); p.textSize = size; p.typeface = Typeface.DEFAULT_BOLD
            val width = p.measureText(text)
            if (width > 540f) p.textSize = size * 540f / width
            p.setShadowLayer(10f, 0f, 4f, c("#99000000")); cv.drawText(text, 360f, y, p)
        }
        line(title, 600f, 62f, Color.WHITE)
        line(subtitle, 690f, 36f, c("#C7D2FE"))
        for (i in 0..2) {
            reset(c("#FFD166"))
            cv.drawCircle(320f + i * 40f, 775f - max(0f, sin(t * 4 - i)) * 18f, 11f, p)
        }
    }
}
