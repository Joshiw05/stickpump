package de.gymtracker.data.watch

import de.gymtracker.core.i18n.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import de.gymtracker.GymTrackerApp
import de.gymtracker.core.watch.WatchCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.runBlocking

/** Schickt jeden neuen Stand über den Wearable Data Layer (Bluetooth, ohne Internet). Ohne gekoppelte Uhr sendet [WatchSync] nichts. */
suspend fun WatchSync.sendToWear(context: Context) {
    outgoing.conflate().collect { json ->
        val request = PutDataMapRequest.create(WatchCodec.PATH_STATE)
        request.dataMap.putString(WatchCodec.KEY_JSON, json)
        Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent())
    }
}

/** Öffnet die Uhr-App, sobald am Handy ein Training startet. Klappt nur bei verbundener Uhr, sonst öffnet man sie selbst. */
suspend fun WatchSync.openOnWear(context: Context) {
    val helper = RemoteActivityHelper(context)
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(WatchCodec.URI_OPEN)).addCategory(Intent.CATEGORY_BROWSABLE)
    phoneStarts.collect {
        try {
            helper.startRemoteActivity(intent).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("WearLink", tr("Uhr-App nicht geöffnet", "Watch app not opened"), e)
        }
    }
}

/** Empfängt die Eingaben der Uhr, auch wenn die App geschlossen ist. */
class WatchListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val texts = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchCodec.PATH_OUTBOX }
            .mapNotNull { DataMapItem.fromDataItem(it.dataItem).dataMap.getString(WatchCodec.KEY_JSON) }
        // Läuft auf einem eigenen Thread. Blockieren hält den Prozess am Leben, bis alles gespeichert ist.
        runBlocking { texts.forEach { (application as GymTrackerApp).graph.watch.receive(it) } }
    }
}
