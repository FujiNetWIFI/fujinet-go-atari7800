package online.fujinet.go.atari7800

import online.fujinet.go.atari7800.core.Machine
import online.fujinet.go.atari7800.ui.Box
import online.fujinet.go.atari7800.ui.Kind
import online.fujinet.go.atari7800.ui.Layout
import online.fujinet.go.atari7800.ui.LayoutOptions
import online.fujinet.go.atari7800.ui.RING
import online.fujinet.go.atari7800.ui.Scene
import online.fujinet.go.atari7800.ui.buttonBits
import online.fujinet.go.atari7800.ui.buttonBoxes
import online.fujinet.go.atari7800.ui.stickBits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private data class Device(val name: String, val w: Float, val h: Float, val dp: Float)
    private val devices = listOf(
        Device("phone", 1080f, 2140f, 2.625f), Device("phone on its side", 2300f, 1080f, 2.625f),
        Device("small phone", 720f, 1180f, 2f), Device("small phone on its side", 1280f, 670f, 2f),
        Device("cover screen", 1056f, 900f, 2.6f), Device("tablet", 1600f, 2400f, 2f),
        Device("tablet on its side", 2560f, 1500f, 2f), Device("split screen", 1080f, 1000f, 2.625f),
    )
    private fun roomy(d: Device) = Layout.roomy(d.w, d.h, d.dp)
    private fun all(test: (String, Device, LayoutOptions, Scene) -> Unit) {
        val pro = Machine.PROLINE; val old = Machine.JOY2600; val gun = Machine.LIGHT_GUN; val none = Machine.NOTHING
        for (d in devices) for (player in 0..2) for (ports in listOf(listOf(pro, pro), listOf(old, pro), listOf(gun, pro), listOf(none, old)))
            for (ratio in listOf(1.231f, 1.333f, 1.429f)) for (swap in listOf(true, false)) {
                val o = LayoutOptions(player, true, ports, ratio, swap)
                test("${d.name} $o", d, o, Layout.compute(d.w, d.h, d.dp, o))
            }
    }
    private fun Box.inside(o: Box) = x >= o.x - 1 && y >= o.y - 1 && right <= o.right + 1 && bottom <= o.bottom + 1
    private fun Box.meets(o: Box) = x < o.right - 1 && o.x < right - 1 && y < o.bottom - 1 && o.y < bottom - 1

    @Test fun everythingIsOnTheScreenAndApart() = all { name, d, _, s ->
        val screen = Box(0f, 0f, d.w, d.h)
        assertTrue(name, s.picture.inside(screen) && s.picture.w > 0)
        val menu = Box(d.w - 44 * d.dp, 0f, 44 * d.dp, 44 * d.dp)
        for (b in s.bodies) assertTrue("$name $b", b.box.inside(screen) && !b.box.meets(s.picture))
        for (p in s.parts) {
            assertTrue("$name $p", p.box.inside(screen) && p.box.w > 0 && p.box.h > 0 && p.box.inside(p.reach))
            assertTrue("$name $p on the picture", !p.reach.meets(s.picture))
            if (d.w > d.h) assertTrue("$name $p under the menu button", !p.reach.meets(menu))
        }
        for ((i, a) in s.parts.withIndex()) for (b in s.parts.drop(i + 1)) assertTrue("$name $a $b", !a.reach.meets(b.reach))
    }

    @Test fun everyControlIsThereAndAnswers() = all { name, d, o, s ->
        val players = if (o.player == Layout.BOTH) if (roomy(d)) listOf(0, 1) else listOf(1) else listOf(o.player)
        val (joysticks, others) = players.partition { o.ports[it] == Machine.PROLINE || o.ports[it] == Machine.JOY2600 }
        for (kind in listOf(Kind.STICK, Kind.BUTTONS)) assertEquals(name, joysticks, s.parts.filter { it.kind == kind }.map { it.player })
        assertEquals(name, others, s.parts.filter { it.kind == Kind.CARD }.map { it.player })
        for (p in s.parts.filter { it.kind == Kind.BUTTONS }) assertEquals(name, o.ports[p.player] == Machine.JOY2600, p.one)
        val switches = s.parts.filter { it.target >= 0 }.associate { it.target to it.label }
        assertEquals(name, mapOf(Machine.SELECT to "SELECT", Machine.RESET to "RESET", Machine.PAUSE to "PAUSE",
            Machine.LEFT_DIFF to "LEFT", Machine.RIGHT_DIFF to "RIGHT"), switches)
        assertEquals(name, 1, s.parts.count { it.kind == Kind.PLAYER })
        s.parts.forEachIndexed { i, p -> assertEquals("$name ${p.label}", i, s.hit(p.box.cx, p.box.cy)) }
    }

    @Test fun fingersFit() = all { name, d, _, s ->
        for (p in s.parts) {
            val (w, h) = when (p.kind) { Kind.STICK, Kind.CARD -> 100 to 100; Kind.BUTTONS -> (if (p.one) 46 else 100) to 46; else -> 40 to 34 }
            assertTrue("$name $p", p.box.w >= (w - 10) * d.dp && p.reach.w >= w * d.dp && p.reach.h >= h * d.dp)
        }
    }

    @Test fun withoutControlsThePictureHasItAll() {
        val s = Layout.compute(1920f, 1080f, 2f, LayoutOptions(controls = false))
        assertEquals(Box(0f, 0f, 1920f, 1080f), s.picture)
        assertTrue(s.parts.isEmpty())
    }

    @Test fun theStickHasEightWays() {
        val u = 1 shl Machine.UP; val d = 1 shl Machine.DOWN; val l = 1 shl Machine.LEFT; val r = 1 shl Machine.RIGHT
        assertEquals(0, stickBits(5f, 5f, 100f))
        assertEquals(u, stickBits(10f, -90f, 100f))
        assertEquals(u or r, stickBits(70f, -70f, 100f))
        assertEquals(r, stickBits(400f, 20f, 100f))
        assertEquals(d or r, stickBits(60f, 70f, 100f))
        assertEquals(d, stickBits(0f, 50f, 100f))
        assertEquals(d or l, stickBits(-70f, 70f, 100f))
        assertEquals(l, stickBits(-50f, 0f, 100f))
        assertEquals(u or l, stickBits(-70f, -60f, 100f))
    }

    @Test fun slidingRoundTheStickGoesThroughAllEightAndNeverLetsGo() {
        var held = 0
        val seen = ArrayList<Int>()
        for (deg in 0..360) {
            val a = Math.toRadians(deg.toDouble())
            held = stickBits((Math.sin(a) * 70).toFloat(), (-Math.cos(a) * 70).toFloat(), 100f, held)
            if (seen.lastOrNull() != held) seen += held
        }
        assertEquals(RING.toList() + RING[0], seen)
    }

    @Test fun aThumbBetweenTwoWaysDoesNotFlicker() {
        fun at(deg: Double, held: Int) = Math.toRadians(deg).let { stickBits((Math.sin(it) * 70).toFloat(), (-Math.cos(it) * 70).toFloat(), 100f, held) }
        var held = at(20.0, 0)
        val first = held
        for (i in 0..50) { held = at(22.5 + if (i % 2 == 0) 3 else -3, held); assertEquals(first, held) }
    }

    @Test fun oneThumbHoldsBothButtons() {
        val b = Box(100f, 50f, 225f, 100f)
        val one = 1 shl Machine.ONE; val two = 1 shl Machine.TWO
        val (first, second) = buttonBoxes(b)
        assertEquals(one, buttonBits(first.cx, b))
        assertEquals(two, buttonBits(second.cx, b))
        assertEquals(one or two, buttonBits(b.cx, b))
        // rolled across: 1, both, 2, and never neither
        var held = 0
        val seen = ArrayList<Int>()
        for (x in 0..400) { held = buttonBits(x.toFloat(), b, held); if (seen.lastOrNull() != held) seen += held }
        assertEquals(listOf(one, one or two, two), seen)
        // resting on the line between them
        val line = b.cx - 27f
        held = buttonBits(line - 1, b)
        val was = held
        for (i in 0..50) { held = buttonBits(line + if (i % 2 == 0) 3 else -3, b, held); assertEquals(was, held) }
    }
}
