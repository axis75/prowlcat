package io.github.axis75.prowlcat

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/**
 * A mock phone screen (status bar, app bar, cards, a button, bottom navigation) whose element tops are
 * the ledges. Shared by the README animations and the store screenshots. Coordinates are 360 × 600 px.
 */
class MockPhoneScene {
    val sw = 360; val sh = 600
    val dp = 1.8f
    private val cards = listOf(
        RectF(16f, 170f, 344f, 250f),     // wide card
        RectF(190f, 300f, 344f, 430f),    // right card
        RectF(16f, 330f, 176f, 430f),     // left card
        RectF(110f, 482f, 250f, 516f),    // button
    )
    private val navTop = 552f
    val ledges = cards.map { Ledge(it.top, it.left, it.right) } +
        listOf(Ledge(navTop, 0f, sw.toFloat()), Ledge(22f, 0f, sw.toFloat()), Ledge(sh.toFloat(), 0f, sw.toFloat()))

    private val bg = Paint().apply { color = Color.rgb(0xF4, 0xF1, 0xEC) }
    private val status = Paint().apply { color = Color.rgb(0x20, 0x21, 0x24) }
    private val appBar = Paint().apply { color = Color.rgb(0x3D, 0x5A, 0x80) }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 0, 0, 0) }
    private val textBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xD9, 0xD4, 0xCC) }
    private val textBarDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x9A, 0x94, 0x8C) }
    private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xE0, 0x7A, 0x5F) }
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 19f; isFakeBoldText = true }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11f }
    private val btnText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
    private val navLine = Paint().apply { color = Color.rgb(0xE2, 0xDE, 0xD8) }
    private val navIcon = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xB5, 0xAE, 0xA4) }

    fun draw(c: Canvas) {
        c.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), bg)
        c.drawRect(0f, 0f, sw.toFloat(), 22f, status)
        c.drawText("9:41", 12f, 15f, small)
        c.drawRect(0f, 22f, sw.toFloat(), 70f, appBar)
        c.drawText("Notes", 18f, 53f, title)
        for ((i, r) in cards.withIndex()) {
            if (i == 3) {
                c.drawRoundRect(r, 17f, 17f, accent); c.drawText("Save", r.centerX(), r.centerY() + 5f, btnText)
                continue
            }
            c.drawRoundRect(RectF(r.left, r.top + 2f, r.right, r.bottom + 3f), 12f, 12f, shadow)
            c.drawRoundRect(r, 12f, 12f, white)
            c.drawRoundRect(RectF(r.left + 14f, r.top + 16f, r.left + 14f + (r.width() - 28f) * 0.6f, r.top + 26f), 5f, 5f, textBarDark)
            var y = r.top + 38f
            while (y < r.bottom - 14f) {
                c.drawRoundRect(RectF(r.left + 14f, y, r.right - 14f - ((y * 7) % 40), y + 7f), 3.5f, 3.5f, textBar); y += 16f
            }
        }
        c.drawRect(0f, navTop, sw.toFloat(), sh.toFloat(), white)
        c.drawRect(0f, navTop, sw.toFloat(), navTop + 1f, navLine)
        for (i in 0..2) c.drawCircle(sw * (i + 1) / 4f, navTop + 24f, 9f, navIcon)
    }
}
