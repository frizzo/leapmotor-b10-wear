package it.numa.b10

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun SettingsScreen(modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(Bridge.url(ctx)) }
    var token by remember { mutableStateOf(Bridge.token(ctx)) }
    var saved by remember { mutableStateOf(true) }
    var test by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var watches by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        Wearable.getNodeClient(ctx).connectedNodes
            .addOnSuccessListener { n -> watches = if (n.isEmpty()) "Nessun orologio collegato" else n.joinToString { it.displayName } }
            .addOnFailureListener { watches = "Non disponibile" }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Impostazioni", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ponte di casa", fontWeight = FontWeight.SemiBold)
                Text(
                    "Serve Tailscale attivo sul telefono. L'indirizzo è quello del computer che ospita il ponte, es. http://100.x.y.z:8788.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    url, { url = it; saved = false }, label = { Text("Indirizzo") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    token, { token = it; saved = false }, label = { Text("Chiave") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                Button(
                    onClick = { Bridge.save(ctx, url, token); saved = true; test = null },
                    enabled = !saved, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                ) { Text(if (saved) "Salvato" else "Salva") }
                OutlinedButton(
                    onClick = {
                        Bridge.save(ctx, url, token); saved = true
                        testing = true; test = null
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { Bridge.status(ctx) }
                            val o = runCatching { JSONObject(r) }.getOrNull()
                            test = if (o != null && o.has("locked")) "✅ Connessione ok, auto ${if (o.optBoolean("locked")) "chiusa" else "aperta"}"
                            else "⚠️ " + (o?.optString("error") ?: "Risposta non valida")
                            testing = false
                        }
                    },
                    enabled = !testing && token.isNotBlank(), modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                ) { Text(if (testing) "Provo…" else "Prova la connessione") }
                test?.let { Text(it) }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Orologio", fontWeight = FontWeight.SemiBold)
                Text(watches ?: "Cerco…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "I comandi dell'orologio passano da questo telefono: deve essere acceso e vicino.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            "B10 Watch · telefono ${BuildConfig.VERSION_NAME}",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
