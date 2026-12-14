package com.prabhu.kaalam.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prabhu.kaalam.Boot
import com.prabhu.kaalam.MainActivity
import com.prabhu.kaalam.R
import com.prabhu.kaalam.art.Characters
import com.prabhu.kaalam.art.Motion
import com.prabhu.kaalam.data.Occurrence
import com.prabhu.kaalam.data.Repo
import com.prabhu.kaalam.data.Texts
import com.prabhu.kaalam.security.Prefs
import com.prabhu.kaalam.ui.Accent
import com.prabhu.kaalam.ui.CharacterPicker
import com.prabhu.kaalam.ui.CharacterView
import com.prabhu.kaalam.ui.ChipRow
import com.prabhu.kaalam.ui.K
import com.prabhu.kaalam.ui.KaalamTheme
import com.prabhu.kaalam.ui.PrimaryButton
import com.prabhu.kaalam.ui.SectionTitle
import com.prabhu.kaalam.ui.ThemeState
import com.prabhu.kaalam.ui.ToggleRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Home-screen widgets: an animated character + the next birthday(s). */
object Widgets {
    private const val FRAMES = 8
    private const val FRAME_PX = 128
    private val frameIds = intArrayOf(R.id.f0, R.id.f1, R.id.f2, R.id.f3, R.id.f4, R.id.f5, R.id.f6, R.id.f7)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pending: Job? = null

    data class Config(val character: String, val motion: Motion, val accent: Accent, val hideNames: Boolean)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("kaalam_widgets", Context.MODE_PRIVATE)

    fun config(ctx: Context, id: Int): Config {
        val s = sp(ctx)
        return Config(
            character = s.getString("w${id}_char", null) ?: Prefs.mascot,
            motion = runCatching { Motion.valueOf(s.getString("w${id}_motion", "DANCE")!!) }.getOrDefault(Motion.DANCE),
            accent = runCatching { Accent.valueOf(s.getString("w${id}_accent", null) ?: Prefs.themeAccent) }.getOrDefault(Accent.TEAL),
            hideNames = s.getBoolean("w${id}_hide", false),
        )
    }

    fun save(ctx: Context, id: Int, c: Config) {
        sp(ctx).edit().putString("w${id}_char", c.character).putString("w${id}_motion", c.motion.name)
            .putString("w${id}_accent", c.accent.name).putBoolean("w${id}_hide", c.hideNames).apply()
    }

    fun forget(ctx: Context, ids: IntArray) {
        val e = sp(ctx).edit()
        ids.forEach { id -> listOf("char", "motion", "accent", "hide").forEach { e.remove("w${id}_$it") } }
        e.apply()
    }

    /** Refresh every widget (shortly after data changes, off the main thread). */
    fun refreshAll(ctx: Context) {
        val app = ctx.applicationContext
        pending?.cancel()
        pending = scope.launch {
            delay(400)
            runCatching { updateNow(app) }
        }
    }

    fun updateNow(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        m.getAppWidgetIds(ComponentName(ctx, SmallWidget::class.java)).forEach { id -> runCatching { m.updateAppWidget(id, build(ctx, id, false)) } }
        m.getAppWidgetIds(ComponentName(ctx, ListWidget::class.java)).forEach { id -> runCatching { m.updateAppWidget(id, build(ctx, id, true)) } }
    }

    private fun period(motion: Motion): Float = when (motion) {
        Motion.WAVE -> 0.909f
        Motion.WALK -> 0.588f
        Motion.RUN -> 0.370f
        Motion.JUMP -> 1.25f
        Motion.DANCE -> 0.714f
    }

    private fun frames(ctx: Context, c: Config): List<Bitmap> {
        val ref = c.character
        if (!Prefs.animations) {
            val one = Characters.thumbnail(ctx, ref, FRAME_PX, 0.4f, c.motion)
            return List(FRAMES) { one }
        }
        val own = Characters.parse(ref) as? Characters.Ref.Own
        val span = if (own != null) Characters.get(ctx, own.id)?.let { it.frames / it.fps } ?: 1f else period(c.motion)
        return List(FRAMES) { i -> Characters.thumbnail(ctx, ref, FRAME_PX, i * span / FRAMES, c.motion) }
    }

    private fun bgFor(a: Accent): Int = when (a) {
        Accent.TEAL -> R.drawable.widget_bg_teal
        Accent.OCEAN -> R.drawable.widget_bg_ocean
        Accent.ROSE -> R.drawable.widget_bg_rose
        Accent.PURPLE -> R.drawable.widget_bg_purple
        Accent.FOREST -> R.drawable.widget_bg_forest
        Accent.SAFFRON -> R.drawable.widget_bg_saffron
    }

    private fun label(o: Occurrence, hide: Boolean): String {
        val what = "${o.event.type.emoji} ${Texts.eventLabel(o.event)}"
        return if (hide) what else "${o.person.name} · ${o.event.type.emoji}"
    }

    fun build(ctx: Context, id: Int, list: Boolean): RemoteViews {
        Boot.init(ctx)
        val cfg = config(ctx, id)
        val v = RemoteViews(ctx.packageName, if (list) R.layout.widget_list else R.layout.widget_small)
        v.setInt(R.id.root, "setBackgroundResource", bgFor(cfg.accent))
        frames(ctx, cfg).forEachIndexed { i, b -> v.setImageViewBitmap(frameIds[i], b) }
        val today = LocalDate.now()
        val upcoming = Repo.upcoming(Repo.data.value, today)
        if (list) {
            val rows = listOf(R.id.row1 to (R.id.name1 to R.id.days1), R.id.row2 to (R.id.name2 to R.id.days2),
                R.id.row3 to (R.id.name3 to R.id.days3), R.id.row4 to (R.id.name4 to R.id.days4))
            v.setTextViewText(R.id.title, if (upcoming.isEmpty()) "Nothing coming up" else "Coming up")
            rows.forEachIndexed { i, (row, ids) ->
                val o = upcoming.getOrNull(i)
                if (o == null) v.setViewVisibility(row, View.GONE)
                else {
                    v.setViewVisibility(row, View.VISIBLE)
                    v.setTextViewText(ids.first, label(o, cfg.hideNames))
                    v.setTextViewText(ids.second, Texts.daysBadge(o.daysLeft))
                }
            }
        } else {
            val o = upcoming.firstOrNull()
            if (o == null) {
                v.setTextViewText(R.id.title, "Kaalam")
                v.setTextViewText(R.id.days, "Add a birthday")
                v.setTextViewText(R.id.date, "")
            } else {
                v.setTextViewText(R.id.title, if (cfg.hideNames) "${o.event.type.emoji} ${Texts.eventLabel(o.event)}" else "${o.event.type.emoji} ${o.person.name}")
                v.setTextViewText(R.id.days, if (o.daysLeft == 0L) "Today 🎉" else Texts.daysLong(o.daysLeft).let { if ((o.daysLeft ?: 0) > 1) "in $it" else it })
                v.setTextViewText(R.id.date, o.date?.format(Texts.eeeDMMM) ?: "")
            }
        }
        val open = PendingIntent.getActivity(
            ctx, 900 + id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        v.setOnClickPendingIntent(R.id.root, open)
        return v
    }
}

class SmallWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { m.updateAppWidget(id, Widgets.build(ctx, id, false)) } }
    }
    override fun onDeleted(ctx: Context, ids: IntArray) = Widgets.forget(ctx, ids)
}

class ListWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> runCatching { m.updateAppWidget(id, Widgets.build(ctx, id, true)) } }
    }
    override fun onDeleted(ctx: Context, ids: IntArray) = Widgets.forget(ctx, ids)
}

/** Shown when a widget is added (or long-pressed › reconfigure on Android 12+). */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Boot.init(this)
        ThemeState.load()
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val start = Widgets.config(this, id)
        setContent {
            KaalamTheme {
                var character by remember { mutableStateOf(start.character) }
                var motion by remember { mutableStateOf(start.motion) }
                var accent by remember { mutableStateOf(start.accent) }
                var hide by remember { mutableStateOf(start.hideNames) }
                val customs = remember { Characters.list(this) }
                Column(Modifier.fillMaxSize().background(K.Bg).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text("Widget", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = K.TealDark)
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(Color(accent.mid), Color(accent.dark)))),
                    ) { CharacterView(character, motion, Modifier.fillMaxSize().padding(12.dp)) }
                    SectionTitle("Character")
                    CharacterPicker(character, customs, onPick = { character = it }, onManage = {})
                    SectionTitle("Movement")
                    ChipRow(Motion.entries.map { it.name to it.label }, motion.name) { motion = Motion.valueOf(it) }
                    SectionTitle("Colour")
                    ChipRow(Accent.entries.map { it.name to it.label }, accent.name) { accent = Accent.valueOf(it) }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Hide names", "Show only “🎂 Birthday in 9 days” — for privacy on the home screen", hide) { hide = it }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Done", Modifier.fillMaxWidth()) {
                        Widgets.save(this@WidgetConfigActivity, id, Widgets.Config(character, motion, accent, hide))
                        Widgets.refreshAll(this@WidgetConfigActivity)
                        Widgets.updateNow(this@WidgetConfigActivity)
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                        finish()
                    }
                }
            }
        }
    }
}
