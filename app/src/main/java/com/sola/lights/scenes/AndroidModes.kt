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
import com.sola.lights.R
import com.sola.lights.data.BulbRepository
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

    private fun conditionOf(scene: LightScene) =
        Uri.parse("condition://com.sola.lights/scene/${scene.name}")

    fun hasAccess(context: Context) = manager(context).isNotificationPolicyAccessGranted

    /** La escena del modo [id], o null si no es uno de los nuestros. */
    fun sceneOf(context: Context, id: String): LightScene? {
        val condition = manager(context).automaticZenRules[id]?.conditionId ?: return null
        return LightScene.entries.find { conditionOf(it) == condition }
    }

    fun created(context: Context): Boolean =
        supported && hasAccess(context) && manager(context).automaticZenRules.isNotEmpty()

    /** Una sola vez tras actualizar: agrega las escenas nuevas y renombra las antiguas. */
    fun upgrade(context: Context) {
        val preferences = context.getSharedPreferences("modes", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT < 35 || !created(context)) return
        if (preferences.getInt("version", 1) >= VERSION) return
        create(context)
        manager(context).automaticZenRules.forEach { (id, rule) ->
            val scene = LightScene.entries.find { conditionOf(it) == rule.conditionId } ?: return@forEach
            rule.name = "Luz: ${scene.label}"
            manager(context).updateAutomaticZenRule(id, rule)
        }
        preferences.edit().putInt("version", VERSION).apply()
    }

    private const val VERSION = 2

    @RequiresApi(35)
    fun create(context: Context) {
        val existing = manager(context).automaticZenRules.values.map { it.conditionId }
        LightScene.entries.filter { conditionOf(it) !in existing }.forEach { scene ->
            val rule = AutomaticZenRule.Builder("Luz: ${scene.label}", conditionOf(scene))
                .setConfigurationActivity(ComponentName(context, MainActivity::class.java))
                .setType(AutomaticZenRule.TYPE_OTHER)
                .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                .setManualInvocationAllowed(true)
                .setIconResId(R.drawable.ic_tile)
                .setTriggerDescription("Pone la escena ${scene.label} en Sola")
                .build()
            manager(context).addAutomaticZenRule(rule)
        }
    }
}

/** Android avisa cuando el usuario activa uno de nuestros modos. */
class ModeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT < 35) return
        if (intent.action != NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED) return
        val status = intent.getIntExtra(NotificationManager.EXTRA_AUTOMATIC_ZEN_RULE_STATUS, -1)
        if (status != NotificationManager.AUTOMATIC_RULE_STATUS_ACTIVATED) return
        val id = intent.getStringExtra(NotificationManager.EXTRA_AUTOMATIC_ZEN_RULE_ID) ?: return
        val scene = AndroidModes.sceneOf(context, id) ?: return
        val pending = goAsync()
        scope.launch {
            try {
                val tone = BulbRepository(context).scenes.first().getValue(scene)
                LightActions.run(context, Command.Apply(tone))
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
