package it.numa.b10

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import kotlin.math.roundToInt

/** Indicazione sul quadrante: lucchetto + autonomia elettrica, es. "🔒67km". Un tocco apre l'app. */
class B10ComplicationService : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) data("🔒67km") else null

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        if (request.complicationType != ComplicationType.SHORT_TEXT) return null
        if (WatchRepo.cachedAgeMs(this) > 10 * 60_000L) WatchRepo.requestStatusInBackground(this)
        val s = WatchRepo.cached(this) ?: return data("B10")
        val lock = if (s.optBoolean("locked")) "🔒" else "🔓"
        val soc = if (s.has("range_km") && !s.isNull("range_km")) "${s.optDouble("range_km").roundToInt()}km" else ""
        return data(lock + soc)
    }

    private fun data(t: String): ComplicationData {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return ShortTextComplicationData.Builder(
            PlainComplicationText.Builder(t).build(),
            PlainComplicationText.Builder("Leapmotor B10").build(),
        ).setTapAction(tap).build()
    }
}
