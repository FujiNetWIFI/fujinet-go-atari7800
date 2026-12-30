package online.fujinet.go.atari7800.core

/** a7800session.h's numbers. */
object Machine {
    const val PLAYERS = 2
    const val WIDTH = 320                               // by 224 lines, or 260 on a PAL console

    // a joystick's contacts
    const val UP = 0
    const val DOWN = 1
    const val LEFT = 2
    const val RIGHT = 3
    const val ONE = 4
    const val TWO = 5
    const val PER_PLAYER = 6

    // the targets that keys and gamepad buttons are given to
    const val SELECT = 12
    const val RESET = 13
    const val PAUSE = 14
    const val LEFT_DIFF = 15
    const val RIGHT_DIFF = 16
    const val REBOOT_CONFIG = 17
    const val DEBUG_TARGET = 18                         // the desktop's debugger
    const val TARGETS = 19
    fun target(player: Int, action: Int) = player * PER_PLAYER + action

    // what a controller port has in it
    const val AUTO = 0
    const val PROLINE = 1
    const val JOY2600 = 2
    const val LIGHT_GUN = 3
    const val NOTHING = 4

    // the console
    const val NTSC = 1
    const val PAL = 2
}

/** What [Native.controls] fills in. */
class Controls {
    val v = IntArray(11)
    fun look() = apply { Native.controls(v) }

    fun pad(player: Int) = v[player]
    /** A console switch by its target: held, or for a difficulty switch at A. */
    fun switch(target: Int) = v[2] shr (target - Machine.SELECT) and 1 != 0
    val padGeneration get() = v[3]
    val running get() = v[4] != 0
    /** The running image's, however it was booted; 0 for CONFIG. */
    val crc get() = v[5]
    /** 1 up, 0 down, -1 not running. */
    val link get() = v[6]
    /** The controller in a port; never [Machine.AUTO]. */
    fun port(player: Int) = v[7 + player]
    val gun get() = v[9] != 0
    /** The picture's lines. */
    val lines get() = v[10]
}
