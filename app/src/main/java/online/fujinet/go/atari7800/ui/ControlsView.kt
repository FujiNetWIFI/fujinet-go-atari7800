package online.fujinet.go.atari7800.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import online.fujinet.go.atari7800.Hands
import online.fujinet.go.atari7800.Session
import online.fujinet.go.atari7800.core.Controls
import online.fujinet.go.atari7800.core.Machine
import online.fujinet.go.atari7800.core.Native

/**
 * The touch controls. A plain View, not Compose: touches come here unbuffered,
 * straight from the event to the machine, and any number of fingers each hold
 * their own part.
 *
 * It also shows what every other source holds (a gamepad, a keyboard), as the
 * desktop's Controllers window does.
 */
@SuppressLint("ViewConstructor")
class ControlsView(context: Context) : View(context), Choreographer.FrameCallback {
    private val art = ControllerArt()
    private val dp = resources.displayMetrics.density

    var scene = Scene(Box(0f, 0f, 0f, 0f))
        set(value) { if (field != value) { releaseAll(); art.forget(); field = value; invalidate() } }
    var haptics = true
    var showBindings = false
        set(value) { if (field != value) { field = value; invalidate() } }
    var onPlayer: () -> Unit = {}
    /** A touch on the picture is a light gun's. */
    var gun = false
        set(value) { if (field != value) { field = value; if (!value) unaim() } }

    private class Hold(val part: Part) { var bits = 0 }
    // the light gun: the finger that aims, one beside it, and when it fired
    private var aimer = -1
    private var second = -1
    private var fired = 0L
    private var aimX = 0f
    private var aimY = 0f
    private val release = Runnable { Native.aim(aimX, aimY, 0) }
    private val holds = HashMap<Int, Hold>()

    private var now = Controls()
    private var next = Controls()

    init { contentDescription = "Controllers" }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Choreographer.getInstance().postFrameCallback(this) }
    override fun onDetachedFromWindow() {
        releaseAll()
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    override fun doFrame(frameTimeNanos: Long) {
        Choreographer.getInstance().postFrameCallback(this)
        if (scene.parts.isEmpty()) return
        next.look()
        if (!next.v.contentEquals(now.v)) {
            now = next.also { next = now }
            invalidate()
        }
    }

    // ---- touch ---------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) { releaseAll(); requestUnbufferedDispatch(e) }
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE ->
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    if (id == aimer) aim(e.getX(i), e.getY(i))
                    else holds[id]?.let { move(it, e.getX(i), e.getY(i)) }
                }
            // where a finger lifts is not a movement: it rolls as it goes
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                e.getPointerId(e.actionIndex).let { id ->
                    if (id == aimer) unaim()
                    else if (id == second) { second = -1; if (aimer >= 0) Native.aim(aimX, aimY, 1) }
                    else holds.remove(id)?.let { up(it, true) }
                }
            MotionEvent.ACTION_CANCEL -> releaseAll()
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        val p = scene.parts.getOrNull(scene.hit(x, y)) ?: run {
            if (gun && scene.picture.contains(x, y)) shoot(id, x, y)
            return
        }
        // a second finger on the same stick changes nothing
        if (p.kind == Kind.STICK && holds.values.any { it.part === p }) return
        val h = Hold(p)
        holds[id] = h
        when (p.kind) {
            Kind.STICK, Kind.BUTTONS -> move(h, x, y)
            Kind.SWITCH -> { Native.press(p.target, true); buzz() }
            Kind.SLIDE -> { Native.press(p.target, true); Native.press(p.target, false); buzz(); Session.changed() }
            Kind.PLAYER -> buzz()
            Kind.CARD -> Unit
        }
        invalidate()
    }

    /** A finger stays with the part it came down on, and slides over the whole of it. */
    private fun move(h: Hold, x: Float, y: Float) {
        val b = h.part.box
        val bits = when (h.part.kind) {
            Kind.STICK -> stickBits(x - b.cx, y - b.cy, b.w / 2, h.bits)
            Kind.BUTTONS -> if (h.part.one) 1 shl Machine.ONE else buttonBits(x, b, h.bits)
            else -> return
        }
        if (bits == h.bits) return
        val more = if (h.part.kind == Kind.STICK) h.bits == 0 else bits and h.bits.inv() != 0
        h.bits = bits
        send(h.part.player)
        if (more) buzz()
    }

    private fun up(h: Hold, lifted: Boolean) {
        val p = h.part
        when (p.kind) {
            Kind.STICK, Kind.BUTTONS -> send(p.player)
            Kind.SWITCH -> if (holds.values.none { it.part === p }) Native.press(p.target, false)
            Kind.PLAYER -> if (lifted) onPlayer()
            Kind.SLIDE, Kind.CARD -> Unit
        }
        invalidate()
    }

    /** Every finger's part of a player's joystick at once. */
    private fun send(player: Int) = Hands.hold(Hands.From.SCREEN, player,
        holds.values.fold(0) { all, h -> if (h.part.player == player) all or h.bits else all })

    fun releaseAll() {
        val all = holds.values.toList()
        holds.clear()
        all.forEach { up(it, false) }
        unaim()
    }

    // ---- the light gun ----------------------------------------------------------

    /** The first finger on the picture aims and pulls the trigger. A second one
     *  beside it fires past the screen, which reloads in some games. */
    private fun shoot(id: Int, x: Float, y: Float) {
        if (aimer >= 0) { if (second < 0) { second = id; Native.aim(aimX, aimY, 2); buzz() }; return }
        aimer = id
        fired = SystemClock.uptimeMillis()
        removeCallbacks(release)
        aim(x, y)
        buzz()
    }

    private fun aim(x: Float, y: Float) {
        // the picture is letterboxed in its box where the shapes differ
        val b = Layout.fit(scene.picture, scene.ratio)
        aimX = (x - b.x) / b.w
        aimY = (y - b.y) / b.h
        Native.aim(aimX, aimY, if (second >= 0) 2 else 1)
    }

    /** The gun stays where it was aimed, as the game may still be looking. */
    private fun unaim() {
        if (aimer < 0) return
        aimer = -1
        second = -1
        // a tap can be shorter than the console's look at the trigger
        val left = fired + SHORTEST_MS - SystemClock.uptimeMillis()
        if (left > 0) postDelayed(release, left) else release.run()
    }

    private fun buzz() {
        if (haptics) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    // ---- drawing ----------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        for (b in scene.bodies) art.body(canvas, b, dp)
        for (p in scene.parts) when (p.kind) {
            Kind.STICK -> art.stick(canvas, p.box, now.pad(p.player), scene.parts.any { it.one && it.player == p.player }, dp)
            Kind.BUTTONS -> art.buttons(canvas, p, now.pad(p.player), dp)
            Kind.SWITCH -> art.cap(canvas, p, now.switch(p.target), dp)
            Kind.SLIDE -> art.slide(canvas, p, now.switch(p.target), dp)
            Kind.PLAYER -> art.cap(canvas, p, holds.values.any { it.part === p }, dp)
            Kind.CARD -> art.card(canvas, p, dp)
        }
        if (showBindings) scene.parts.forEach { tags(canvas, it) }
    }

    private fun tags(canvas: Canvas, p: Part) {
        fun tag(target: Int, x: Float, y: Float, widest: Float) {
            val key = Native.bindingKey(target)
            val button = Native.bindingButton(target)
            val names = listOfNotNull(
                if (key != 0) Native.keysymName(key).replace("Keypad ", "KP ") else null,
                if (button >= 0) Native.padButtonName(button) else null)
            if (names.isNotEmpty()) art.tag(canvas, x, y, names.joinToString(" / "), dp, widest)
        }
        fun mine(action: Int) = Machine.target(p.player, action)
        val b = p.box
        when (p.kind) {
            Kind.STICK -> {
                tag(mine(Machine.UP), b.cx, b.y + 12 * dp, b.w)
                tag(mine(Machine.DOWN), b.cx, b.bottom - 12 * dp, b.w)
                tag(mine(Machine.LEFT), b.x + b.w * 0.2f, b.cy, b.w * 0.4f)
                tag(mine(Machine.RIGHT), b.right - b.w * 0.2f, b.cy, b.w * 0.4f)
            }
            Kind.BUTTONS -> if (p.one) tag(mine(Machine.ONE), b.cx, b.bottom - 12 * dp, b.w)
            else buttonBoxes(b).toList().forEachIndexed { i, k -> tag(mine(Machine.ONE + i), k.cx, k.bottom - 12 * dp, k.w) }
            Kind.SWITCH, Kind.SLIDE -> tag(p.target, b.cx, b.bottom - 4 * dp, b.w)
            Kind.PLAYER, Kind.CARD -> Unit
        }
    }

    private companion object { const val SHORTEST_MS = 60L }
}
