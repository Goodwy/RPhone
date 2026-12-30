package dev.goodwy.rphone.controller.tiles

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.core.controller.util.BusyDuration
import dev.goodwy.rphone.controller.util.toast
import kotlinx.coroutines.*
import org.koin.android.ext.android.inject

class BusyModeTileService : TileService() {

    private val prefs: PreferenceManager by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            prefs.busyModeEnd.collect { updateTile(it != null) }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()

        if (prefs.isBusyModeActive()) {
            prefs.setBusyMode(null)
            updateTile(false)
            return
        }
        if (!hasSmsPermission()) {
            this.toast(getString(R.string.busy_mode_permission_required))
            openAppSettings()
            return
        }

        val options = BusyDuration.entries
        var selected = BusyDuration.INDEFINITE
        showDialog(
            AlertDialog.Builder(this)
                .setTitle(R.string.busy_duration_title)
                .setSingleChoiceItems(
                    options.map { getString(it.label) }.toTypedArray(),
                    selected.ordinal
                ) { _, index ->
                    selected = options[index]
                }
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.busy_turn_on) { _, _ ->
                    prefs.setBusyMode(selected)
                    updateTile(true)
                }
                .create()
        )
    }

    override fun onTileAdded() {
        updateTile(prefs.isBusyModeActive())
    }

    private fun updateTile(isEnabled: Boolean) {
        val tile = qsTile ?: return

        tile.state = if (isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

        tile.icon = Icon.createWithResource(this, R.drawable.ic_phone_cancel)

        tile.label = getString(R.string.busy_mode)
        qsTile?.subtitle = if (isEnabled) getString(R.string.on) else getString(R.string.off)

        tile.updateTile()
    }

    private fun hasSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Opens the app's system settings (permissions page).
     */
    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
    }
}