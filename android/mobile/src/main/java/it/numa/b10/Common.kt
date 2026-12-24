package it.numa.b10

import org.json.JSONObject
import kotlin.math.roundToInt

object Paths {
    const val CMD = "/b10/cmd"
    const val STATUS = "/b10/status"
    const val RESULT = "/b10/result"
    const val STATUS_RESULT = "/b10/status-result"
    const val TILE_CONFIG = "/b10/tile"
}

val COMMANDS = listOf(
    "lock" to "🔒 Chiudi",
    "unlock" to "🔓 Apri",
    "open_trunk" to "Apri bagagliaio",
    "close_trunk" to "Chiudi bagagliaio",
    "find_car" to "📍 Trova auto",
    "quick_heat" to "🔥 Clima caldo",
    "quick_cool" to "❄️ Clima freddo",
    "ac_off" to "Spegni clima",
    "unlock_charger" to "🔌 Sblocca cavo",
)
val NEEDS_CONFIRM = setOf("unlock", "open_trunk", "unlock_charger")

/** Pulsanti del riquadro rapido: icona breve per ogni comando. */
val TILE_ICONS = mapOf(
    "lock" to "🔒", "unlock" to "🔓", "open_trunk" to "🧳↑", "close_trunk" to "🧳↓",
    "find_car" to "📍", "quick_heat" to "🔥", "quick_cool" to "❄️", "ac_off" to "🚫", "unlock_charger" to "🔌",
)
val DEFAULT_TILE = listOf("lock", "unlock", "open_trunk", "quick_heat")

fun label(c: String) = COMMANDS.firstOrNull { it.first == c }?.second ?: c

fun statusLine(s: JSONObject?): String {
    if (s == null) return "B10 · stato sconosciuto"
    val lock = if (s.optBoolean("locked")) "🔒 Chiusa" else "🔓 Aperta"
    val soc = if (s.has("soc") && !s.isNull("soc")) " · ${s.optDouble("soc").roundToInt()}%" else ""
    val trunk = if (s.optBoolean("trunk_open")) " · baule aperto" else ""
    return lock + soc + trunk
}

fun resultText(r: String): String {
    val o = runCatching { JSONObject(r) }.getOrNull() ?: return "Risposta non valida"
    if (o.has("locked")) return statusLine(o)
    return if (o.optBoolean("ok")) "✅ Fatto" else "⚠️ " + o.optString("error", "Errore")
}

/** Nome breve di ogni comando, senza emoji (le icone sono vettoriali). */
val CMD_NAMES = mapOf(
    "lock" to "Chiudi", "unlock" to "Apri", "open_trunk" to "Apri bagagliaio", "close_trunk" to "Chiudi bagagliaio",
    "find_car" to "Trova auto", "quick_heat" to "Clima caldo", "quick_cool" to "Clima freddo", "ac_off" to "Spegni clima", "unlock_charger" to "Sblocca cavo",
)
val CMD_ICONS = mapOf(
    "lock" to R.drawable.ic_lock, "unlock" to R.drawable.ic_lock_open,
    "open_trunk" to R.drawable.ic_trunk_open, "close_trunk" to R.drawable.ic_trunk_close,
    "find_car" to R.drawable.ic_place, "quick_heat" to R.drawable.ic_heat, "quick_cool" to R.drawable.ic_cool,
    "ac_off" to R.drawable.ic_ac_off, "unlock_charger" to R.drawable.ic_plug,
)
val CMD_ORDER = listOf("lock", "unlock", "open_trunk", "close_trunk", "find_car", "quick_heat", "quick_cool", "ac_off", "unlock_charger")
fun cmdName(c: String) = CMD_NAMES[c] ?: c

fun fmtNum(v: Double, decimals: Int = 0): String =
    if (decimals == 0) v.roundToInt().toString() else String.format(java.util.Locale.ITALY, "%.${decimals}f", v)

/** "adesso", "3 min fa", "2 h fa", "ieri"… a partire da un epoch in secondi o millisecondi. */
fun agoText(epoch: Long): String {
    val ms = if (epoch < 10_000_000_000L) epoch * 1000 else epoch
    val d = (System.currentTimeMillis() - ms) / 1000
    return when {
        d < 45 -> "adesso"
        d < 3600 -> "${(d / 60).coerceAtLeast(1)} min fa"
        d < 86400 -> "${d / 3600} h fa"
        else -> "${d / 86400} g fa"
    }
}
