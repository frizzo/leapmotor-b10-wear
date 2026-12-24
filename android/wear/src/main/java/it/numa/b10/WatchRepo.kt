package it.numa.b10

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Parla con l'app del telefono via Bluetooth (Data Layer). Il telefono parla con il ponte. */
object WatchRepo {
    private const val PREFS = "b10w"

    fun cached(ctx: Context): JSONObject? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("status", null)
            ?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun cachedAgeMs(ctx: Context): Long =
        System.currentTimeMillis() - ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("at", 0)

    fun saveStatus(ctx: Context, json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val st = when {
            o.has("locked") -> o
            o.has("status") -> o.optJSONObject("status")
            else -> null
        } ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("status", st.toString()).putLong("at", System.currentTimeMillis())
            .remove("refreshing").apply()
        refreshSurfaces(ctx)
    }

    /**
     * Il riquadro riceve sempre l'ultimo pulsante toccato (`lastClickableId`), anche quando viene ridisegnato
     * da solo. Per distinguere un tocco nuovo da un ridisegno ogni disegno dà al pulsante "Aggiorna" un id
     * diverso (`refresh-N`) e qui ricordiamo l'ultimo id già gestito.
     */
    fun nextTileSeq(ctx: Context): Long {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = p.getLong("seq", 0) + 1
        p.edit().putLong("seq", n).apply()
        return n
    }

    fun isNewRefreshTap(ctx: Context, clickableId: String): Boolean {
        if (!clickableId.startsWith("refresh-")) return false
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString("lastTap", null) == clickableId) return false
        p.edit().putString("lastTap", clickableId).apply()
        return true
    }

    fun markRefreshing(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("refreshing", System.currentTimeMillis()).apply()
    }

    /** "Aggiorno…" resta visibile solo finché aspettiamo la risposta (max 12 s), poi torna "Aggiorna". */
    fun isRefreshing(ctx: Context): Boolean =
        System.currentTimeMillis() - ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("refreshing", 0) < 12_000L

    fun tileButtons(ctx: Context): List<String> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tile", null)
            ?.split(",")?.filter { it in TILE_ICONS }?.takeIf { it.isNotEmpty() } ?: DEFAULT_TILE

    fun saveTileButtons(ctx: Context, buttons: List<String>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("tile", buttons.filter { it in TILE_ICONS }.take(4).joinToString(",")).apply()
        refreshSurfaces(ctx)
    }

    fun refreshSurfaces(ctx: Context) {
        runCatching { TileService.getUpdater(ctx).requestUpdate(B10TileService::class.java) }
        runCatching {
            ComplicationDataSourceUpdateRequester.create(ctx, ComponentName(ctx, B10ComplicationService::class.java))
                .requestUpdateAll()
        }
    }

    private suspend fun phoneNode(ctx: Context): String? {
        val nodes = Wearable.getNodeClient(ctx).connectedNodes.await()
        return (nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull())?.id
    }

    private fun err(msg: String) = JSONObject().put("ok", false).put("error", msg).toString()

    suspend fun request(ctx: Context, path: String, payload: ByteArray, replyPath: String, timeoutMs: Long): String {
        val node = try { phoneNode(ctx) } catch (e: Exception) { null } ?: return err("Telefono non collegato")
        val mc = Wearable.getMessageClient(ctx)
        val reply = CompletableDeferred<String>()
        val listener = MessageClient.OnMessageReceivedListener { e ->
            if (e.path == replyPath) reply.complete(String(e.data))
        }
        return try {
            mc.addListener(listener).await()
            mc.sendMessage(node, path, payload).await()
            val r = withTimeoutOrNull(timeoutMs) { reply.await() } ?: err("Nessuna risposta dal telefono")
            saveStatus(ctx, r)
            r
        } catch (e: Exception) {
            err("Errore: ${e.message}")
        } finally {
            runCatching { mc.removeListener(listener) }
        }
    }

    suspend fun command(ctx: Context, name: String) =
        request(ctx, Paths.CMD, name.toByteArray(), Paths.RESULT, 100_000)

    suspend fun status(ctx: Context) =
        request(ctx, Paths.STATUS, ByteArray(0), Paths.STATUS_RESULT, 25_000)

    /** Richiesta di stato "spara e dimentica" (per riquadro e quadrante): la risposta arriva a WatchListenerService. */
    fun requestStatusInBackground(ctx: Context) {
        Wearable.getNodeClient(ctx).connectedNodes.addOnSuccessListener { nodes ->
            val n = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: return@addOnSuccessListener
            Wearable.getMessageClient(ctx).sendMessage(n.id, Paths.STATUS, ByteArray(0))
        }
    }
}
