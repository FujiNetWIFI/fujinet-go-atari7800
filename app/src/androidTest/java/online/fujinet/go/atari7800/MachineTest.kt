package online.fujinet.go.atari7800

import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.cos
import kotlin.math.sin
import online.fujinet.go.atari7800.core.Controls
import online.fujinet.go.atari7800.core.Machine
import online.fujinet.go.atari7800.core.Native
import online.fujinet.go.atari7800.ui.ControlsView
import online.fujinet.go.atari7800.ui.Kind
import online.fujinet.go.atari7800.ui.RING
import online.fujinet.go.atari7800.ui.buttonBoxes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Fingers and keys, all the way to the machine. */
@RunWith(AndroidJUnit4::class)
class MachineTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: ControlsView
    // a TV has no touch controls, whatever it says about its screen
    private val touch = !inst.targetContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    private var player = 0

    @Before fun start() {
        inst.runOnMainSync { player = Prefs.player; Prefs.player = 0; Prefs.controls.on = true }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitFor("running") { Session.state.value == Session.State.RUNNING }
        Session.rebootToConfig()
        waitFor("CONFIG") { state().run { running && crc == 0 } }
        SystemClock.sleep(500)
        if (touch) waitFor("a controls view") {
            var found: ControlsView? = null
            scenario.onActivity { found = find(it.window.decorView) }
            found?.let { view = it }
            found != null && found!!.scene.parts.isNotEmpty()
        }
    }

    @After fun end() {
        inst.runOnMainSync { Prefs.player = player }
        scenario.close()
    }

    private fun find(v: View): ControlsView? = when (v) {
        is ControlsView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
        else -> null
    }

    private fun waitFor(what: String, ok: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 20_000
        while (!ok()) { assertTrue("no $what", SystemClock.uptimeMillis() < end); SystemClock.sleep(20) }
    }

    private fun state() = Controls().look()

    private fun part(kind: Kind, n: Int = 0) = view.scene.parts.filter { it.kind == kind }[n]
    private fun held(p: Int = 0) = state().pad(p)

    // ---- fingers ----
    private val fingers = sortedMapOf<Int, Pair<Float, Float>>()
    private var downAt = 0L

    private fun send(action: Int) {
        val ids = fingers.keys.toList()
        val at = IntArray(2)
        inst.runOnMainSync { view.getLocationOnScreen(at) }
        val props = ids.map { PointerProperties().apply { id = it; toolType = MotionEvent.TOOL_TYPE_FINGER } }.toTypedArray()
        val coords = ids.map { i -> PointerCoords().apply { x = fingers[i]!!.first + at[0]; y = fingers[i]!!.second + at[1]; pressure = 1f; size = 1f } }.toTypedArray()
        val e = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, ids.size, props, coords, 0, 0, 1f, 1f, 0, 0,
            android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
        inst.sendPointerSync(e)
        e.recycle()
    }
    private fun index(id: Int) = fingers.keys.indexOf(id) shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
    private fun down(id: Int, x: Float, y: Float) {
        if (fingers.isEmpty()) downAt = SystemClock.uptimeMillis()
        fingers[id] = x to y
        send(if (fingers.size == 1) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN or index(id))
    }
    private fun move(id: Int, x: Float, y: Float) { fingers[id] = x to y; send(MotionEvent.ACTION_MOVE) }
    private fun up(id: Int) {
        send(if (fingers.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP or index(id))
        fingers.remove(id)
    }

    private fun bit(action: Int) = 1 shl action

    @Test fun roundTheStickWithoutLifting() {
        assumeTrue(touch)
        val b = part(Kind.STICK).box
        fun at(deg: Double) = Math.toRadians(deg).let { b.cx + (sin(it) * b.w * 0.35f).toFloat() to b.cy - (cos(it) * b.h * 0.35f).toFloat() }
        down(0, at(0.0).first, at(0.0).second)
        val seen = arrayListOf(held())
        for (deg in 0..360 step 5) {
            at(deg.toDouble()).let { (x, y) -> move(0, x, y) }
            if (held() != seen.last()) seen += held()
        }
        assertEquals("all eight, and nothing between them", RING.toList() + RING[0], seen)
        move(0, b.cx, b.cy)
        assertEquals("the middle", 0, held())
        up(0)
    }

    @Test fun oneThumbHoldsBothButtonsWhileTheOtherSteers() {
        assumeTrue(touch)
        val pad = part(Kind.STICK).box
        val buttons = part(Kind.BUTTONS).box
        val (one, two) = buttonBoxes(buttons)
        val right = bit(Machine.RIGHT)
        down(0, pad.cx + pad.w * 0.35f, pad.cy)
        assertEquals(right, held())
        down(1, one.cx, one.cy)
        assertEquals(right or bit(Machine.ONE), held())
        move(1, buttons.cx, buttons.cy)
        assertEquals(right or bit(Machine.ONE) or bit(Machine.TWO), held())
        move(0, pad.cx - pad.w * 0.3f, pad.cy - pad.h * 0.3f)              // slides round: the buttons stay
        assertEquals(bit(Machine.LEFT) or bit(Machine.UP) or bit(Machine.ONE) or bit(Machine.TWO), held())
        move(1, two.cx, two.cy)
        assertEquals(bit(Machine.LEFT) or bit(Machine.UP) or bit(Machine.TWO), held())
        up(0)
        assertEquals(bit(Machine.TWO), held())
        up(1)
        assertEquals(0, held())
    }

    @Test fun twoFingersOnTheButtons() {
        assumeTrue(touch)
        val (one, two) = buttonBoxes(part(Kind.BUTTONS).box)
        down(0, one.cx, one.cy)
        down(1, two.cx, two.cy)
        assertEquals(bit(Machine.ONE) or bit(Machine.TWO), held())
        up(0)
        assertEquals(bit(Machine.TWO), held())
        up(1)
        assertEquals(0, held())
    }

    @Test fun bothPlayers() {
        assumeTrue(touch)
        for (p in 0..1) {
            inst.runOnMainSync { Prefs.player = p }
            waitFor("player $p") { view.scene.parts.any { it.kind == Kind.BUTTONS && it.player == p } }
            val b = buttonBoxes(part(Kind.BUTTONS).box).first
            down(0, b.cx, b.cy)
            assertEquals(bit(Machine.ONE), held(p))
            assertEquals(0, held(1 - p))
            up(0)
        }
    }

    @Test fun theConsolesSwitches() {
        assumeTrue(touch)
        for (p in view.scene.parts.filter { it.kind == Kind.SWITCH }) {
            down(0, p.box.cx, p.box.cy)
            assertTrue(p.label, state().switch(p.target))
            up(0)
            waitFor("${p.label} let go") { !state().switch(p.target) }
        }
        for (p in view.scene.parts.filter { it.kind == Kind.SLIDE }) for (turn in 0..1) {
            val was = state().switch(p.target)
            down(0, p.box.cx, p.box.cy)
            up(0)
            assertEquals("${p.label} flipped", !was, state().switch(p.target))
        }
    }

    @Test fun whatIsInThePorts() {
        assumeTrue(touch)
        try {
            for ((type, kinds) in listOf(Machine.JOY2600 to setOf(Kind.STICK, Kind.BUTTONS), Machine.LIGHT_GUN to setOf(Kind.CARD),
                Machine.NOTHING to setOf(Kind.CARD), Machine.PROLINE to setOf(Kind.STICK, Kind.BUTTONS))) {
                inst.runOnMainSync { Native.setPortType(0, type); Session.changed() }
                waitFor("port $type") { state().port(0) == type && state().gun == (type == Machine.LIGHT_GUN) &&
                    view.scene.parts.map { it.kind }.toSet() - setOf(Kind.PLAYER, Kind.SWITCH, Kind.SLIDE) == kinds &&
                    view.scene.parts.filter { it.kind == Kind.BUTTONS }.all { it.one == (type == Machine.JOY2600) } }
                if (type == Machine.JOY2600) {
                    val b = part(Kind.BUTTONS).box
                    down(0, b.cx, b.cy); assertEquals(bit(Machine.ONE), held()); up(0); assertEquals(0, held())
                }
            }
        } finally { inst.runOnMainSync { Native.setPortType(0, Machine.AUTO); Session.changed() } }
    }

    @Test fun aKeyboard() {
        fun key(action: Int, code: Int) = inst.sendKeySync(KeyEvent(action, code))
        for ((code, want) in listOf(KeyEvent.KEYCODE_DPAD_LEFT to (0 to Machine.LEFT), KeyEvent.KEYCODE_Z to (0 to Machine.ONE),
            KeyEvent.KEYCODE_X to (0 to Machine.TWO), KeyEvent.KEYCODE_I to (1 to Machine.UP), KeyEvent.KEYCODE_N to (1 to Machine.ONE))) {
            key(KeyEvent.ACTION_DOWN, code)
            waitFor("$want") { held(want.first) == bit(want.second) && held(1 - want.first) == 0 }
            key(KeyEvent.ACTION_UP, code)
            waitFor("nothing held") { held(want.first) == 0 }
        }
    }

    @Test fun bothTelevisions() {
        try {
            for ((region, lines, hz) in listOf(Triple(Machine.PAL, 260, 50), Triple(Machine.NTSC, 224, 60), Triple(Machine.PAL, 260, 50))) {
                Session.run { Native.setRegion(region) }
                waitFor("region $region") { Native.runningRegion() == region && state().lines == lines }
                val from = Native.frameCount()
                waitFor("its frames") { Native.frameCount() >= from + 60 }
                assertEquals(lines, Native.screenshot()!!.size / Machine.WIDTH)
                val start = Native.frameCount(); val t = SystemClock.uptimeMillis()
                SystemClock.sleep(3000)
                val rate = (Native.frameCount() - start) * 1000.0 / (SystemClock.uptimeMillis() - t)
                inst.sendStatus(0, android.os.Bundle().apply { putString("stream", "\nregion $region: %.2f frames a second\n".format(rate)) })
                assertTrue("$rate for $hz", rate > hz * 0.9 && rate < hz * 1.05)
            }
        } finally { Session.run { Native.setRegion(Machine.NTSC); Native.setRegion(0) };   // CONFIG stays with the last one
             waitFor("NTSC") { Native.runningRegion() == Machine.NTSC }; Native.flush() }
    }

    /** Each imported BIOS shows its logo, then CONFIG's cartridge. Needs them on the device. */
    @Test fun startsWithEachBios() {
        val there = (0 until Native.biosCount()).filter { Native.biosAvailable(it) }
        assumeTrue(there.isNotEmpty())
        try {
            for (i in there) {
                val region = Native.biosRegion(i)
                Session.run { Native.setBios(region, i); Native.setRegion(region) }
                waitFor("${Native.biosTitle(i)} chosen") { Native.runningRegion() == region && Native.bios(region) == i }
                val logo = Native.frameCount() + 90
                waitFor("frames") { Native.frameCount() >= logo }
                val at = Native.screenshot()!!.toSet().size
                val later = Native.frameCount() + 900
                waitFor("CONFIG") { Native.frameCount() >= later }
                val after = Native.screenshot()!!.toSet().size
                inst.sendStatus(0, android.os.Bundle().apply { putString("stream", "\n${Native.biosTitle(i)}: $at colours, then $after, link ${state().link}\n") })
                assertTrue("a picture", at > 1 && after > 1)
                Session.run { Native.setBios(region, -1) }
            }
        } finally { Session.run { Native.setRegion(Machine.NTSC); Native.setRegion(0) }; Native.flush() }
    }

    /** All of it off and on again, FujiNet too, in the same process. */
    @Test fun stoppingAndStarting() {
        for (turn in 1..5) {
            Session.restart()
            waitFor("start $turn") { Session.state.value == Session.State.RUNNING && Native.frameCount() > 30 }
            waitFor("its FujiNet, $turn") { state().link == 1 }
        }
    }

    /** As FujiNet's own web page asks for it. */
    @Test fun restartingFujiNetFromItsWebPage() {
        for (turn in 1..3) {
            waitFor("the link, $turn") { state().link == 1 }
            val from = Native.frameCount()
            // the page's server comes up after the cartridge's; it may not answer the restart
            waitFor("its web page, $turn") { runCatching { java.net.URL(Native.webUiUrl()).openStream().use { it.read() } }.isSuccess }
            kotlin.concurrent.thread { runCatching { java.net.URL(Native.webUiUrl() + "restart").openStream().use { it.readBytes() } } }
            waitFor("FujiNet gone, $turn") { state().link != 1 }
            waitFor("FujiNet back, $turn") { state().link == 1 }
            assertTrue("the console went on", Native.frameCount() > from)
        }
        SystemClock.sleep(5000)
        assertEquals("and it stays", 1, state().link)
    }

    @Test fun leavingLetsGo() {
        assumeTrue(touch)
        val pad = part(Kind.STICK).box
        down(0, pad.cx, pad.y + 10)
        assertEquals(bit(Machine.UP), held())
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        waitFor("the stick let go") { held() == 0 }
        assertTrue("the machine goes on", Native.isRunning())
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        fingers.clear()
    }
}
