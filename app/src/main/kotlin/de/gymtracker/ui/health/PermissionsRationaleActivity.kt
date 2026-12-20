package de.gymtracker.ui.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.theme.GymTrackerTheme

/** Erklärt, warum und wie Stickpump Health-Connect-Daten nutzt (wird von Health Connect aufgerufen). */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GymTrackerTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Datenschutz: Health Connect", style = MaterialTheme.typography.headlineSmall)
                        Text(HEALTH_PRIVACY_TEXT, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { finish() }) { Text("Verstanden") }
                    }
                }
            }
        }
    }
}

const val HEALTH_PRIVACY_TEXT =
    "Stickpump liest aus Health Connect nur dein Körpergewicht und deinen Körperfettanteil. " +
        "Die Werte erscheinen im Dashboard (Gewichtstrend), im Bereich Levels (Körpergewicht für die Stärke-Level) " +
        "und im Fortschritt.\n\n" +
        "Nur wenn du \"Trainings nach Health Connect schreiben\" einschaltest, legt Stickpump für jedes beendete Training " +
        "eine Krafttraining-Einheit an (Name, Start und Ende, keine Sätze oder Gewichte). Andere Apps mit Health-Connect-Zugriff " +
        "können diese Einheiten sehen.\n\n" +
        "Die gelesenen Werte bleiben auf diesem Gerät in der App-Datenbank. " +
        "Es gibt keinen Server und kein Konto; die Daten werden nicht an Dritte weitergegeben.\n\n" +
        "Du kannst den Zugriff jederzeit in Health Connect unter App-Berechtigungen entziehen. " +
        "Bereits importierte Werte lassen sich in den Stickpump-Einstellungen unter Health Connect löschen."
