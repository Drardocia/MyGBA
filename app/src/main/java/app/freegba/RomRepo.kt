package app.freegba

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The game library. The user picks ONE folder; we list every .gba/.agb inside it (and sub-folders).
 * A game is copied into app storage the first time it is played, because the emulator needs a real file.
 */
object RomRepo {
    class Rom(val name: String, val uri: String?, val size: Long, val modified: Long, val localPath: String? = null) {
        val id: String get() = name.substringBeforeLast('.')
    }

    val roms = mutableStateListOf<Rom>()
    var scanning by mutableStateOf(false)

    private lateinit var ctx: Context
    private val main = Handler(Looper.getMainLooper())
    private val cacheFile get() = File(ctx.filesDir, "library.json")

    fun init(c: Context) {
        ctx = c.applicationContext
        loadCache()
        if (Settings.romFolder.value.isNotBlank()) rescan() else rescanLocalOnly()
    }

    fun folderLabel(): String? {
        val s = Settings.romFolder.value
        if (s.isBlank()) return null
        return try {
            val id = DocumentsContract.getTreeDocumentId(Uri.parse(s))
            val path = id.substringAfter(':', id)
            if (path.isBlank()) "Internal storage" else path
        } catch (e: Exception) { s }
    }

    fun setFolder(uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) { /* some providers don't offer persistable grants */ }
        Settings.romFolder.set(uri.toString())
        roms.clear()
        rescan()
    }

    /** "Remove folder": stop listing it. Never touches the games in it, nor any saves or save states. */
    fun forgetFolder() {
        val old = Settings.romFolder.value
        if (old.isNotBlank()) {
            try {
                ctx.contentResolver.releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) { /* it may not have been persisted: nothing to release */ }
        }
        Settings.romFolder.set("")
        // Cached copies of folder games are just copies: free the space (but never the game being played).
        Engine.romsDir.listFiles()?.forEach { if (it.name != Engine.gameId + ".gba") it.delete() }
        rescanLocalOnly()
    }

    /** Deletes a game that was added with "Open a single file". Saves and save states are kept. */
    fun removeImported(rom: Rom): Boolean {
        if (rom.uri != null) return false                              // folder games live in the user's folder
        if (Engine.loaded && Engine.gameId == rom.id) return false     // not while it is running
        val f = rom.localPath?.let { File(it) } ?: return false
        val ok = !f.exists() || f.delete()
        if (ok) { roms.remove(rom); saveCache() }
        return ok
    }

    private fun localOnly(): List<Rom> =
        (Engine.importsDir.listFiles() ?: emptyArray()).filter { it.isFile && it.extension.lowercase() in EXT }
            .map { Rom(it.name, null, it.length(), it.lastModified(), it.path) }

    private fun rescanLocalOnly() {
        val l = localOnly()
        main.post { roms.clear(); roms.addAll(l); saveCache() }
    }

    fun rescan() {
        val folder = Settings.romFolder.value
        if (folder.isBlank()) { rescanLocalOnly(); return }
        if (scanning) return
        scanning = true
        Thread {
            val found = try { scan(Uri.parse(folder)) } catch (e: Exception) { emptyList() }
            val merged = (found + localOnly()).distinctBy { it.name.lowercase() }
            main.post {
                if (Settings.romFolder.value != folder) { scanning = false; return@post }   // folder was removed/changed meanwhile
                // If the folder can't be read any more, keep showing what we had instead of wiping the list.
                if (found.isNotEmpty() || roms.isEmpty()) { roms.clear(); roms.addAll(merged); saveCache() }
                scanning = false
            }
        }.start()
    }

    private val EXT = setOf("gba", "agb")

    private fun scan(tree: Uri): List<Rom> {
        val out = ArrayList<Rom>()
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        fun walk(parentId: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            ctx.contentResolver.query(children, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < 4) walk(id, depth + 1)
                    } else if (name.substringAfterLast('.', "").lowercase() in EXT) {
                        out.add(Rom(name, DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), c.getLong(3), c.getLong(4)))
                    }
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return out
    }

    /** Returns a real file the emulator can open (copying out of the folder the first time). */
    fun resolve(rom: Rom): File? {
        if (rom.uri == null) return rom.localPath?.let { File(it) }?.takeIf { it.exists() }
        val dest = File(Engine.romsDir, "${rom.id}.gba")
        if (dest.exists() && (rom.size <= 0 || dest.length() == rom.size)) return dest
        return try {
            val tmp = File(dest.path + ".part")
            val input = ctx.contentResolver.openInputStream(Uri.parse(rom.uri)) ?: return null
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
            if (tmp.length() < 1024 || tmp.length() > 40L * 1024 * 1024) { tmp.delete(); return null }
            dest.delete()
            if (tmp.renameTo(dest)) dest else null
        } catch (e: Exception) { null }
    }

    // ---- recently played ----
    fun markPlayed(id: String) {
        val o = try { JSONObject(Settings.recentJson.value) } catch (e: Exception) { JSONObject() }
        o.put(id, System.currentTimeMillis())
        main.post { Settings.recentJson.set(o.toString()) }
    }

    fun playedMap(json: String): Map<String, Long> = try {
        val o = JSONObject(json)
        o.keys().asSequence().associateWith { o.getLong(it) }
    } catch (e: Exception) { emptyMap() }

    // ---- cache so the list shows instantly on start ----
    private fun saveCache() {
        try {
            val arr = JSONArray()
            roms.forEach {
                arr.put(JSONObject().put("n", it.name).put("u", it.uri ?: JSONObject.NULL).put("s", it.size)
                    .put("m", it.modified).put("p", it.localPath ?: JSONObject.NULL))
            }
            cacheFile.writeText(arr.toString())
        } catch (e: Exception) { }
    }

    private fun loadCache() {
        try {
            if (!cacheFile.exists()) return
            val arr = JSONArray(cacheFile.readText())
            val list = ArrayList<Rom>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Rom(o.getString("n"), if (o.isNull("u")) null else o.getString("u"), o.getLong("s"), o.getLong("m"),
                    if (o.isNull("p")) null else o.getString("p")))
            }
            roms.clear(); roms.addAll(list)
        } catch (e: Exception) { }
    }
}
