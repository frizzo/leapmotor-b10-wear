package it.numa.b10

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.EventBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Riquadro rapido in stile "Cerca e vai": titolo, pillola alta con lo stato a sinistra,
 * griglia 2x2 di pulsanti verdi a destra, pulsante "Apri" in basso.
 * I pulsanti aprono l'app, che esegue il comando (con conferma per Apri e Apri bagagliaio).
 */
class B10TileService : TileService() {
    private val res = "5"

    private val green = 0xFF7BD88F.toInt()
    private val greenIcon = 0xFF0E3A1C.toInt()
    private val pill = 0xFF173A53.toInt()
    private val blue = 0xFF8AB4F8.toInt()
    private val blueIcon = 0xFF0B2A4F.toInt()
    private val pillText = 0xFFCFE6FF.toInt()
    private val bottom = 0xFF2B3038.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private val icons = mapOf(
        "lock" to R.drawable.ic_lock, "unlock" to R.drawable.ic_lock_open,
        "open_trunk" to R.drawable.ic_trunk_open, "close_trunk" to R.drawable.ic_trunk_close,
        "find_car" to R.drawable.ic_place, "quick_heat" to R.drawable.ic_heat, "quick_cool" to R.drawable.ic_cool,
        "ac_off" to R.drawable.ic_ac_off, "unlock_charger" to R.drawable.ic_plug, "car" to R.drawable.ic_car,
        "navigate" to R.drawable.ic_navigate,
    )

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val cached = WatchRepo.cached(this)
        val refreshTapped = WatchRepo.isNewRefreshTap(this, requestParams.currentState.lastClickableId)
        if (refreshTapped) WatchRepo.markRefreshing(this)
        if (refreshTapped || cached == null || WatchRepo.cachedAgeMs(this) > 5 * 60_000L) WatchRepo.requestStatusInBackground(this)
        val refreshing = WatchRepo.isRefreshing(this)
        val seq = WatchRepo.nextTileSeq(this)

        val grid = LayoutElementBuilders.Column.Builder().apply {
            WatchRepo.tileButtons(this@B10TileService).chunked(2).forEachIndexed { i, pair ->
                if (i > 0) addContent(vspace(4f))
                addContent(LayoutElementBuilders.Row.Builder().apply {
                    pair.forEachIndexed { j, c ->
                        if (j > 0) addContent(hspace(4f))
                        addContent(square(c))
                    }
                }.build())
            }
        }.build()

        val middle = LayoutElementBuilders.Row.Builder()
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .addContent(statusPill(cached))
                    .addContent(vspace(4f))
                    .addContent(carButton())
                    .build()
            )
            .addContent(hspace(6f))
            .addContent(grid)
            .build()

        val column = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text("Leapmotor B10", 14f, white))
            .addContent(vspace(6f))
            .addContent(middle)
            .addContent(vspace(6f))
            .addContent(bottomButton(refreshing, seq))
            .build()

        val root = LayoutElementBuilders.Box.Builder()
            .setWidth(expand()).setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(column)
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(res)
            .setFreshnessIntervalMillis(if (refreshing) 15_000L else if (cached == null) 30_000L else 10 * 60_000L)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
            .build()
        return Futures.immediateFuture(tile)
    }

    /** Quando il riquadro diventa visibile chiede uno stato fresco al telefono (la risposta aggiorna il riquadro). */
    override fun onTileEnterEvent(requestParams: EventBuilders.TileEnterEvent) {
        if (WatchRepo.cached(this) == null || WatchRepo.cachedAgeMs(this) > 60_000L) WatchRepo.requestStatusInBackground(this)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        val b = ResourceBuilders.Resources.Builder().setVersion(res)
        icons.forEach { (id, resId) ->
            b.addIdToImageMapping(
                id,
                ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(
                        ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(resId).build()
                    ).build(),
            )
        }
        return Futures.immediateFuture(b.build())
    }

    // --- elementi ---

    private fun statusPill(s: org.json.JSONObject?): LayoutElement {
        val locked = s?.optBoolean("locked")
        val soc = if (s != null && s.has("range_km") && !s.isNull("range_km")) "${s.optDouble("range_km").roundToInt()} km" else "—"
        val updated = if (s == null) "…" else
            SimpleDateFormat("HH:mm", Locale.ITALY).format(Date(System.currentTimeMillis() - WatchRepo.cachedAgeMs(this)))
        val content = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(icon(if (locked == false) "unlock" else if (locked == true) "lock" else "car", 22f, pillText))
            .addContent(vspace(1f))
            .addContent(text(soc, 14f, pillText))
            .addContent(text(if (s?.optBoolean("trunk_open") == true) "baule" else updated, 9f, pillText))
            .build()
        return LayoutElementBuilders.Box.Builder()
            .setWidth(dp(60f)).setHeight(dp(60f))
            .setModifiers(mods(launch(null), pill, 18f, "status"))
            .addContent(content)
            .build()
    }

    /** "Vai all'auto": l'app apre Google Maps sull'orologio con la posizione dell'auto. */
    private fun carButton(): LayoutElement =
        LayoutElementBuilders.Box.Builder()
            .setWidth(dp(60f)).setHeight(dp(60f))
            .setModifiers(mods(launch("goto_car"), blue, 18f, "goto_car"))
            .addContent(icon("navigate", 28f, blueIcon))
            .build()

    private fun square(cmd: String): LayoutElement =
        LayoutElementBuilders.Box.Builder()
            .setWidth(dp(60f)).setHeight(dp(60f))
            .setModifiers(mods(launch(cmd), green, 18f, cmd))
            .addContent(icon(cmd, 26f, greenIcon))
            .build()

    /** "Aggiorna": ricarica il riquadro e chiede uno stato fresco al telefono, senza aprire l'app. */
    private fun bottomButton(refreshing: Boolean, seq: Long): LayoutElement =
        LayoutElementBuilders.Box.Builder()
            .setWidth(dp(118f)).setHeight(dp(38f))
            .setModifiers(mods(ActionBuilders.LoadAction.Builder().build(), bottom, 19f, "refresh-$seq"))
            .addContent(text(if (refreshing) "Aggiorno…" else "↻ Aggiorna", 15f, white))
            .build()

    private fun icon(id: String, size: Float, tint: Int): LayoutElement =
        LayoutElementBuilders.Image.Builder()
            .setResourceId(id)
            .setWidth(dp(size)).setHeight(dp(size))
            .setColorFilter(LayoutElementBuilders.ColorFilter.Builder().setTint(argb(tint)).build())
            .build()

    private fun text(t: String, size: Float, color: Int): LayoutElement =
        LayoutElementBuilders.Text.Builder()
            .setText(t)
            .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(size)).setColor(argb(color)).build())
            .build()

    private fun vspace(h: Float) = LayoutElementBuilders.Spacer.Builder().setHeight(dp(h)).build()
    private fun hspace(w: Float) = LayoutElementBuilders.Spacer.Builder().setWidth(dp(w)).build()

    private fun launch(cmd: String?): ActionBuilders.Action {
        val activity = ActionBuilders.AndroidActivity.Builder()
            .setPackageName(packageName)
            .setClassName(MainActivity::class.java.name)
        if (cmd != null) activity.addKeyToExtraMapping("cmd", ActionBuilders.AndroidStringExtra.Builder().setValue(cmd).build())
        return ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity.build()).build()
    }

    private fun mods(action: ActionBuilders.Action, color: Int, radius: Float, id: String) =
        ModifiersBuilders.Modifiers.Builder()
            .setClickable(ModifiersBuilders.Clickable.Builder().setId(id).setOnClick(action).build())
            .setBackground(
                ModifiersBuilders.Background.Builder()
                    .setColor(argb(color))
                    .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(radius)).build())
                    .build()
            ).build()
}
