package id.struku.app.widget

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import id.struku.app.MainActivity
import id.struku.app.work.Notifier

/** Tile Quick Settings "Scan struk": tarik panel notifikasi, ketuk, kamera langsung terbuka. */
class ScanTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(StruKuWidget.open(this, "scan", 9))
        } else {
            val intent = Intent(this, MainActivity::class.java)
                .putExtra(Notifier.EXTRA_ROUTE, "scan")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
