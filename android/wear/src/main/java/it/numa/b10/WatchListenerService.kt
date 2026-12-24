package it.numa.b10

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WatchListenerService : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        if (e.path == Paths.STATUS_RESULT || e.path == Paths.RESULT) WatchRepo.saveStatus(this, String(e.data))
    }

    /** Scelta dei pulsanti del riquadro, inviata dall'app del telefono. */
    override fun onDataChanged(events: DataEventBuffer) {
        for (e in events) {
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == Paths.TILE_CONFIG) {
                val list = DataMapItem.fromDataItem(e.dataItem).dataMap.getStringArrayList("buttons") ?: continue
                WatchRepo.saveTileButtons(this, list)
            }
        }
    }
}
