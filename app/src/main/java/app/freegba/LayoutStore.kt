package app.freegba

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** Everything that can be moved/resized in the layout editor. */
enum class El(val label: String) {
    SCREEN("Screen"), DPAD("D-pad"), A("A"), B("B"), L("L"), R("R"),
    SELECT("Select"), START("Start"), MENU("Menu"),
}

/**
 * x, y = centre of the element as a fraction (0..1) of the play area.
 * s = size multiplier for buttons; for the SCREEN it is the WIDTH as a fraction of the play area width.
 * sy = vertical stretch of the SCREEN relative to the real 3:2 shape (1 = normal, 1.4 = taller).
 */
data class Place(val x: Float, val y: Float, val s: Float, val sy: Float = 1f)

/** Separate layouts for portrait and landscape. null = use the built-in default for this screen size. */
object LayoutStore {
    var portrait by mutableStateOf<Map<El, Place>?>(null)
    var landscape by mutableStateOf<Map<El, Place>?>(null)

    /** Buttons the user removed in the layout editor (per orientation). */
    var hiddenP by mutableStateOf<Set<El>>(emptySet())
    var hiddenL by mutableStateOf<Set<El>>(emptySet())

    fun init() {
        portrait = parse(Settings.layoutPortrait.value)
        landscape = parse(Settings.layoutLandscape.value)
        hiddenP = parseHidden(Settings.hiddenPortrait.value)
        hiddenL = parseHidden(Settings.hiddenLandscape.value)
    }

    fun hidden(land: Boolean): Set<El> = if (land) hiddenL else hiddenP

    /** The screen and the Menu button must stay: without them you couldn't see the game or open the menu. */
    fun canRemove(el: El): Boolean = el != El.SCREEN && el != El.MENU

    fun setHidden(land: Boolean, el: El, hide: Boolean) {
        if (hide && !canRemove(el)) return
        val s = if (hide) hidden(land) + el else hidden(land) - el
        if (land) hiddenL = s else hiddenP = s
        (if (land) Settings.hiddenLandscape else Settings.hiddenPortrait).set(s.joinToString(",") { it.name })
    }

    private fun parseHidden(s: String): Set<El> =
        s.split(',').mapNotNull { n -> El.values().firstOrNull { it.name == n } }.filter { canRemove(it) }.toSet()

    /** Untouched size of each element in dp at multiplier 1. */
    fun baseSize(el: El): Pair<Float, Float> = when (el) {
        El.DPAD -> 166f to 166f   // touch area; the drawn cross is a bit smaller so you can slide past its edge
        El.A, El.B -> 68f to 68f
        El.L, El.R -> 104f to 44f
        El.SELECT, El.START -> 86f to 34f
        El.MENU -> 52f to 38f      // icon only
        El.SCREEN -> 240f to 160f
    }

    /** Within this distance (fraction of the width) of the middle, an element snaps to the exact middle. */
    const val SNAP = 0.03f

    /** Half the element's width and height as fractions of the play area (cw, ch are in dp). */
    fun half(el: El, p: Place, cw: Float, ch: Float): Pair<Float, Float> {
        val w: Float
        val h: Float
        if (el == El.SCREEN) {
            w = cw * p.s
            h = w * (2f / 3f) * p.sy
        } else {
            val b = baseSize(el)
            w = b.first * p.s
            h = b.second * p.s
        }
        return (w / cw / 2f) to (h / ch / 2f)
    }

    /** Keeps an element fully inside the play area (centred on an axis where it is bigger than the area). */
    fun clamp(el: El, p: Place, cw: Float, ch: Float): Place {
        val (hx, hy) = half(el, p, cw, ch)
        val x = if (hx >= 0.5f) 0.5f else p.x.coerceIn(hx, 1f - hx)
        val y = if (hy >= 0.5f) 0.5f else p.y.coerceIn(hy, 1f - hy)
        return p.copy(x = x, y = y)
    }

    fun snapX(x: Float): Float = if (abs(x - 0.5f) < SNAP) 0.5f else x

    fun defaults(land: Boolean, cw: Float, ch: Float): Map<El, Place> {
        if (!land) {
            val screenH = cw * 2f / 3f
            val rh = (ch - screenH).coerceAtLeast(200f)
            fun fy(f: Float) = ((screenH + f * rh) / ch).coerceIn(0f, 1f)
            return mapOf(
                El.SCREEN to Place(0.5f, (screenH / 2f) / ch, 1f, 1f),
                El.L to Place(0.2f, fy(0.07f), 1f), El.R to Place(0.8f, fy(0.07f), 1f),
                El.MENU to Place(0.5f, fy(0.07f), 1f),
                El.DPAD to Place(0.27f, fy(0.36f), 1f),
                El.A to Place(0.86f, fy(0.30f), 1f), El.B to Place(0.68f, fy(0.41f), 1f),
                El.SELECT to Place(0.36f, fy(0.88f), 1f), El.START to Place(0.64f, fy(0.88f), 1f),
            )
        }
        var sw = ch * 1.5f
        if (sw > cw) sw = cw
        return mapOf(
            El.SCREEN to Place(0.5f, 0.5f, sw / cw, 1f),
            El.L to Place(0.09f, 0.12f, 0.9f), El.R to Place(0.91f, 0.12f, 0.9f),
            El.MENU to Place(0.5f, 0.07f, 0.9f),
            El.DPAD to Place(0.11f, 0.64f, 0.9f),
            El.A to Place(0.92f, 0.52f, 0.95f), El.B to Place(0.84f, 0.70f, 0.95f),
            El.SELECT to Place(0.10f, 0.92f, 0.9f), El.START to Place(0.90f, 0.92f, 0.9f),
        )
    }

    /** Saved layout merged over the defaults (so new elements always have a place). */
    fun get(land: Boolean, cw: Float, ch: Float): Map<El, Place> {
        val saved = if (land) landscape else portrait
        val d = defaults(land, cw, ch)
        return if (saved == null) d else d + saved
    }

    fun update(land: Boolean, cw: Float, ch: Float, el: El, p: Place) {
        val m = get(land, cw, ch).toMutableMap()
        m[el] = p
        if (land) landscape = m else portrait = m
    }

    fun persist(land: Boolean) {
        val m = (if (land) landscape else portrait) ?: return
        (if (land) Settings.layoutLandscape else Settings.layoutPortrait).set(encode(m))
    }

    fun reset(land: Boolean) {
        if (land) { landscape = null; Settings.layoutLandscape.set(""); hiddenL = emptySet(); Settings.hiddenLandscape.set("") }
        else { portrait = null; Settings.layoutPortrait.set(""); hiddenP = emptySet(); Settings.hiddenPortrait.set("") }
    }

    fun resetAll() { reset(true); reset(false) }

    private fun parse(s: String): Map<El, Place>? {
        if (s.isBlank()) return null
        return try {
            val o = JSONObject(s)
            val m = HashMap<El, Place>()
            El.values().forEach { e ->
                o.optJSONArray(e.name)?.let { a ->
                    m[e] = Place(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat())
                }
            }
            m
        } catch (e: Exception) { null }
    }

    private fun encode(m: Map<El, Place>): String {
        val o = JSONObject()
        m.forEach { (k, p) ->
            o.put(k.name, JSONArray().put(p.x.toDouble()).put(p.y.toDouble()).put(p.s.toDouble()).put(p.sy.toDouble()))
        }
        return o.toString()
    }
}
