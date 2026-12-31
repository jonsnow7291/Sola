package com.sola.lights.scenes

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sola.lights.data.BulbRepository
import com.sola.lights.quick.Command
import com.sola.lights.quick.LightActions
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val STEP = "step"

/** Programa los pasos del amanecer, uno a uno. */
object WakeAlarm {
    private fun intent(context: Context, step: Int) = PendingIntent.getBroadcast(
        context,
        1,
        Intent(context, WakeReceiver::class.java).putExtra(STEP, step),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Programa el siguiente paso de [plan], o cancela todo si es null. */
    fun schedule(context: Context, plan: WakePlan?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (plan == null) {
            alarms.cancel(intent(context, 0))
            return
        }
        val (at, step) = plan.nextStep(ZonedDateTime.now())
        alarms.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            at.toInstant().toEpochMilli(),
            intent(context, step),
        )
    }
}

/** Ejecuta un paso, o vuelve a programar tras reiniciar el teléfono. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val step = intent.getIntExtra(STEP, -1)
        val pending = goAsync()
        scope.launch {
            try {
                val plan = BulbRepository(context).wake.first()
                // Primero se programa el siguiente: un fallo al enviar no corta la subida.
                WakeAlarm.schedule(context, plan)
                if (plan != null && step >= 0) {
                    LightActions.run(context, Command.Apply(WakePlan.tone(step)))
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
