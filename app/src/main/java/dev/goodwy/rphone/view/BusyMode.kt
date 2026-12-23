package dev.goodwy.rphone.view

import android.text.format.DateFormat
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.util.BusyDuration
import java.util.Date

@Composable
fun BusyModeBanner(end: Long, onTurnOff: () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Surface(
        modifier = Modifier.statusBarsPadding().displayCutoutPadding().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (dark) Color(0xFF493514) else Color(0xFFFFEAC0),
        contentColor = if (dark) Color(0xFFFFEAC0) else Color(0xFF493514)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_phone_cancel), null, Modifier.size(20.dp))
            Text(
                text = if (end == 0L) stringResource(R.string.busy_active)
                    else stringResource(R.string.busy_until, DateFormat.getTimeFormat(LocalContext.current).format(Date(end))),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall
            )
            TextButton(onClick = onTurnOff, colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                Text(stringResource(R.string.busy_turn_off))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusyDurationSheet(onDismiss: () -> Unit, onConfirm: (BusyDuration) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(BusyDuration.INDEFINITE) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.busy_duration_title),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleLarge
            )
            Column(Modifier.selectableGroup()) {
                BusyDuration.entries.forEach { duration ->
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = selected == duration,
                            role = Role.RadioButton,
                            onClick = { selected = duration }
                        ).heightIn(min = 52.dp).padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected == duration, onClick = null)
                        Text(stringResource(duration.label), Modifier.padding(start = 16.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onConfirm(selected) }) { Text(stringResource(R.string.busy_turn_on)) }
            }
        }
    }
}
