package de.gymtracker.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import de.gymtracker.core.watch.WatchCodec
import de.gymtracker.core.watch.WatchOutbox
import de.gymtracker.core.watch.WatchState

/** Verbindung zum Handy über den Wearable Data Layer. Er hält die Daten vor, solange das Handy nicht erreichbar ist. */
class PhoneLink(context: Context) {
    private val data = Wearable.getDataClient(context)

    fun push(outbox: WatchOutbox) {
        val request = PutDataMapRequest.create(WatchCodec.PATH_OUTBOX)
        request.dataMap.putString(WatchCodec.KEY_JSON, WatchCodec.encode(outbox))
        data.putDataItem(request.asPutDataRequest().setUrgent())
    }

    /** Liest den zuletzt übertragenen Stand, etwa nach einer Neuinstallation der Uhr-App. */
    fun fetch(onState: (WatchState) -> Unit) {
        data.getDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority("*").path(WatchCodec.PATH_STATE).build())
            .addOnSuccessListener { items ->
                items.use { all -> all.firstNotNullOfOrNull { it.toState() }?.let(onState) }
            }
    }
}

private fun DataItem.toState(): WatchState? =
    DataMapItem.fromDataItem(this).dataMap.getString(WatchCodec.KEY_JSON)?.let(WatchCodec::state)

/** Nimmt den Stand des Handys an, auch wenn die Uhr-App geschlossen ist. */
class PhoneListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchCodec.PATH_STATE }
            .mapNotNull { it.dataItem.toState() }
            .lastOrNull()?.let((application as WearApp).store::received)
    }
}
