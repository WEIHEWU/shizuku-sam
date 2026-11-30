package moe.shizuku.manager.maxhz

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.AppLocale

class OutdoorModeTileService : TileService() {

    private fun localizedContext() = AppLocale.wrap(this)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val current = qsTile?.state == Tile.STATE_ACTIVE
        val next = !current
        updateTile(next)

        serviceScope.launch {
            val result = MaxHzController.toggleOutdoorMode()
            val confirmed = result.out.lineSequence()
                .firstOrNull { it.startsWith("MAXHZ_OUTDOOR_MODE_STATE=") }
                ?.substringAfter('=')
                ?.let { it == "1" } ?: next
            withContext(Dispatchers.Main) {
                updateTile(confirmed)
                val lctx = localizedContext()
                val message = when {
                    result.code != 0 -> result.err.ifBlank { result.out }.ifBlank { lctx.getString(R.string.maxhz_tile_outdoor_failed) }
                    confirmed -> lctx.getString(R.string.maxhz_tile_outdoor_on_toast)
                    else -> lctx.getString(R.string.maxhz_tile_outdoor_off_toast)
                }
                Toast.makeText(lctx, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun refreshTile() {
        serviceScope.launch {
            val enabled = MaxHzController.readOutdoorModeEnabled()
            withContext(Dispatchers.Main) {
                updateTile(enabled)
            }
        }
    }

    private fun updateTile(enabled: Boolean?) {
        val lctx = localizedContext()
        qsTile?.apply {
            label = lctx.getString(R.string.maxhz_tile_outdoor_label)
            state = when (enabled) {
                true -> Tile.STATE_ACTIVE
                false -> Tile.STATE_INACTIVE
                null -> Tile.STATE_UNAVAILABLE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = when (enabled) {
                    true -> lctx.getString(R.string.maxhz_tile_state_on)
                    false -> lctx.getString(R.string.maxhz_tile_state_off)
                    null -> lctx.getString(R.string.maxhz_tile_need_shizuku)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                stateDescription = subtitle
            }
            updateTile()
        }
    }
}
