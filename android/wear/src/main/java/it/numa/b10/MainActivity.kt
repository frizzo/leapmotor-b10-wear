package it.numa.b10

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.material.Icon
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val fromTile = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent?.getStringExtra("cmd"))
        setContent { App(fromTile) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent.getStringExtra("cmd"))
    }

    private fun handle(cmd: String?) {
        if (cmd == "goto_car") gotoCar() else fromTile.value = cmd
    }

    /** Apre Google Maps sull'orologio con la posizione dell'auto, poi chiude l'app (usato dal riquadro). */
    private fun gotoCar() {
        CoroutineScope(Dispatchers.Main).launch {
            openCarInMaps(this@MainActivity)
            finish()
        }
    }
}

private val Green = Color(0xFF7BD88F)
private val GreenDark = Color(0xFF0E3A1C)
private val Blue = Color(0xFF8AB4F8)
private val BlueDark = Color(0xFF0B2A4F)
private val Pill = Color(0xFF173A53)
private val PillText = Color(0xFFCFE6FF)
private val Panel = Color(0xFF2B3038)
private val Warn = Color(0xFFFFB86B)

@Composable
fun App(fromTile: MutableState<String?>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(WatchRepo.cached(ctx)) }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }

    fun send(c: String) {
        busy = true
        msg = true to "Invio ${cmdName(c)}…"
        scope.launch {
            val r = WatchRepo.command(ctx, c)
            val o = runCatching { JSONObject(r) }.getOrNull()
            msg = (o?.optBoolean("ok", o.has("locked")) ?: false) to
                if (o != null && o.has("error")) o.optString("error") else if (o?.optBoolean("ok") == true || o?.has("locked") == true) "${cmdName(c)}: fatto" else "Errore"
            status = WatchRepo.cached(ctx)
            busy = false
        }
    }

    fun ask(c: String) {
        if (busy) return
        if (c in NEEDS_CONFIRM) confirm = c else send(c)
    }

    fun refresh() {
        if (busy) return
        busy = true
        msg = true to "Aggiorno…"
        scope.launch {
            val r = WatchRepo.status(ctx)
            status = WatchRepo.cached(ctx)
            val o = runCatching { JSONObject(r) }.getOrNull()
            msg = if (o != null && o.has("error")) false to o.optString("error") else null
            busy = false
        }
    }

    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(fromTile.value) {
        fromTile.value?.let { ask(it); fromTile.value = null }
    }

    MaterialTheme {
        val pending = confirm
        if (pending != null) {
            val blue = pending in NEEDS_CONFIRM
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(painterResource(CMD_ICONS.getValue(pending)), null, Modifier.size(30.dp), tint = if (blue) Blue else Green)
                Text(cmdName(pending), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                Text("Confermi?", fontSize = 12.sp, color = Color(0xFF9AA3AD), modifier = Modifier.padding(bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Button(onClick = { confirm = null }, colors = ButtonDefaults.buttonColors(backgroundColor = Panel, contentColor = Color.White)) { Text("✕") }
                    Button(onClick = { confirm = null; send(pending) }, colors = ButtonDefaults.buttonColors(backgroundColor = Green, contentColor = GreenDark)) { Text("✓") }
                }
            }
        } else {
            ScalingLazyColumn(
                state = rememberScalingLazyListState(), modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item { Header(status) }
                msg?.let { (ok, t) ->
                    item { Text(t, fontSize = 11.sp, color = if (ok) PillText else Warn, textAlign = TextAlign.Center) }
                }
                CMD_ORDER.chunked(2).forEach { row ->
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { c -> CmdButton(c, !busy, Modifier.weight(1f)) { ask(c) } }
                        }
                    }
                }
                item {
                    Chip(
                        onClick = { scope.launch { openCarInMaps(ctx) } },
                        icon = { Icon(painterResource(R.drawable.ic_navigate), null, Modifier.size(20.dp), tint = BlueDark) },
                        label = { Text("Vai all'auto", color = BlueDark, fontWeight = FontWeight.SemiBold) },
                        colors = ChipDefaults.chipColors(backgroundColor = Blue),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                }
                item {
                    Chip(
                        onClick = { refresh() }, enabled = !busy,
                        label = { Text("Aggiorna stato", color = PillText) },
                        colors = ChipDefaults.chipColors(backgroundColor = Pill),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                }
                item {
                    Text("B10 · v${BuildConfig.VERSION_NAME}", fontSize = 10.sp, color = Color(0xFF9AA3AD), modifier = Modifier.padding(bottom = 18.dp))
                }
            }
        }
    }
}

@Composable
private fun Header(s: JSONObject?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 10.dp)) {
        val locked = if (s != null) s.optBoolean("locked") else null
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                painterResource(if (locked == false) R.drawable.ic_lock_open else R.drawable.ic_lock), null, Modifier.size(20.dp),
                tint = if (locked == false) Warn else Green,
            )
            Text(
                when (locked) { true -> "Chiusa"; false -> "Aperta"; null -> "Sconosciuto" },
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        if (s != null) {
            val parts = buildList {
                if (s.has("range_km") && !s.isNull("range_km")) add("${s.optDouble("range_km").roundToInt()} km")
                if (s.has("soc") && !s.isNull("soc")) add("${s.optDouble("soc").roundToInt()}%")
                if (s.optBoolean("charging")) add("in carica")
            }
            if (parts.isNotEmpty()) Text(parts.joinToString(" · "), fontSize = 12.sp, color = PillText)
            val open = buildList {
                if (s.optBoolean("trunk_open")) add("baule aperto")
                if (s.optInt("doors_open") > 0) add("porte aperte")
            }
            if (open.isNotEmpty()) Text(open.joinToString(", "), fontSize = 11.sp, color = Warn)
            val up = s.optLong("updated_at", 0)
            if (up > 0) Text(agoText(up), fontSize = 10.sp, color = Color(0xFF9AA3AD))
        }
    }
}

@Composable
private fun CmdButton(c: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val blue = c in NEEDS_CONFIRM
    val bg = if (blue) Blue else Green
    val fg = if (blue) BlueDark else GreenDark
    Column(
        modifier.height(58.dp).clip(RoundedCornerShape(18.dp)).background(if (enabled) bg else Panel)
            .clickable(enabled = enabled, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(CMD_ICONS.getValue(c)), null, Modifier.size(22.dp), tint = if (enabled) fg else Color(0xFF9AA3AD))
        Text(
            cmdName(c), fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center,
            color = if (enabled) fg else Color(0xFF9AA3AD),
        )
    }
}

/** Navigazione a piedi in Google Maps (Wear) verso l'ultima posizione nota dell'auto; chiede lo stato al telefono se manca. */
suspend fun openCarInMaps(ctx: Context): Boolean {
    var s = WatchRepo.cached(ctx)
    if (s == null || !s.has("lat") || s.isNull("lat")) {
        Toast.makeText(ctx, "Cerco l'auto…", Toast.LENGTH_SHORT).show()
        WatchRepo.status(ctx)
        s = WatchRepo.cached(ctx)
    }
    if (s == null || s.isNull("lat") || s.isNull("lon")) {
        Toast.makeText(ctx, "Posizione dell'auto non disponibile", Toast.LENGTH_LONG).show()
        return false
    }
    val lat = s.optDouble("lat"); val lon = s.optDouble("lon")
    val tries = listOf(
        Uri.parse("google.navigation:q=$lat,$lon&mode=w"),
        Uri.parse("geo:$lat,$lon?q=$lat,$lon(B10)"),
    )
    for (u in tries) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, u).setPackage("com.google.android.apps.maps").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (e: Exception) { }
    }
    Toast.makeText(ctx, "Google Maps non disponibile", Toast.LENGTH_LONG).show()
    return false
}
