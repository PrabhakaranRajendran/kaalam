package com.prabhu.kaalam.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prabhu.kaalam.MainActivity
import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.report.Period
import com.prabhu.kaalam.report.ReportData
import com.prabhu.kaalam.report.ReportRenderer
import com.prabhu.kaalam.wish.WishCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Reports tab — pages styled like a printed report, saved or shared as PDF. */
@Composable
fun ReportsScreen(nav: Nav, data: AppData) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by rememberSaveable { mutableStateOf(Period.THREE.name) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val accent = ThemeState.accent
    val author = data.profile.name.trim()
    val report = remember(data, period) { ReportData(data, Period.valueOf(period)) }
    val renderer = remember(report, accent) { ReportRenderer(ctx, report, accent.primary.toInt(), accent.dark.toInt(), author) }

    fun pdfFile(): File {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, "Kaalam_Report_${report.rangeText.replace(" ", "_").replace("–", "to")}.pdf")
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val f = pdfFile(); renderer.writePdf(f)
                    ctx.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            busy = false
            Toast.makeText(ctx, if (ok) "PDF saved" else "Couldn't save the PDF", Toast.LENGTH_SHORT).show()
        }
    }

    fun share() = scope.launch {
        busy = true
        val f = withContext(Dispatchers.IO) { runCatching { pdfFile().also { renderer.writePdf(it) } }.getOrNull() }
        busy = false
        if (f == null) { Toast.makeText(ctx, "Couldn't make the PDF", Toast.LENGTH_SHORT).show(); return@launch }
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, WishCard.uriFor(ctx, f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        (ctx as? MainActivity)?.openExternal(Intent.createChooser(send, "Share report"))
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Reports", onBack = null) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else {
                SquareIconButton(Icons.Rounded.PictureAsPdf, contentDescription = "Save PDF") {
                    AppState.allowExternal(); saveLauncher.launch(pdfFile().name)
                }
                Spacer(Modifier.width(8.dp))
                SquareIconButton(Icons.Rounded.Share, contentDescription = "Share PDF") { share() }
            }
        }
        // Period tabs (like Day / Week / Month in your example)
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(K.Card).padding(4.dp),
        ) {
            Period.entries.forEach { p ->
                val sel = p.name == period
                Text(
                    p.label, textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel) Color.White else K.Muted,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) K.Teal else Color.Transparent)
                        .clickable { period = p.name }.padding(vertical = 10.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val widthPx = with(LocalDensity.current) { (maxWidth - 32.dp).toPx() }.toInt().coerceAtLeast(300)
            val pages = if (tab == 0) listOf(0) else (1 until renderer.pageCount).toList()
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(pages.size) { i -> ReportPage(renderer, pages[i], widthPx) }
            }
            // Overview / List switch at the bottom (like your example)
            Row(
                Modifier.align(Alignment.BottomCenter).padding(12.dp).shadow(8.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp)).background(K.Card).padding(4.dp),
            ) {
                listOf("📊 Overview", "📋 Full list").forEachIndexed { i, label ->
                    val sel = tab == i
                    Text(
                        label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.White else K.Muted,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (sel) K.Teal else Color.Transparent)
                            .clickable { tab = i }.padding(horizontal = 22.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportPage(renderer: ReportRenderer, index: Int, widthPx: Int) {
    var zoom by remember { mutableStateOf(false) }
    val heightPx = (widthPx * ReportRenderer.PH / ReportRenderer.PW).toInt()
    var bmp by remember(renderer, index, widthPx) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(renderer, index, widthPx) {
        bmp = withContext(Dispatchers.Default) {
            runCatching {
                Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).also { b ->
                    val c = Canvas(b); val s = widthPx / ReportRenderer.PW
                    c.scale(s, s); renderer.drawPage(c, index)
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(ReportRenderer.PW / ReportRenderer.PH).shadow(6.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, K.Line, RoundedCornerShape(16.dp))
            .clickable { zoom = true },
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), "Report page ${index + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        else CircularProgressIndicator()
    }
    if (zoom) ZoomedPage(renderer, index) { zoom = false }
}

/** Full-screen page you can pinch to zoom. */
@Composable
private fun ZoomedPage(renderer: ReportRenderer, index: Int, onClose: () -> Unit) {
    val wPx = 1400
    val hPx = (wPx * ReportRenderer.PH / ReportRenderer.PW).toInt()
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(Unit) {
        bmp = withContext(Dispatchers.Default) {
            runCatching {
                Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888).also { b ->
                    val c = Canvas(b); val s = wPx / ReportRenderer.PW; c.scale(s, s); renderer.drawPage(c, index)
                }
            }.getOrNull()
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0xEE000000))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, z, _ ->
                        scale = (scale * z).coerceIn(1f, 5f)
                        offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val b = bmp
            if (b != null) Image(
                b.asImageBitmap(), null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                },
            ) else CircularProgressIndicator(color = Color.White)
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Text("Close ✕", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Pinch to zoom", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
            )
        }
    }
}
