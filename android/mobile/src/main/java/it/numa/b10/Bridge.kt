package it.numa.b10

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Chiamate al ponte (il piccolo server di casa, raggiungibile solo via Tailscale). Bloccanti: usare da un thread in background. */
object Bridge {
    private const val PREFS = "b10"
    const val DEFAULT_URL = "" // lo imposti tu da Impostazioni, es. http://100.x.y.z:8788

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun url(ctx: Context): String = prefs(ctx).getString("url", DEFAULT_URL)!!.trim().trimEnd('/')
    fun token(ctx: Context): String = prefs(ctx).getString("token", "")!!
    fun save(ctx: Context, url: String, token: String) =
        prefs(ctx).edit().putString("url", url.trim()).putString("token", token.trim()).apply()

    fun call(ctx: Context, method: String, path: String, timeoutMs: Int = 95_000): String = try {
        val c = URL(url(ctx) + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10_000
        c.readTimeout = timeoutMs
        c.setRequestProperty("Authorization", "Bearer " + token(ctx))
        c.setRequestProperty("Accept", "application/json")
        if (method == "POST") {
            c.doOutput = true
            c.outputStream.use { it.write(ByteArray(0)) }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
        val o = try { JSONObject(body) } catch (e: Exception) { JSONObject() }
        if (!o.has("ok")) o.put("ok", code in 200..299)
        if (code !in 200..299 && !o.has("error")) o.put("error", "HTTP $code")
        o.toString()
    } catch (e: Exception) {
        JSONObject().put("ok", false)
            .put("error", "Ponte non raggiungibile: indirizzo giusto e Tailscale attivo sul telefono? (${e.javaClass.simpleName})")
            .toString()
    }

    fun tileButtons(ctx: Context): List<String> =
        prefs(ctx).getString("tile", null)?.split(",")?.filter { it in TILE_ICONS } ?: DEFAULT_TILE

    fun saveTileButtons(ctx: Context, buttons: List<String>) =
        prefs(ctx).edit().putString("tile", buttons.joinToString(",")).apply()

    fun cachedStatus(ctx: Context): JSONObject? =
        prefs(ctx).getString("status", null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun remember(ctx: Context, r: String): String {
        val o = runCatching { JSONObject(r) }.getOrNull() ?: return r
        val st = if (o.has("locked")) o else o.optJSONObject("status")
        if (st != null && st.has("locked")) prefs(ctx).edit().putString("status", st.toString()).apply()
        return r
    }

    fun status(ctx: Context) = remember(ctx, call(ctx, "GET", "/v1/status", 20_000))
    fun command(ctx: Context, name: String) = remember(ctx, call(ctx, "POST", "/v1/command/$name"))
}
