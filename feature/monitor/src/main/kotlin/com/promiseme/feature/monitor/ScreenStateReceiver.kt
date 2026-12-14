package com.promiseme.feature.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Listens to hardware display power state broadcasts so [SpiralMonitorService]
 * pauses UsageStatsManager polling completely whenever the screen turns off.
 */
class ScreenStateReceiver(
    private val onScreenOn: () -> Unit,
    private val onScreenOff: () -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SCREEN_ON -> onScreenOn()
            Intent.ACTION_SCREEN_OFF -> onScreenOff()
        }
    }
}
