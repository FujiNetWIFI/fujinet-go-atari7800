package online.fujinet.go.atari7800.core

import android.view.Surface

/**
 * The native side: MAME's Atari 7800 with the FujiNet cartridge, the desktop's
 * session layer, the display and the audio device (app/src/main/cpp/jni_bridge.cpp,
 * and a7800session.h for what each call means). [create] comes first.
 */
object Native {
    init { System.loadLibrary("a7800") }

    // lifecycle (on the session's worker thread)
    external fun create(configDir: String, dataDir: String): Boolean
    external fun start(): Boolean
    external fun restart(): Boolean
    external fun stop()
    external fun isRunning(): Boolean
    external fun lastError(): String
    /** Plays the cartridge file at [path] in a power cycle; "" is CONFIG. */
    external fun insert(path: String): Boolean
    external fun powerCycle()
    /** Null when these bytes can be a cartridge, else why they cannot. */
    external fun cartProblem(image: ByteArray): String?
    /** The first cartridge image in the .7z at [path], or null. */
    external fun unpack(path: String): ByteArray?

    // the console; a setter starts another one when it must: on the worker thread
    external fun region(): Int
    external fun runningRegion(): Int
    external fun setRegion(region: Int)

    // the BIOSes and the High Score Cart's ROM
    external fun biosCount(): Int
    external fun biosTitle(i: Int): String
    external fun biosFile(i: Int): String
    external fun biosRegion(i: Int): Int
    external fun biosAvailable(i: Int): Boolean
    /** The BIOS a region's console starts with, or -1. */
    external fun bios(region: Int): Int
    external fun setBios(region: Int, i: Int)
    external fun hscAvailable(): Boolean
    external fun hscFile(): String
    external fun hsc(): Boolean
    external fun setHsc(on: Boolean)
    /** By size and CRC-32, whatever it is called. */
    external fun isRom(path: String): Boolean
    /** What was imported, or null. */
    external fun importRom(path: String): String?

    // the controller ports
    external fun portTypeName(type: Int): String?
    external fun portType(port: Int): Int
    external fun setPortType(port: Int, type: Int)
    /** The light gun at a place in the picture, 0 to 1 each way: outside of it is beside
     *  the screen. Bit 0 of [buttons] fires; bit 1 fires beside the screen. */
    external fun aim(x: Float, y: Float, buttons: Int)

    // picture and sound
    external fun setSurface(surface: Surface?)
    external fun setSurfaceSize(w: Int, h: Int)
    external fun setDisplayOptions(smooth: Boolean, aspect: Boolean)
    external fun setVisible(on: Boolean)
    external fun report(): String
    external fun frameCount(): Long
    /** 320 pixels wide. */
    external fun screenshot(): IntArray?
    external fun setVolume(percent: Int)
    /** Over the volume, and not saved: 0 while the app is out of sight. */
    external fun setGain(gain: Float)

    // settings
    external fun getInt(key: String, def: Int): Int
    external fun setInt(key: String, value: Int)
    external fun getStr(key: String, def: String): String
    external fun setStr(key: String, value: String)
    external fun flush()

    // input
    external fun press(target: Int, down: Boolean)
    /** Everything the screen and a remote hold for a player; see [online.fujinet.go.atari7800.Hands]. */
    external fun hold(player: Int, mask: Int)
    external fun releaseAll()
    /** Whether a gamepad's left stick is its D-pad too. */
    external fun setAnalog(on: Boolean)
    /** See jni_bridge.cpp and [Controls]. */
    external fun controls(out: IntArray)
    external fun key(keysym: Int, down: Boolean, ctrl: Boolean): Boolean
    external fun keysymFromEvdev(code: Int): Int
    external fun keysymName(keysym: Int): String
    external fun keyReserved(keysym: Int): Boolean

    // bindings
    external fun targetName(target: Int): String?
    external fun bindingKey(target: Int): Int
    external fun bindingButton(target: Int): Int
    external fun bindKey(target: Int, keysym: Int): String
    external fun bindButton(target: Int, button: Int): String
    external fun bindingClear(target: Int)
    external fun bindingsReset()
    external fun padButtonName(button: Int): String

    // gamepads
    external fun padAdded(device: Int, name: String, descriptor: String, mapped: Boolean)
    external fun padRemoved(device: Int)
    external fun padButton(device: Int, button: Int, down: Boolean)
    external fun padAxes(device: Int, axes: FloatArray)
    external fun padsRelease()
    external fun padCount(): Int
    external fun padName(i: Int): String
    external fun padAssign(i: Int, player: Int)
    external fun padAssignment(i: Int): Int
    external fun padPort(i: Int): Int
    external fun padEvent(): String
    external fun captureBegin()
    external fun captureCancel()
    external fun capturePoll(): Int

    /** Bit 0: Reboot to CONFIG. */
    external fun takeSysaction(): Int

    // FujiNet
    external fun fujinetRunning(): Boolean
    external fun fujinetExternal(): Boolean
    external fun fujinetEndpoint(): String
    external fun webUiUrl(): String
    external fun fujinetLog(): String
    external fun fujinetRestart(): Boolean
    external fun fujinetEnded(): Boolean
    external fun validHostPort(text: String): Boolean
}
