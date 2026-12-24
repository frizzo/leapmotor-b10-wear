package it.numa.b10

import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Riceve le richieste dall'orologio, le inoltra al ponte e risponde all'orologio. */
class PhoneListenerService : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        val (replyPath, body) = when (e.path) {
            Paths.CMD -> {
                val name = String(e.data)
                Paths.RESULT to JSONObject(Bridge.command(this, name)).put("cmd", name).toString()
            }
            Paths.STATUS -> Paths.STATUS_RESULT to Bridge.status(this)
            else -> return
        }
        try {
            Tasks.await(
                Wearable.getMessageClient(this).sendMessage(e.sourceNodeId, replyPath, body.toByteArray()),
                10, TimeUnit.SECONDS,
            )
        } catch (_: Exception) {
        }
    }
}
