package com.yehor.finora.data.repo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.yehor.finora.domain.model.Battery
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** The battery of the phone, for as long as somebody asks. */
@Singleton
class BatteryRepository @Inject constructor(@ApplicationContext private val context: Context) {

    val battery: Flow<Battery> = callbackFlow {
        val power = context.getSystemService(PowerManager::class.java)
        var level: Int? = null
        fun read(intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) level = intent.batteryLevel()
            trySend(Battery(level, power?.isPowerSaveMode == true))
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = read(intent)
        }
        val changes = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) }
        // The last level comes back at once: nobody has to wait for a change.
        read(ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED))
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate().distinctUntilChanged()

    private fun Intent.batteryLevel(): Int? {
        val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level < 0 || scale <= 0) null else level * 100 / scale
    }
}
