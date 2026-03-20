package com.kittenml.tts

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.max

/**
 * WaveformView: simple audio waveform visualization.
 * Draws a downsampled amplitude envelope of audio samples.
 */
class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var samples: FloatArray = floatArrayOf()

    private val waveformPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6200EE")
        strokeWidth = 2f
        style = Paint.Style.FILL
    }

    private val backgroundPaint = Paint().apply {
        color = Color.parseColor("#F5F5F5")
        style = Paint.Style.FILL
    }

    fun setSamples(data: FloatArray) {
        samples = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)

        if (samples.isEmpty()) return

        val w = width.toFloat()
        val h = height.toFloat()
        val midY = h / 2f

        // Downsample to width
        val barCount = width.coerceAtLeast(1)
        val samplesPerBar = max(1, samples.size / barCount)

        for (i in 0 until barCount) {
            val start = i * samplesPerBar
            val end = minOf(start + samplesPerBar, samples.size)
            if (start >= samples.size) break

            var maxAmp = 0f
            for (j in start until end) {
                maxAmp = max(maxAmp, abs(samples[j]))
            }

            val barHeight = maxAmp * midY * 0.9f
            val x = i.toFloat()
            canvas.drawRect(x, midY - barHeight, x + 1f, midY + barHeight, waveformPaint)
        }
    }
}
