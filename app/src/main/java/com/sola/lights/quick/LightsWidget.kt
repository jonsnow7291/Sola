package com.sola.lights.quick

import android.content.Context
import androidx.compose.runtime.Composable
import com.sola.lights.data.BulbConfig
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.compose.ui.unit.DpSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sola.lights.MainActivity
import com.sola.lights.R
import com.sola.lights.data.BulbRepository
import com.sola.lights.transport.GroupState
import kotlinx.coroutines.flow.first

private val background = Color(0xFF1C1924)
private val amber = Color(0xFFFFB84D)
private val off = Color(0xFF302B3B)
private val text = Color(0xFFF2EEF7)
private val muted = Color(0xFFB7B0C4)

private val COMPACT = DpSize(110.dp, 40.dp)
private val WIDE = DpSize(250.dp, 40.dp)
private const val SHOWN = 4

/** Widget 2×1 a 4×1: estado del grupo y botón de encender o apagar. */
class LightsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = BulbRepository(context)
        provideContent {
            val state by repository.group.collectAsState(initial = null)
            val bulbs by repository.bulbs.collectAsState(initial = emptyList())
            Content(state, bulbs)
        }
    }

    @Composable
    private fun Content(state: GroupState?, bulbs: List<BulbConfig>) {
        val isOn = (state?.on ?: 0) > 0
        Row(
            GlanceModifier.fillMaxSize()
                .background(background)
                .cornerRadius(24.dp)
                .padding(horizontal = 12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(GlanceModifier.defaultWeight()) {
                Text(
                    "Sola",
                    style = TextStyle(ColorProvider(text), fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                // Ancho: cada bombillo, en el orden elegido; angosto: el resumen.
                if (LocalSize.current.width >= WIDE.width && bulbs.isNotEmpty()) {
                    Row(GlanceModifier.padding(top = 2.dp)) {
                        bulbs.take(SHOWN).forEach { bulb ->
                            val lit = state?.lit?.contains(bulb.mac) == true
                            Text(
                                (if (lit) "● " else "○ ") + bulb.name,
                                GlanceModifier.padding(end = 10.dp),
                                style = TextStyle(ColorProvider(if (lit) amber else muted), fontSize = 12.sp),
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Text(
                        state?.let(::describe) ?: "Todas las luces",
                        style = TextStyle(ColorProvider(muted), fontSize = 12.sp),
                        maxLines = 1,
                    )
                }
            }
            Box(
                GlanceModifier.size(44.dp)
                    .cornerRadius(22.dp)
                    .background(if (isOn) amber else off)
                    .clickable(actionRunCallback<ToggleAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    ImageProvider(if (isOn) R.drawable.ic_power_dark else R.drawable.ic_power_light),
                    contentDescription = if (isOn) "Apagar todo" else "Encender todo",
                    modifier = GlanceModifier.size(24.dp),
                )
            }
        }
    }
}

class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val last = BulbRepository(context).group
        LightActions.run(context, Command.Toggle(fallbackOn = (last.first()?.on ?: 0) == 0))
    }
}

class LightsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LightsWidget()
}
