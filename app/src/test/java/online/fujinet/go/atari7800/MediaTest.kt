package online.fujinet.go.atari7800

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaTest {
    @get:Rule val tmp = TemporaryFolder()
    private val problem = { b: ByteArray -> if (b.size <= 65536) null else "too big" }
    private fun cart(fill: Int, size: Int = 32768) = ByteArray(size) { fill.toByte() }
    private fun a78(fill: Int, size: Int = 32896) = cart(fill, size).also { "ATARI7800".toByteArray().copyInto(it, 1) }
    private fun zip(vararg files: Pair<String, ByteArray>): File = tmp.newFile("Game (World).zip").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> for ((n, b) in files) { z.putNextEntry(ZipEntry(n)); z.write(b) } }
    }
    private fun file(name: String, b: ByteArray) = tmp.newFile(name).apply { writeBytes(b) }

    @Test fun aPlainFileIsNamedByWhatItIs() {
        val c = Media.cartIn(file("game.BIN", cart(1)), problem)
        assertEquals("game.bin", c.name)
        assertArrayEquals(cart(1), c.image)
        assertEquals("headed.a78", Media.cartIn(file("headed.bin", a78(1)), problem).name)
        assertEquals("bare.bin", Media.cartIn(file("bare.a78", cart(1)), problem).name)
    }

    @Test fun theCartridgeInAZip() {
        val c = Media.cartIn(zip("readme.txt" to cart(9, 3000), "a/game.a78" to a78(2)), problem)
        assertEquals("Game (World).a78", c.name)
        assertArrayEquals(a78(2), c.image)
    }

    @Test fun aHeaderCountsWhateverTheName() =
        assertArrayEquals(a78(2), Media.cartIn(zip("readme.txt" to cart(9, 3000), "game.dat" to a78(2)), problem).image)

    @Test fun aSevenZip() {
        val f = file("Game.7z", byteArrayOf('7'.code.toByte(), 'z'.code.toByte(), 0, 0))
        val c = Media.cartIn(f, problem) { assertEquals(f.path, it); a78(6) }
        assertEquals("Game.a78", c.name)
        assertThrows(IllegalStateException::class.java) { Media.cartIn(f, problem) { null } }
        assertThrows(IllegalStateException::class.java) { Media.cartIn(f, problem) { cart(1, 70000) } }
    }

    @Test fun anOddOneWhenThereIsNoOther() =
        assertArrayEquals(cart(4), Media.cartIn(zip("odd" to cart(4)), problem).image)

    @Test fun aRefusedOneSaysWhy() {
        val e = assertThrows(IllegalStateException::class.java) { Media.cartIn(zip("notes.txt" to cart(1, 3000), "big.a78" to a78(5, 70000)), problem) }
        assertEquals("Game (World).zip: too big", e.message)
    }

    @Test fun whatIsNotOne() {
        assertThrows(IllegalStateException::class.java) { Media.cartIn(zip("tiny.a78" to cart(1, 100)), problem) }
        for ((name, size) in listOf("big.bin" to 70000, "huge.bin" to Media.MAX_CART + 1, "empty.bin" to 0))
            assertThrows(IllegalStateException::class.java) { Media.cartIn(file(name, cart(1, size)), problem) }
    }

    @Test fun keptUnderItsName() {
        val kept = Media.keepCart(file("Some Game.a78", a78(3)), tmp.newFolder("carts"), problem)
        assertEquals("Some Game.a78", kept.name)
        assertArrayEquals(a78(3), kept.readBytes())
    }

    @Test fun namesAreSafe() {
        assertEquals("passwd", Media.safeName("../../etc/passwd"))
        assertEquals("a_b", Media.safeName("a:b"))
        assertEquals("file", Media.safeName(".."))
    }
}
