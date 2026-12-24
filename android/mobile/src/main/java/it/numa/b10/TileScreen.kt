package it.numa.b10

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable

private const val SLOTS = 4

/** Comandi supportati dal riquadro dell'orologio (tutti, dato che l'orologio li conosce). */
private val TILE_CMDS = CMD_ORDER.filter { it in TILE_ICONS }

/** Configurazione del riquadro rapido dell'orologio: 4 posizioni, ognuna con un comando. */
@Composable
fun TileScreen(modifier: Modifier) {
    val ctx = LocalContext.current
    val slots = remember {
        mutableStateListOf<String>().apply {
            addAll(Bridge.tileButtons(ctx).take(SLOTS))
            val spare = TILE_CMDS.filter { it !in this }.iterator()
            while (size < SLOTS && spare.hasNext()) add(spare.next())
        }
    }
    var selected by remember { mutableStateOf(0) }
    var info by remember { mutableStateOf<String?>(null) }

    fun assign(cmd: String) {
        val other = slots.indexOf(cmd)
        if (other >= 0 && other != selected) slots[other] = slots[selected] // scambio, niente doppioni
        slots[selected] = cmd
        info = null
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text("Riquadro dell'orologio", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Scegli i 4 pulsanti che compaiono nel riquadro rapido.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("1 · Tocca una posizione", fontWeight = FontWeight.SemiBold)
                for (r in 0 until 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in 0 until 2) {
                        val i = r * 2 + c
                        val cmd = slots[i]
                        val blue = cmd in NEEDS_CONFIRM
                        val bg = if (blue) B10Colors.Blue else B10Colors.Green
                        val fg = if (blue) B10Colors.BlueDark else B10Colors.GreenDark
                        Box(
                            Modifier.weight(1f).aspectRatio(1.7f).clip(RoundedCornerShape(20.dp)).background(bg)
                                .then(if (i == selected) Modifier.border(3.dp, Color.White, RoundedCornerShape(20.dp)) else Modifier)
                                .clickable { selected = i; info = null }
                                .padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(CMD_ICONS.getValue(cmd)), null, Modifier.size(28.dp), tint = fg)
                                Text(cmdName(cmd), color = fg, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1)
                            }
                        }
                    }
                }
                Text(
                    "Verde: esegue subito. Azzurro: l'orologio chiede conferma.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            "2 · Scegli il comando per la posizione ${selected + 1}",
            fontWeight = FontWeight.SemiBold,
        )
        TILE_CMDS.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { c ->
                    val active = slots[selected] == c
                    val used = c in slots
                    val tint = if (c in NEEDS_CONFIRM) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    Row(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                            .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { assign(c) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(painterResource(CMD_ICONS.getValue(c)), null, Modifier.size(22.dp), tint = tint)
                        Text(
                            cmdName(c), fontSize = 13.sp, maxLines = 1,
                            color = if (used) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                Bridge.saveTileButtons(ctx, slots.toList())
                val req = PutDataMapRequest.create(Paths.TILE_CONFIG).apply {
                    dataMap.putStringArrayList("buttons", ArrayList(slots))
                    dataMap.putLong("ts", System.currentTimeMillis()) // forza l'evento anche con scelta invariata
                }.asPutDataRequest().setUrgent()
                Wearable.getDataClient(ctx).putDataItem(req)
                    .addOnSuccessListener { info = "✅ Inviato all'orologio" }
                    .addOnFailureListener { info = "⚠️ Orologio non raggiungibile" }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text("Invia all'orologio", modifier = Modifier.padding(vertical = 6.dp)) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
