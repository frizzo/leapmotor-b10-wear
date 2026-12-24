package it.numa.b10

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun AutoScreen(modifier: Modifier, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(Bridge.cachedStatus(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val configured = Bridge.token(ctx).isNotBlank()

    fun call(label: String, block: () -> String) {
        busy = true
        msg = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { block() }
            status = Bridge.cachedStatus(ctx)
            val o = runCatching { JSONObject(r) }.getOrNull()
            msg = when {
                o == null -> false to "Risposta non valida"
                o.has("locked") -> true to "Stato aggiornato"
                o.optBoolean("ok") -> true to "$label: fatto"
                else -> false to o.optString("error", "Errore")
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        val stale = status == null || (System.currentTimeMillis() / 1000 - status!!.optLong("updated_at", 0)) > 120
        if (configured && stale) call("Stato") { Bridge.status(ctx) }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text("Leapmotor B10", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text("Comandi dell'auto", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (!configured) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Manca la chiave del ponte", fontWeight = FontWeight.SemiBold)
                    Text("Inseriscila nelle impostazioni per usare i comandi.")
                    Button(onOpenSettings) { Text("Apri impostazioni") }
                }
            }
        }

        StatusCard(status, busy, onRefresh = { call("Stato") { Bridge.status(ctx) } })

        Text("Comandi", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        CMD_ORDER.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { c ->
                    CommandButton(
                        c, enabled = configured && !busy, modifier = Modifier.weight(1f),
                    ) { if (c in NEEDS_CONFIRM) confirm = c else call(cmdName(c)) { Bridge.command(ctx, c) } }
                }
            }
        }
        Text(
            "I comandi con il bordo azzurro chiedono una conferma. Per il riquadro dell'orologio usa la scheda Riquadro.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Box(Modifier.fillMaxWidth().height(if (busy || msg != null) 56.dp else 0.dp)) {
            if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Text("Invio all'auto… può richiedere fino a un minuto")
            } else msg?.let { (ok, t) ->
                Text(
                    (if (ok) "✅ " else "⚠️ ") + t,
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Confermi?") },
            text = { Text(cmdName(c)) },
            confirmButton = { TextButton({ confirm = null; call(cmdName(c)) { Bridge.command(ctx, c) } }) { Text("Sì") } },
            dismissButton = { TextButton({ confirm = null }) { Text("No") } },
        )
    }
}

@Composable
private fun CommandButton(c: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val sensitive = c in NEEDS_CONFIRM
    val tint = if (sensitive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.height(76.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (enabled) tint.copy(alpha = if (sensitive) 0.9f else 0.35f) else MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (sensitive) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            contentColor = tint,
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(CMD_ICONS.getValue(c)), null, Modifier.size(24.dp))
            Text(cmdName(c), fontSize = 13.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun StatusCard(s: JSONObject?, busy: Boolean, onRefresh: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val locked = s?.optBoolean("locked")
                val ico = when (locked) { true -> R.drawable.ic_lock; false -> R.drawable.ic_lock_open; null -> R.drawable.ic_car }
                Icon(
                    painterResource(ico), null, Modifier.size(34.dp),
                    tint = if (locked == false) B10Colors.Warn else MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        when (locked) { true -> "Chiusa"; false -> "Aperta"; null -> "Stato sconosciuto" },
                        fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (s != null) "Aggiornato ${agoText(s.optLong("updated_at"))}" else "Tocca Aggiorna",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onRefresh, enabled = !busy) { Text("Aggiorna") }
            }
            if (s != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("Batteria", num(s, "soc", "%"), num(s, "range_km", " km"), Modifier.weight(1f))
                    Stat("Benzina", num(s, "fuel_pct", "%"), "totale " + num(s, "combined_range_km", " km"), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("Interno", num(s, "inside_temp", "°", 0), "esterno " + num(s, "outside_temp", "°", 0), Modifier.weight(1f))
                    Stat(
                        "Clima / ricarica",
                        if (s.optBoolean("climate_on")) "Clima on" else "Clima off",
                        if (s.optBoolean("charging")) "in carica" else "non in carica", Modifier.weight(1f),
                    )
                }
                val open = buildList {
                    if (s.optBoolean("trunk_open")) add("bagagliaio aperto")
                    if (s.optInt("doors_open") > 0) add("${s.optInt("doors_open")} porte aperte")
                    if (s.optBoolean("windows_open")) add("finestrini aperti")
                }
                if (open.isNotEmpty()) Text("⚠️ " + open.joinToString(", "), color = B10Colors.Warn, fontSize = 14.sp)
            }
        }
    }
}

private fun num(s: JSONObject, key: String, unit: String, decimals: Int = 0): String =
    if (s.has(key) && !s.isNull(key)) fmtNum(s.optDouble(key), decimals) + unit else "—"

@Composable
private fun Stat(title: String, value: String, sub: String, modifier: Modifier) {
    Column(
        modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

