package com.basild.auto

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Premium transparent automotive instrument graphics, drawn behind the live GPS speed. */
class PremiumSpeedGauge(context: Context, private var style: Int, private val accentColor: Int) : View(context) {
    private val density = resources.displayMetrics.density
    private var speed = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val zones = intArrayOf(Color.rgb(38,205,132), Color.rgb(232,205,74), Color.rgb(255,151,62), Color.rgb(235,76,76))

    fun setStyle(value: Int) { style = value.coerceIn(0,3); invalidate() }
    fun setSpeed(value: Float) { speed = value.coerceIn(0f,240f); invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f || style == 0) return
        if (style == 2 || style == 3) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = 7f * density
            paint.color = Color.argb(65,255,255,255)
            if (style == 2) {
                val y = h * .82f
                val left = w * .28f
                val right = w * .72f
                canvas.drawLine(left,y,right,y,paint)
                paint.color = zones[(speed/60f).toInt().coerceIn(0,3)]
                canvas.drawLine(left,y,left+(right-left)*(speed/240f).coerceIn(0f,1f),y,paint)
            } else {
                val x = w * .78f
                val top = h * .30f
                val bottom = h * .78f
                canvas.drawLine(x,bottom,x,top,paint)
                paint.color = zones[(speed/60f).toInt().coerceIn(0,3)]
                canvas.drawLine(x,bottom,x,bottom-(bottom-top)*(speed/240f).coerceIn(0f,1f),paint)
            }
            return
        }
        val cx = w / 2f
        val cy = h * .72f
        val radius = min(h * .48f, w * .31f)
        val stroke = 2.2f * density
        val oval = RectF(cx-radius, cy-radius, cx+radius, cy+radius)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = stroke * 2.4f
        paint.color = Color.argb(48,255,255,255)
        canvas.drawArc(oval, 135f, 270f, false, paint)
        val segments = 4
        for (i in 0 until segments) {
            paint.color = zones[i]
            paint.strokeWidth = stroke * 2.1f
            canvas.drawArc(oval, 135f + i*67.5f + 2f, 63.5f, false, paint)
        }
        // Fine automotive scale and major marks
        for (i in 0..36) {
            val angle = Math.toRadians(135.0 + i * 7.5)
            val major = i % 3 == 0
            val inner = radius - if (major) 17f*density else 10f*density
            val outer = radius - 2f*density
            val x1 = cx + cos(angle).toFloat()*inner
            val y1 = cy + sin(angle).toFloat()*inner
            val x2 = cx + cos(angle).toFloat()*outer
            val y2 = cy + sin(angle).toFloat()*outer
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (major) 2f*density else 1f*density
            paint.color = if (i < 15) zones[0] else if (i < 25) zones[1] else if (i < 32) zones[2] else zones[3]
            canvas.drawLine(x1,y1,x2,y2,paint)
        }
        // Moving needle
        val fraction = (speed / 240f).coerceIn(0f,1f)
        val angle = Math.toRadians(135.0 + 270.0*fraction)
        val needleLength = radius * .78f
        val nx = cx + cos(angle).toFloat()*needleLength
        val ny = cy + sin(angle).toFloat()*needleLength
        paint.color = Color.WHITE
        paint.strokeWidth = 3f*density
        paint.style = Paint.Style.STROKE
        canvas.drawLine(cx,cy,nx,ny,paint)
        paint.style = Paint.Style.FILL
        paint.color = zones[(fraction*4).toInt().coerceIn(0,3)]
        canvas.drawCircle(cx,cy,6f*density,paint)
        paint.color = Color.WHITE
        canvas.drawCircle(cx,cy,2.4f*density,paint)
        // Scale labels
        paint.color = Color.argb(220,255,255,255)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 10f*density
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        for (i in 0..6) {
            val value = i*40
            val a = Math.toRadians(135.0 + i*45.0)
            val rr = radius - 31f*density
            canvas.drawText(value.toString(), cx+cos(a).toFloat()*rr, cy+sin(a).toFloat()*rr+3f*density, paint)
        }
    }
}