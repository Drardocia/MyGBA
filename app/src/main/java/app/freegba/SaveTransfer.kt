package app.freegba

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Moves in-game saves (the normal "Save" inside a game, a .sav file) in and out of the app, for example
 * from MyBoy!. Save states (.ss*) are specific to each emulator and can't be moved.
 */
object SaveTransfer {
    /** Real GBA save sizes: tiny EEPROM, EEPROM, SRAM, Flash 512 Kbit, Flash 1 Mbit. Some emulators add a few bytes (clock data). */
    private val SIZES = longArrayOf(512, 8192, 32768, 65536, 131072)
    private const val EXTRA = 64L
    private const val MAX = 131072 + 64

    fun looksLikeSave(n: Long) = SIZES.any { n >= it && n <= it + EXTRA }

    fun hasSave(id: String): Boolean = Engine.saveFile(id).let { it.isFile && it.length() > 0 }

    /** Returns a message for the user. The file is only touched if every check passed. */
    fun importSave(ctx: Context, id: String, name: String, uri: Uri): String {
        if (Engine.loaded && Engine.gameId == id) return "“$name” is running. Exit the game first, then import its save."
        val data: ByteArray = try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX) return "That file is too big to be a GBA save, so nothing was changed. (Save states can't be imported, only in-game saves.)"
                }
                out.toByteArray()
            } ?: return "Couldn't open that file."
        } catch (e: Exception) {
            return "Couldn't read that file."
        }
        if (!looksLikeSave(data.size.toLong())) {
            return "That file is ${data.size} bytes, which isn't a GBA save size, so nothing was changed. (Save states can't be imported, only in-game saves.)"
        }
        if (data.all { it == 0.toByte() } || data.all { it == 0xFF.toByte() }) {
            return "That save file is empty (no game progress in it), so nothing was changed."
        }

        val dest = Engine.saveFile(id)
        try {
            if (dest.exists()) dest.copyTo(File(dest.path + ".bak"), overwrite = true)   // keep the old save just in case
            val tmp = File(dest.path + ".tmp")
            tmp.writeBytes(data)
            if (!tmp.renameTo(dest)) { dest.writeBytes(data); tmp.delete() }
        } catch (e: Exception) {
            return "Couldn't write the save: ${e.message ?: "storage error"}"
        }

        // The auto-save state also holds a copy of the game's save memory and would win on the next start.
        var setAside = false
        val auto = Engine.stateFile(id, 0)
        if (auto.exists()) {
            setAside = auto.renameTo(File(auto.path + ".bak"))
            Engine.thumbFile(id, 0).delete()
        }
        return buildString {
            append("Save imported for “$name”. ")
            if (setAside) append("Its auto-save state was set aside so the imported save is used. ")
            append("Start the game and load your save from inside it. Save states you made earlier in slots 1-9 still contain the old progress.")
        }
    }

    fun exportSave(ctx: Context, id: String, uri: Uri): String {
        val f = Engine.saveFile(id)
        if (!f.isFile) return "This game has no save file yet."
        return try {
            ctx.contentResolver.openOutputStream(uri, "wt")?.use { out -> f.inputStream().use { it.copyTo(out) } }
                ?: return "Couldn't write there."
            "Save exported (${f.length()} bytes)."
        } catch (e: Exception) {
            "Couldn't export: ${e.message ?: "storage error"}"
        }
    }
}
