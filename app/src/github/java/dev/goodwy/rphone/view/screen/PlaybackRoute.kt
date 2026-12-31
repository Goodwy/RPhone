package dev.goodwy.rphone.view.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.ContactDetailsScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.callrecorder.ui.screens.PlaybackScreen
import dev.goodwy.rphone.feature.AppFeatures

@Destination<RootGraph>
@Composable
fun PlaybackRoute(
    recordingUri: String,
    highlightQuery: String = "",
    navigator: DestinationsNavigator,
) {
    val recordings by AppFeatures.rememberRecordings()

    val recording = remember(recordings, recordingUri) {
        recordings.firstOrNull { it.uri.toString() == recordingUri }
    }

    if (recording != null) {
        PlaybackScreen(
            recording = recording,
            onBack = { navigator.navigateUp() },
            highlightQuery = highlightQuery,
            onOpenContactInfo = { item ->
                navigator.navigate(
                    ContactDetailsScreenDestination(
                        contactId = item.contactId ?: "null",
                        phoneNumber = item.phoneNumber
                    )
                )
            },
        )
    } else {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    }
}