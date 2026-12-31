package com.sola.lights.scenes

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import com.sola.lights.MainActivity
import com.sola.lights.data.BulbRepository
import com.sola.lights.data.Mode
import com.sola.lights.quick.Command
import com.sola.lights.quick.LightActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Un "Modo" de Android por escena (Android 15 o superior). Android no deja ver los
 * modos del usuario, así que Sola crea los suyos y reacciona cuando se activan.
 * No silencian nada.
 */
object AndroidModes {
    val supported = Build.VERSION.SDK_INT >= 35

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    // Los ids de fábrica son los nombres de LightScene: los modos ya creados siguen valiendo.
    private fun conditionOf(id: String) = Uri.parse("$PREFIX$id")

    private const val PREFIX = "condition://com.sola.lights/scene/"

    fun hasAccess(context: Context) = manager(context).isNotificationPolicyAccessGranted

    /** El id del modo de Sola detrás de la regla [ruleId], o null si no es nuestra. */
    fun modeIdOf(context: Context, ruleId: String): String? =
        manager(context).automaticZenRules[ruleId]?.conditionId?.toString()
            ?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)

    fun created(context: Context): Boolean =
        supported && hasAccess(context) && manager(context).automaticZenRules.isNotEmpty()

    /** Deja un Modo de Android por cada modo de Sola: crea, renombra y borra. */
    @RequiresApi(35)
    fun sync(context: Context, modes: List<Mode>) {
        val manager = manager(context)
        val wanted = modes.associateBy { conditionOf(it.id) }
        val present = mutableSetOf<Uri>()
        manager.automaticZenRules.forEach { (ruleId, rule) ->
            val mode = wanted[rule.conditionId]
            if (mode == null) {
                manager.removeAutomaticZenRule(ruleId)
            } else {
                present += rule.conditionId
                val icon = ModeIcons.drawable(mode.icon)
                if (rule.name != nameOf(mode) || rule.iconResId != icon) {
                    val updated = AutomaticZenRule.Builder(rule).setName(nameOf(mode)).setIconResId(icon)
                    manager.updateAutomaticZenRule(ruleId, updated.build())
                }
            }
        }
        wanted.filterKeys { it !in present }.forEach { (condition, mode) ->
            val rule = AutomaticZenRule.Builder(nameOf(mode), condition)
                .setConfigurationActivity(ComponentName(context, MainActivity::class.java))
                .setType(AutomaticZenRule.TYPE_OTHER)
                .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                .setManualInvocationAllowed(true)
                .setIconResId(ModeIcons.drawable(mode.icon))
                .setTriggerDescription("Pone la luz ${mode.name} en Sola")
                .build()
            manager.addAutomaticZenRule(rule)
        }
    }

    private fun nameOf(mode: Mode) = "Luz: ${mode.name}"
}

/** Android avisa cuando el usuario activa uno de nuestros modos. */
class ModeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT < 35) return
        if (intent.action != NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED) return
        val status = intent.getIntExtra(NotificationManager.EXTRA_AUTOMATIC_ZEN_RULE_STATUS, -1)
        if (status != NotificationManager.AUTOMATIC_RULE_STATUS_ACTIVATED) return
        val id = intent.getStringExtra(NotificationManager.EXTRA_AUTOMATIC_ZEN_RULE_ID) ?: return
        val modeId = AndroidModes.modeIdOf(context, id) ?: return
        val pending = goAsync()
        scope.launch {
            try {
                val mode = BulbRepository(context).modes.first().find { it.id == modeId }
                if (mode != null) LightActions.run(context, Command.Apply(mode.light()))
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
