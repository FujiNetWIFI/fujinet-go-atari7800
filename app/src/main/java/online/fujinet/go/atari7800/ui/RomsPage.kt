package online.fujinet.go.atari7800.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File
import online.fujinet.go.atari7800.Session
import online.fujinet.go.atari7800.core.Native

@Composable
fun RomsPage(ui: Ui) = Page(ui, "BIOS and High Score Cart", help = "bios-and-high-score-cart") {
    val changes by Session.changes.collectAsState()
    Text("The 7800 needs neither. They are copyrighted, so they do not come with the app; a copy of your own is known by what is in it.",
        Modifier.padding(horizontal = 14.dp, vertical = 4.dp), color = Dim)
    Item("Import…", "A file, several, or a zip such as MAME's a7800.zip", Icons.Default.FileOpen, first = true) { ui.closeAll(); ui.importRoms() }

    /** [without] stops the console using the file before it goes. */
    @Composable
    fun Rom(title: String, path: String, there: Boolean, without: () -> Unit) {
        val file = remember { File(path) }
        Item(title, if (there) "Imported" else "${file.name}: not imported", end = {
            if (there) IconButton({ Session.run { without(); file.delete(); Session.changed() } }) {
                Icon(Icons.Default.Delete, "Remove ${file.name}", tint = Dim)
            }
        })
    }
    for (i in 0 until Native.biosCount()) Rom(Native.biosTitle(i), Native.biosFile(i), remember(changes) { Native.biosAvailable(i) }) {
        val region = Native.biosRegion(i)
        if (Native.bios(region) == i) Native.setBios(region, -1)
    }
    Rom("High Score Cart", Native.hscFile(), remember(changes) { Native.hscAvailable() }) { if (Native.hsc()) Native.setHsc(false) }
}
