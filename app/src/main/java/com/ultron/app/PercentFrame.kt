package com.ultron.app

import android.content.Context
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout

// Places children by percentage of the design's screen size, so buttons line up with the artwork on any phone.
class PercentFrame(ctx: Context) : FrameLayout(ctx) {
    private val aspect = 852f / 1616f

    fun place(v: View, left: Float, top: Float, width: Float, height: Float) {
        v.tag = floatArrayOf(left, top, width, height)
        addView(v, LayoutParams(0, 0))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val boxW = (r - l).toFloat()
        val boxH = (b - t).toFloat()
        val stageW = minOf(boxW, boxH * aspect)
        val stageH = stageW / aspect
        val x0 = (boxW - stageW) / 2f
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            val p = c.tag as? FloatArray ?: continue
            val w = (p[2] / 100f * stageW).toInt()
            val h = (p[3] / 100f * stageH).toInt()
            c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
            val cl = (x0 + p[0] / 100f * stageW).toInt()
            val ct = (p[1] / 100f * stageH).toInt()
            c.layout(cl, ct, cl + w, ct + h)
        }
    }
}
