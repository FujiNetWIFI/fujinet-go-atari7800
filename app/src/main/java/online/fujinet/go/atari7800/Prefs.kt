package online.fujinet.go.atari7800

import kotlin.reflect.KProperty
import online.fujinet.go.atari7800.core.Native

/** Settings of this app's own, kept in the session's store beside the desktop's. */
class Flag(private val key: String, private val def: Boolean) {
    var on: Boolean
        get() = Native.getInt(key, if (def) 1 else 0) != 0
        set(v) { Native.setInt(key, if (v) 1 else 0); Session.changed() }
}

private class Number(val key: String, val def: Int, val range: IntRange) {
    operator fun getValue(o: Any, p: KProperty<*>) = Native.getInt(key, def).coerceIn(range)
    operator fun setValue(o: Any, p: KProperty<*>, v: Int) { Native.setInt(key, v); Session.changed() }
}

object Prefs {
    val controls = Flag("touch_controls", true)
    val haptics = Flag("touch_haptics", true)
    val swapSides = Flag("touch_swap_sides", false)
    val fullscreen = Flag("fullscreen", false)
    val showBindings = Flag("controllers_show_bindings", false)
    val soundBehind = Flag("sound_behind", false)

    /** The player whose joystick is on the screen; 2 is both, side by side on a tablet. */
    var player by Number("touch_player", 0, 0..2)
}
