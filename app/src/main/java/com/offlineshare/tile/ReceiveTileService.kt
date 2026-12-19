package com.offlineshare.tile

import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.offlineshare.ui.ReceiveActivity

@RequiresApi(Build.VERSION_CODES.N)
class ReceiveTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, ReceiveActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        @Suppress("DEPRECATION")
        startActivityAndCollapse(intent)
    }
}
