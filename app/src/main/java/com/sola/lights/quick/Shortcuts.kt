package com.sola.lights.quick

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Bundle
import android.widget.Toast
import com.sola.lights.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val ON = "com.sola.lights.ALL_ON"
private const val OFF = "com.sola.lights.ALL_OFF"
private const val SCENE = "com.sola.lights.SCENE"

/** Lo que aparece al mantener presionado el icono de Sola. */
fun publishShortcuts(context: Context) {
    fun shortcut(id: String, label: String, icon: Int) =
        ShortcutInfo.Builder(context, id)
            .setShortLabel(label)
            .setIcon(Icon.createWithResource(context, icon))
            .setIntent(Intent(context, ShortcutActivity::class.java).setAction(id))
            .build()

    context.getSystemService(ShortcutManager::class.java)?.dynamicShortcuts = listOf(
        shortcut(OFF, "Apagar todo", R.drawable.ic_power_light),
        shortcut(ON, "Encender todo", R.drawable.ic_tile),
        shortcut(SCENE, "Escena favorita", R.drawable.ic_star),
    )
}

/** Sin pantalla: pasa la orden al receptor y se cierra. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sendBroadcast(Intent(this, ShortcutReceiver::class.java).setAction(intent.action))
        finish()
    }
}

class ShortcutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = when (intent.action) {
            ON -> Command.On
            OFF -> Command.Off
            SCENE -> Command.Scene
            else -> return
        }
        val pending = goAsync() // mantiene vivo el proceso mientras se envía
        scope.launch {
            try {
                val state = LightActions.run(context, command)
                if (state == null || state.reachable == 0) {
                    Toast.makeText(context, "No se pudo conectar con las luces ahora mismo", Toast.LENGTH_SHORT).show()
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
