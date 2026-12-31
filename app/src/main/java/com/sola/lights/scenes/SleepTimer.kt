package com.sola.lights.scenes

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sola.lights.data.BulbRepository
import com.sola.lights.quick.Command
import com.sola.lights.quick.LightActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Apaga todo más tarde, aunque la app esté cerrada. */
object SleepTimer {
    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, SleepReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    suspend fun start(context: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        context.getSystemService(AlarmManager::class.java)
            .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(context))
        BulbRepository(context).saveSleepAt(at)
    }

    suspend fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
        BulbRepository(context).saveSleepAt(0)
    }
}

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                BulbRepository(context).saveSleepAt(0)
                LightActions.run(context, Command.Off)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
