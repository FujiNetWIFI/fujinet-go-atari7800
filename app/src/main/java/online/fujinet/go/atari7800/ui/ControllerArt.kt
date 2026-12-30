package online.fujinet.go.atari7800.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.min
import online.fujinet.go.atari7800.core.Machine

/** The ProLine and 2600 joysticks and the console's switches, in the colours that
 *  the desktop app's Controllers window took from photos of the hardware. */
class ControllerArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    private fun c(rgb: Int) = 0xFF000000.toInt() or rgb
    private fun solid(rgb: Int): Paint { fill.shader = null; fill.color = c(rgb); return fill }
    private fun stroke(rgb: Int, w: Float): Paint { line.color = c(rgb); line.strokeWidth = w; return line }
    private fun Canvas.round(b: Box, r: Float, p: Paint) = drawRoundRect(b.x, b.y, b.right, b.bottom, r, r, p)

    // A scene's parts are few and stay put: what they are drawn with is made once.
    private val shaders = HashMap<Any, Shader>()
    fun forget() = shaders.clear()
    private fun shaded(b: Box, top: Int, bottom: Int): Paint {
        fill.color = Color.BLACK
        fill.shader = shaders.getOrPut(b to top) { LinearGradient(0f, b.y, 0f, b.bottom, c(top), c(bottom), Shader.TileMode.CLAMP) }
        return fill
    }
    /** Lit from the upper left, for a circle of radius one round the origin. */
    private fun ball(high: Int, low: Int): Paint {
        fill.color = Color.BLACK
        fill.shader = shaders.getOrPut(high) { RadialGradient(-0.3f, -0.35f, 1.3f, c(high), c(low), Shader.TileMode.CLAMP) }
        return fill
    }

    private fun Canvas.label(s: String, b: Box, size: Float, rgb: Int) {
        text.color = c(rgb)
        text.textSize = 100f
        text.textSize = min(size, 100f * b.w / text.measureText(s))
        drawText(s, b.cx, b.cy + text.textSize * 0.36f, text)
    }

    fun body(canvas: Canvas, b: Body, dp: Float) = with(canvas) {
        val x = b.box
        when (b.art) {
            // the console's black front, with the rainbow line along the bottom
            Art.STRIP -> {
                round(x, 6 * dp, shaded(x, 0x2A2A2E, 0x18181A))
                val each = (x.w - 12 * dp) / RAINBOW.size
                RAINBOW.forEachIndexed { i, rgb ->
                    drawRect(x.x + 6 * dp + i * each, x.bottom - 2.5f * dp, x.x + 6 * dp + (i + 1) * each, x.bottom - dp, solid(rgb))
                }
                round(x, 6 * dp, stroke(0x3C3C42, dp))
            }
            Art.PAD -> {
                val r = 18 * dp
                round(x, r, shaded(x, 0x26262A, 0x161618))
                round(x, r, stroke(0x0E0E10, dp))
                drawLine(x.x + r, x.y + 1.5f * dp, x.right - r, x.y + 1.5f * dp, stroke(0x4A4A52, 1.5f * dp))
            }
        }
    }

    /** The dish and the stick, leaning where it is held; [held] is a mask of the
     *  player's contacts. */
    fun stick(canvas: Canvas, b: Box, held: Int, joy2600: Boolean, dp: Float) = with(canvas) {
        val r = b.w / 2
        fun on(way: Int) = held shr way and 1
        var dx = (on(Machine.RIGHT) - on(Machine.LEFT)).toFloat()
        var dy = (on(Machine.DOWN) - on(Machine.UP)).toFloat()
        val any = dx != 0f || dy != 0f
        if (dx != 0f && dy != 0f) { dx *= 0.707f; dy *= 0.707f }

        val n = save()
        translate(b.cx, b.cy)
        scale(r * 0.97f, r * 0.97f)
        drawCircle(0f, 0f, 1f, solid(if (joy2600) 0x101010 else 0x0E0E10))
        drawCircle(0f, 0f, 0.95f, if (joy2600) ball(0x2E2E30, 0x161617) else ball(0x8C8C8F, 0x5E5E60))
        // a notch for each of the four ways, lit while it is held
        intArrayOf(Machine.UP, Machine.RIGHT, Machine.DOWN, Machine.LEFT).forEach { way ->
            val lit = on(way) != 0
            drawRoundRect(-0.13f, -0.9f, 0.13f, -0.72f, 0.05f, 0.05f, solid(if (lit) HELD else if (joy2600) 0x4A4A4C else 0x4C4C4E))
            rotate(90f)
        }
        if (any) drawCircle(0f, 0f, 0.965f, stroke(HELD, 0.04f))
        // the shaft's shadow, and the cap
        drawCircle(dx * 0.10f, dy * 0.10f + 0.05f, 0.5f, solid(if (joy2600) 0x0B0B0C else 0x3E3E41))
        translate(dx * 0.24f, dy * 0.24f)
        scale(0.46f, 0.46f)
        drawCircle(0f, 0f, 1f, if (joy2600) ball(0x3C3C3F, 0x121213) else ball(0xB4B4B6, 0x77777A))
        drawCircle(0f, 0f, 1f, stroke(if (any) HELD else if (joy2600) 0x505054 else 0x4A4A4C, if (any) 0.09f else 0.04f))
        drawCircle(0f, 0f, 0.62f, stroke(if (joy2600) 0x2A2A2C else 0x6C6C6F, 0.05f))
        restoreToCount(n)
    }

    /** The two red buttons, or a 2600 joystick's one, with the maker's name over
     *  them where there is room. */
    fun buttons(canvas: Canvas, p: Part, held: Int, dp: Float) = with(canvas) {
        if (p.one) button(p.box, "", held shr Machine.ONE and 1 != 0, dp)
        else {
            val (one, two) = buttonBoxes(p.box)
            button(one, "1", held shr Machine.ONE and 1 != 0, dp)
            button(two, "2", held shr Machine.TWO and 1 != 0, dp)
        }
        val room = p.box.y - p.reach.y
        if (room > 24 * dp) {
            text.letterSpacing = 0.18f
            label("ATARI", Box(p.reach.x, p.box.y - min(room, 40 * dp), p.reach.w, 24 * dp), 14 * dp, 0xB8B8BC)
            text.letterSpacing = 0f
        }
    }

    private fun Canvas.button(b: Box, name: String, lit: Boolean, dp: Float) {
        val r = b.w / 2
        drawCircle(b.cx, b.cy, r, solid(0x0A0A0B))
        if (lit) drawCircle(b.cx, b.cy, r - 1.5f * dp, stroke(HELD, 3 * dp))
        val n = save()
        translate(b.cx, b.cy + if (lit) 2 * dp else 0f)
        scale(r * 0.86f, r * 0.86f)
        drawCircle(0f, 0f, 1f, if (lit) solid(0xB02A14) else ball(0xF07A5A, 0xC43A20))
        drawCircle(0f, 0f, 1f, stroke(0x7A2010, 0.03f))
        restoreToCount(n)
        if (name.isNotEmpty()) label(name, b.copy(y = b.y + if (lit) 2 * dp else 0f), b.h * 0.38f, if (lit) 0xFFFFFF else 0x5E1608)
    }

    /** A switch of the console's, or the one that changes the player. */
    fun cap(canvas: Canvas, p: Part, lit: Boolean, dp: Float) = with(canvas) {
        val b = p.box.copy(y = p.box.y + if (lit) 2 * dp else 0f, h = p.box.h - 3 * dp)
        round(p.box.below(3 * dp), 4 * dp, solid(if (lit) HELD_DARK else 0x000000))
        val mine = p.kind == Kind.PLAYER                  // the app's, not the console's
        round(b, 4 * dp, if (lit) solid(HELD) else if (mine) solid(0x141416) else shaded(b, 0x35353A, 0x1A1A1C))
        round(b, 4 * dp, stroke(if (lit) 0xFFFFFF else 0x55555B, dp))
        label(p.label, b.inset(4 * dp), min(b.h * 0.5f, 14 * dp), if (lit) 0x201000 else if (mine) 0xF0932F else 0xD8D8DC)
    }

    /** A difficulty switch: B at the left, A at the right, as on the console. */
    fun slide(canvas: Canvas, p: Part, a: Boolean, dp: Float) = with(canvas) {
        val b = p.box
        label(p.label, b.top(b.h * 0.42f), min(b.h * 0.34f, 11 * dp), 0xD8D8DC)
        val w = min(b.w, 46 * dp)
        val slot = Box(b.cx - w / 2, b.y + b.h * 0.46f, w, b.h * 0.5f)
        round(slot, 3 * dp, solid(0x101010))
        round(slot, 3 * dp, stroke(0x55555B, dp))
        val half = slot.w / 2
        val knob = Box(slot.x + if (a) half else 0f, slot.y, half, slot.h).inset(2 * dp)
        round(knob, 2 * dp, shaded(knob, 0xDADADC, 0xA4A4A8))
        label("B", slot.left(half), slot.h * 0.7f, if (a) 0x77777C else 0x1A1A1C)
        label("A", slot.after(half), slot.h * 0.7f, if (a) 0x1A1A1C else 0x77777C)
    }

    /** What is in a port without a joystick. */
    fun card(canvas: Canvas, p: Part, dp: Float) = with(canvas) {
        val lines = p.label.split('\n')
        val each = min(p.box.h / (lines.size + 1), 24 * dp)
        lines.forEachIndexed { i, s ->
            val y = p.box.cy + (i - (lines.size - 1) / 2f) * each
            label(s, Box(p.box.x, y - each / 2, p.box.w, each), 15 * dp, if (i == 0) 0xF0932F else 0xB8B8BC)
        }
    }

    /** The key or button a control has, over it. */
    fun tag(canvas: Canvas, x: Float, y: Float, s: String, dp: Float, widest: Float) {
        text.textSize = 11 * dp
        val w = min(text.measureText(s) + 10 * dp, widest)
        fill.shader = null
        fill.color = 0xD0000000.toInt()
        val b = Box(x - w / 2, y - 9 * dp, w, 18 * dp)
        canvas.round(b, 6 * dp, fill)
        canvas.label(s, Box(b.x + 4 * dp, b.y, b.w - 8 * dp, b.h), 11 * dp, 0xFFFFFF)
    }

    private companion object {
        const val HELD = 0xFFB04A
        const val HELD_DARK = 0x8A5A1C
        val RAINBOW = intArrayOf(0xE8762A, 0x8A3A8A, 0x3A5FC8, 0x58A83A)
    }
}
