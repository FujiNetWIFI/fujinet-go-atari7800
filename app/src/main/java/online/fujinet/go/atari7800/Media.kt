package online.fujinet.go.atari7800

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.WorkerThread
import java.io.File
import java.util.zip.ZipInputStream
import online.fujinet.go.atari7800.core.Native

/** Files the user picks: copied in, then used from there. */
object Media {
    private const val MAX = 64L * 1024 * 1024
    const val MAX_CART = 1024 * 1024 + 512              // the cartridge's memory, and an .a78's header
    private const val MIN_CART = 1024
    private val EXTENSIONS = listOf("a78", "bin", "rom")

    class Cart(val name: String, val image: ByteArray)

    private fun cartFolder(context: Context) = File(context.filesDir, "a7800/carts").apply { mkdirs() }

    /** Cartridges opened before, newest first. */
    fun carts(context: Context): List<File> =
        cartFolder(context).listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun remove(cart: File) { cart.delete() }

    fun openFile(context: Context, file: File) = play(keepCart(file, cartFolder(context)))

    /** Takes in a BIOS or the High Score Cart's ROM, or plays a cartridge. Any of
     *  them may be in a zip. */
    @WorkerThread
    fun open(context: Context, uri: Uri) = withCopy(context, uri) { copy ->
        val said = importRoms(copy)
        if (said != null) { Session.say(said); Session.changed() }
        else play(keepCart(copy, cartFolder(context)))
    }

    /** The BIOS page's: several files. */
    @WorkerThread
    fun openRoms(context: Context, uris: List<Uri>) {
        var got: String? = null
        var not = ""
        for (uri in uris) withCopy(context, uri) { copy ->
            importRoms(copy)?.let { got = it } ?: run { not = "${copy.name} is not a 7800 BIOS or the High Score Cart's ROM" }
        }
        Session.say(got ?: not)
        if (got != null) Session.changed()
    }

    /** What was imported, for the user, or null. A zip can hold several, such as
     *  MAME's. The first BIOS to come in for a console is not switched on: that is
     *  Settings' to do. */
    private fun importRoms(file: File): String? {
        fun one(f: File) = if (Native.isRom(f.path)) Native.importRom(f.path) else null
        if (!isZip(file)) return one(file)?.let { "$it was imported: switch it on in Settings" }
        val part = File(file.parentFile, "rom.part")
        val said = ArrayList<String>()
        for ((_, image) in zipped(file)) {
            part.writeBytes(image)
            one(part)?.let(said::add)
        }
        part.delete()
        return when (said.size) {
            0 -> null
            1 -> "${said[0]} was imported: switch it on in Settings"
            else -> "${said.size} files were imported: switch them on in Settings"
        }
    }

    /** Where files may be put from outside, for a device without a file picker. */
    fun dropFolder(context: Context): File? = context.getExternalFilesDir(null)

    /** Takes in what is in the drop folder: ROMs, and cartridges for the list or the SD. */
    @WorkerThread
    fun importLeft(context: Context, toSd: Boolean = false): Boolean {
        val folder = if (toSd) sdFolder(context) else cartFolder(context)
        val files = dropFolder(context)?.listFiles()?.filter { it.isFile }.orEmpty()
        var rom: String? = null
        var carts = 0
        for (file in files) {
            val said = importRoms(file)
            if (said != null) rom = said
            else if (runCatching { keepCart(file, folder) }.isSuccess) carts++
            else continue
            remove(file)                                // the app has its own copy now
        }
        if (rom != null) { Session.say(rom); Session.changed() }
        else if (carts > 0) { Session.say("$carts found: " + if (toSd) "on the SD host, for CONFIG to boot" else "under Cartridges"); Session.changed() }
        return rom != null || carts > 0
    }

    @WorkerThread
    fun play(cart: File) {
        cart.setLastModified(System.currentTimeMillis())
        Session.insertNow(cart.path)
    }

    /** Copies the cartridge that [file] is, or holds, into [folder]. */
    fun keepCart(file: File, folder: File, problem: (ByteArray) -> String? = Native::cartProblem): File {
        val cart = cartIn(file, problem)
        return File(folder, safeName(cart.name)).apply { writeBytes(cart.image) }
    }

    /** What the cartridge cannot run is refused here, before it is played. From
     *  a zip: the first file named like a cartridge, or else the first that
     *  could be one. */
    fun cartIn(file: File, problem: (ByteArray) -> String?, unpack: (String) -> ByteArray? = { Native.unpack(it) }): Cart {
        // by what it starts with: a header makes it an .a78 whatever it was called
        fun named(image: ByteArray) = file.nameWithoutExtension + if (hasHeader(image)) ".a78" else ".bin"
        fun whole(image: ByteArray): Cart {
            problem(image)?.let { error("${file.name}: $it") }
            return Cart(named(image), image)
        }
        if (is7z(file)) return whole(unpack(file.path) ?: error("There is no Atari 7800 cartridge in ${file.name}"))
        if (!isZip(file)) {
            check(file.length() in MIN_CART..MAX_CART) { "${file.name} is not an Atari 7800 cartridge" }
            return whole(file.readBytes())
        }
        val all = zipped(file).filter { it.second.size >= MIN_CART }
        fun looksIt(name: String, image: ByteArray) = hasHeader(image) || name.substringAfterLast('.').lowercase() in EXTENSIONS
        val could = all.filter { problem(it.second) == null }
        val image = (could.firstOrNull { looksIt(it.first, it.second) } ?: could.firstOrNull())?.second
        // say why a cartridge that is there cannot be played
        if (image == null || !could.any { looksIt(it.first, it.second) })
            all.firstOrNull { looksIt(it.first, it.second) }?.let { bad -> problem(bad.second)?.let { error("${file.name}: $it") } }
        return Cart(named(image ?: error("There is no Atari 7800 cartridge in ${file.name}")), image)
    }

    /** The .a78 header: a version, then this name. */
    private fun hasHeader(image: ByteArray) = image.size > 128 && String(image, 1, 9, Charsets.ISO_8859_1) == "ATARI7800"

    private fun is7z(file: File) = file.inputStream().use { it.read() == '7'.code && it.read() == 'z'.code }
    private fun isZip(file: File) = file.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }

    /** What a zip holds, but for what is too big to be a cartridge. */
    private fun zipped(file: File): List<Pair<String, ByteArray>> = buildList {
        ZipInputStream(file.inputStream()).use { entries ->
            while (size < 100) {
                val entry = entries.nextEntry ?: break
                if (!entry.isDirectory) entries.readAtMost(MAX_CART)?.let { add(entry.name to it) }
            }
        }
    }

    private fun ZipInputStream.readAtMost(max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(buffer, 0, n)
        }
    }

    private fun sdFolder(context: Context) = File(context.filesDir, "a7800/fujinet/SD").apply { mkdirs() }

    @WorkerThread
    fun importToSd(context: Context, uri: Uri) = withCopy(context, uri) { copy ->
        // CONFIG boots images, not zips
        val image = keepCart(copy, sdFolder(context))
        Session.say("${image.name} is on the SD host: boot it from CONFIG")
    }

    private inline fun withCopy(context: Context, uri: Uri, use: (File) -> Unit) {
        val dir = File(context.cacheDir, "picked").apply { deleteRecursively(); mkdirs() }
        try {
            val copy = File(dir, name(context, uri))
            val input = context.contentResolver.openInputStream(uri) ?: error("The file could not be read")
            input.use { from ->
                copy.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= MAX) { "The file is too large" }
                        to.write(buffer, 0, n)
                    }
                }
            }
            use(copy)
        } finally {
            dir.deleteRecursively()
        }
    }

    // The provider names the file: keep only what a name may hold.
    private fun name(context: Context, uri: Uri): String {
        val given = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "file"
        return safeName(given)
    }

    fun safeName(given: String): String =
        given.substringAfterLast('/').replace(Regex("""[\\:*?"<>|\u0000-\u001f]"""), "_").trimStart('.').ifBlank { "file" }.takeLast(120)
}
