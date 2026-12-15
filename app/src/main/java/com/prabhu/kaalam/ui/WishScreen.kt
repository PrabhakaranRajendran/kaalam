package com.prabhu.kaalam.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prabhu.kaalam.MainActivity
import com.prabhu.kaalam.art.Characters
import com.prabhu.kaalam.art.Effect
import com.prabhu.kaalam.art.MASCOT_COLORS
import com.prabhu.kaalam.art.Mascot
import com.prabhu.kaalam.art.Motion
import com.prabhu.kaalam.art.VideoExporter
import com.prabhu.kaalam.art.WishAnimation
import com.prabhu.kaalam.art.WishStyle
import com.prabhu.kaalam.security.Prefs
import com.prabhu.kaalam.wish.VideoComposer
import com.prabhu.kaalam.wish.VideoOverlay
import com.prabhu.kaalam.wish.WishVideos
import kotlin.math.min
import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.data.DateMath
import com.prabhu.kaalam.data.EventType
import com.prabhu.kaalam.data.Person
import com.prabhu.kaalam.data.Repo
import com.prabhu.kaalam.wish.PhotoStore
import com.prabhu.kaalam.wish.WishCard
import com.prabhu.kaalam.wish.Wishes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Opens the photo picker and saves the chosen picture for a person. */
@Composable
fun rememberPhotoPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri)
    }
    return {
        AppState.allowExternal()
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

/** Saves a picked photo for an existing person (off the main thread). */
fun savePhoto(ctx: android.content.Context, personId: String, uri: Uri) {
    Repo.scope.launch {
        val v = PhotoStore.save(ctx, personId, uri)
        withContext(Dispatchers.Main) {
            if (v > 0) Repo.setPhoto(personId, v)
            else Toast.makeText(ctx, "Couldn't read that picture", Toast.LENGTH_SHORT).show()
        }
    }
}

// ============================ WISH COMPOSER ============================

@Composable
fun WishScreen(nav: Nav, data: AppData, personId: String, eventId: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val person = data.people.firstOrNull { it.id == personId }
    val event = person?.events?.firstOrNull { it.id == eventId } ?: person?.let { p ->
        val today = LocalDate.now()
        p.events.minByOrNull { DateMath.next(it, today)?.toEpochDay() ?: Long.MAX_VALUE }
    }
    if (person == null || event == null) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val today = LocalDate.now()
    val next = DateMath.next(event, today)
    val from = data.profile.name.trim().split(" ").firstOrNull().orEmpty()
    val templates = Wishes.templates(event.type)
    val saved = data.wishDefaults[event.type.key]

    var mode by rememberSaveable { mutableStateOf(Prefs.wishMode) }
    val video = mode == "anim"
    val myVideo = mode == "myvideo"
    var videos by remember { mutableStateOf(WishVideos.list(ctx)) }
    var videoId by rememberSaveable { mutableStateOf(Prefs.lastWishVideo) }
    val chosenVideo = videos.firstOrNull { it.id == videoId } ?: videos.firstOrNull { it.kind == event.type.key || it.kind == "any" }
    var vText by rememberSaveable { mutableStateOf(Prefs.myVideoText) }
    var vPhoto by rememberSaveable { mutableStateOf(Prefs.myVideoPhoto) }
    var vEffect by rememberSaveable { mutableStateOf(Prefs.myVideoEffect) }
    var vPreview by remember { mutableStateOf<Bitmap?>(null) }
    var pickedVideo by remember { mutableStateOf<Uri?>(null) }
    var importing by remember { mutableStateOf(false) }
    var offerOriginal by remember { mutableStateOf(false) }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) pickedVideo = u }
    fun overlayFor(theme: WishCard.Theme, title: String): VideoOverlay {
        val eff = runCatching { Effect.valueOf(vEffect) }.getOrNull()
        val effAnim = eff?.let { WishAnimation(ctx, person, event, next, WishStyle(theme, it, Characters.NONE, Motion.WAVE, ""), from) }
        return VideoOverlay(ctx, person, event, next, title, from, theme, vText, vPhoto, effAnim)
    }
    var themeName by rememberSaveable { mutableStateOf(WishCard.defaultTheme(event.type).name) }
    val theme = WishCard.Theme.valueOf(themeName)
    var effectName by rememberSaveable { mutableStateOf(Prefs.wishEffect) }
    val effect = runCatching { Effect.valueOf(effectName) }.getOrDefault(Effect.CONFETTI)
    var motionName by rememberSaveable { mutableStateOf(Prefs.wishMotion) }
    val motion = runCatching { Motion.valueOf(motionName) }.getOrDefault(Motion.WAVE)
    var character by rememberSaveable { mutableStateOf(Prefs.mascot) }
    var seconds by rememberSaveable { mutableIntStateOf(Prefs.wishSeconds) }
    var title by rememberSaveable { mutableStateOf("") }
    var attach by rememberSaveable { mutableStateOf(true) }
    var message by rememberSaveable { mutableStateOf(Wishes.fill(saved ?: templates.first().text, person, event, next, from)) }
    var card by remember { mutableStateOf<Bitmap?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val pickPhoto = rememberPhotoPicker { savePhoto(ctx, person.id, it) }
    val customs = remember(nav.stack.size) { Characters.list(ctx) }

    val style = WishStyle(theme, effect, character, motion, title, seconds)
    val anim = remember(style, person.photo, person.name, event) { WishAnimation(ctx, person, event, next, style, from) }

    LaunchedEffect(themeName, person.photo, person.name, event, title, character, mode) {
        if (mode == "picture") card = withContext(Dispatchers.Default) { WishCard.render(ctx, person, event, next, theme, from, title, character) }
    }
    // Preview for "My video": one frame of your video with the greeting on top.
    LaunchedEffect(mode, chosenVideo?.id, vText, vPhoto, vEffect, themeName, title, person.photo) {
        val v = chosenVideo
        if (!myVideo || v == null) { vPreview = null; return@LaunchedEffect }
        vPreview = withContext(Dispatchers.Default) {
            runCatching {
                val f = WishVideos.frameAt(v, min(3000L, v.durationMs / 2)) ?: return@runCatching null
                val b = f.copy(Bitmap.Config.ARGB_8888, true)
                overlayFor(theme, title).draw(android.graphics.Canvas(b), 3.2f, b.width.toFloat(), b.height.toFloat())
                b
            }.getOrNull()
        }
    }

    fun send(otherApps: Boolean) {
        error = null
        Prefs.wishMode = mode; Prefs.wishVideo = video; Prefs.wishEffect = effectName
        Prefs.myVideoText = vText; Prefs.myVideoPhoto = vPhoto; Prefs.myVideoEffect = vEffect; Prefs.lastWishVideo = chosenVideo?.id
 Prefs.wishMotion = motionName; Prefs.mascot = character; Prefs.wishSeconds = seconds
        scope.launch {
            try {
                var mime = "image/jpeg"
                val uri: Uri? = when {
                    !attach -> null
                    myVideo -> {
                        val v = chosenVideo ?: error("Add a video first")
                        mime = "video/mp4"
                        val f = WishCard.newShareFile(ctx, "mp4")
                        if (!vText && !vPhoto && vEffect == "NONE") {
                            withContext(Dispatchers.IO) { v.file.copyTo(f, overwrite = true) }
                        } else {
                            progress = 0f
                            val ov = overlayFor(theme, title)
                            withContext(Dispatchers.Default) { VideoComposer.compose(v, ov, f) { p -> progress = p } }
                        }
                        WishCard.uriFor(ctx, f)
                    }
                    video -> {
                        progress = 0f
                        val f = WishCard.newShareFile(ctx, "mp4")
                        withContext(Dispatchers.Default) {
                            VideoExporter.export(WishAnimation(ctx, person, event, next, style, from), f) { p -> progress = p }
                        }
                        mime = "video/mp4"
                        WishCard.uriFor(ctx, f)
                    }
                    else -> card?.let { withContext(Dispatchers.IO) { WishCard.share(ctx, it) } }
                }
                progress = null
                Repo.logWish(person.id, event.id, if (!attach) "text" else if (video) "video" else if (myVideo) "myvideo" else "picture")
                (ctx as? MainActivity)?.openExternal(Wishes.intent(ctx, person.phone, message, uri, otherApps, mime))
            } catch (e: Exception) {
                progress = null
                error = "Couldn't make the video on this phone (${e.message ?: "error"})." +
                    if (myVideo) " You can send your video without the greeting instead." else " Switch to Picture and try again."
                if (myVideo && chosenVideo != null) offerOriginal = true
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Send wish", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // Video or picture
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(K.Card).border(1.dp, K.Line, RoundedCornerShape(12.dp)).padding(3.dp),
            ) {
                listOf("anim" to "🎬 Animated", "myvideo" to "🎥 My video", "picture" to "🖼️ Picture").forEach { (v, label) ->
                    Text(
                        label, textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        color = if (mode == v) Color.White else K.Muted,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (mode == v) K.Teal else Color.Transparent)
                            .clickable { mode = v }.padding(vertical = 9.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (attach) {
                val ratio = if (myVideo && chosenVideo != null && chosenVideo.height > 0) chosenVideo.width / chosenVideo.height.toFloat()
                else if (myVideo) 16f / 9f else WishAnimation.W / WishAnimation.H.toFloat()
                Box(
                    Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(18.dp)).background(K.TealLight),
                    contentAlignment = Alignment.Center,
                ) {
                    if (myVideo) {
                        val b = vPreview
                        when {
                            chosenVideo == null -> Text("Add your first video below 👇", color = K.Muted)
                            b != null -> Image(b.asImageBitmap(), "Your video with the greeting", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            else -> CircularProgressIndicator()
                        }
                    } else if (video) AnimatedWishPreview(anim, Modifier.fillMaxSize())
                    else {
                        val b = card
                        if (b != null) Image(b.asImageBitmap(), "Greeting card", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        else CircularProgressIndicator()
                    }
                    progress?.let { p ->
                        Column(
                            Modifier.fillMaxSize().background(Color(0x99000000)), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("Making your video… ${(p * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.SemiBold)
                            LinearProgressIndicator(progress = { p }, modifier = Modifier.padding(16.dp).fillMaxWidth(0.7f), color = Color.White)
                        }
                    }
                }
            }

            if (myVideo) {
                SectionTitle("My wish videos")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    videos.forEach { v ->
                        val sel = v.id == chosenVideo?.id
                        val thumb = remember(v.id) { WishVideos.thumbnail(v) }
                        Column(
                            Modifier.width(110.dp).clip(RoundedCornerShape(14.dp)).background(K.Card)
                                .border(if (sel) 2.5.dp else 1.dp, if (sel) K.Teal else K.Line, RoundedCornerShape(14.dp))
                                .clickable { videoId = v.id }.padding(4.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)).background(K.Line), contentAlignment = Alignment.Center) {
                                if (thumb != null) Image(thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Text("▶", color = Color.White, fontSize = 18.sp)
                            }
                            Text(v.name, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(4.dp))
                        }
                    }
                    Box(
                        Modifier.width(110.dp).height(92.dp).clip(RoundedCornerShape(14.dp)).background(K.Card)
                            .border(1.dp, K.Line, RoundedCornerShape(14.dp))
                            .clickable { AppState.allowExternal(); videoPicker.launch(arrayOf("video/*")) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (importing) CircularProgressIndicator(Modifier.size(24.dp))
                        else Text("＋ Add\nvideo", color = K.Teal, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontSize = 13.sp)
                    }
                }
                Text(
                    "Make a video in Gemini (or any app), save it to your phone, and add it here once. Manage them in Admin › My wish videos.",
                    fontSize = 12.sp, color = K.Muted, modifier = Modifier.padding(top = 6.dp),
                )
                SectionTitle("On top of the video")
                KCard(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                    ToggleRow("Greeting, name and age", "Shown at the bottom after a moment", vText) { vText = it }
                    ThinDivider()
                    ToggleRow("Their photo", if (person.photo > 0) "In a circle next to the name" else "Add a photo below first", vPhoto && person.photo > 0, enabled = person.photo > 0) { vPhoto = it }
                }
                SectionTitle("Effect")
                ChipRow(listOf("NONE" to "None") + Effect.entries.map { it.name to "${it.emoji} ${it.label}" }, vEffect) { vEffect = it }
                Text("The video keeps its own sound.", fontSize = 12.sp, color = K.Muted, modifier = Modifier.padding(top = 6.dp))
            }
            if (!myVideo) SectionTitle("Character")
            if (!myVideo) CharacterPicker(character, customs, onPick = { character = it }, onManage = { nav.go(Route.Characters) })
            val ref = Characters.parse(character)
            if (!myVideo && ref is Characters.Ref.Builtin) {
                Spacer(Modifier.height(8.dp))
                ColorSwatches(ref.body) { col -> character = Characters.builtin(ref.mascot, col, ref.accent) }
            }
            if (video) {
                SectionTitle("Movement")
                ChipRow(Motion.entries.map { it.name to it.label }, motionName) { motionName = it }
                SectionTitle("Effect")
                ChipRow(Effect.entries.map { it.name to "${it.emoji} ${it.label}" }, effectName) { effectName = it }
            }
            SectionTitle("Colours")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                WishCard.Theme.entries.forEach { t ->
                    KChip(t.label, t.name == themeName, Color(t.top.toInt())) { themeName = t.name }
                }
            }
            if (video) {
                SectionTitle("Length")
                ChipRow(listOf("6" to "6 sec", "8" to "8 sec", "10" to "10 sec", "12" to "12 sec"), seconds.toString()) { seconds = it.toInt() }
            }
            SectionTitle("Card title")
            OutlinedTextField(
                title, { title = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(WishCard.headline(event)) }, shape = RoundedCornerShape(12.dp), colors = kFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(if (person.photo > 0) "📷 Change photo" else "📷 Add photo", Modifier.weight(1f)) { pickPhoto() }
                if (person.photo > 0) SoftButton("Remove photo", Modifier.weight(1f)) {
                    PhotoStore.delete(ctx, person.id); Repo.setPhoto(person.id, 0)
                }
            }
            KCard(Modifier.fillMaxWidth().padding(top = 12.dp), padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                ToggleRow(if (video || myVideo) "Attach the video" else "Attach the picture", "Sent together with your message", attach) { attach = it }
            }

            FieldLabel("Message")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                if (saved != null) KChip("My default", false, K.Teal) { message = Wishes.fill(saved, person, event, next, from) }
                templates.forEach { t ->
                    KChip(t.label, false) { message = Wishes.fill(t.text, person, event, next, from) }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                message, { message = it }, modifier = Modifier.fillMaxWidth(), minLines = 4,
                shape = RoundedCornerShape(12.dp), colors = kFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            TextButton(onClick = {
                var t = message.replace(person.name.trim(), "{name}")
                if (from.isNotBlank()) t = t.replace(from, "{from}")
                Repo.setWishDefault(event.type, t)
                Toast.makeText(ctx, "Saved as your default ${event.type.label.lowercase()} message", Toast.LENGTH_SHORT).show()
            }) { Text("☆ Save as my default ${event.type.label.lowercase()} message", color = K.Teal, fontSize = 13.sp) }

            if (person.phone.isBlank()) {
                Text(
                    "No phone number saved for ${person.name}, so WhatsApp will ask you to pick the chat. Add it with ✎ on their page.",
                    fontSize = 12.sp, color = K.Muted,
                )
            }
            ErrorText(error)
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().background(K.Card).navigationBarsPadding().padding(16.dp)) {
            PrimaryButton(
                if (Wishes.whatsAppPackage(ctx) != null) "💬 Send on WhatsApp" else "Send wish",
                Modifier.fillMaxWidth(), color = K.WhatsApp, loading = progress != null, enabled = message.isNotBlank(),
            ) { send(false) }
            TextButton(onClick = { send(true) }, enabled = progress == null, modifier = Modifier.fillMaxWidth()) { Text("Share to other apps", color = K.Teal) }
        }
    }
    pickedVideo?.let { uri ->
        var name by remember(uri) { mutableStateOf("Wish video ${videos.size + 1}") }
        var kind by remember(uri) { mutableStateOf("any") }
        AlertDialog(
            onDismissRequest = { pickedVideo = null },
            title = { Text("Add wish video") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, colors = kFieldColors())
                    Spacer(Modifier.height(10.dp))
                    Text("Use it for", fontSize = 12.sp, color = K.Muted)
                    Spacer(Modifier.height(6.dp))
                    ChipRow(listOf("any" to "Any wish", "birthday" to "🎂 Birthdays", "anniversary" to "💍 Anniversaries", "star" to "🌟 Star birthdays", "custom" to "⭐ Custom"), kind) { kind = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pickedVideo = null; importing = true
                    scope.launch {
                        try {
                            val v = withContext(Dispatchers.IO) { WishVideos.import(ctx, uri, name.ifBlank { "Wish video" }, kind) }
                            videos = WishVideos.list(ctx); videoId = v.id
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "Couldn't use that video: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                        importing = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { pickedVideo = null }) { Text("Cancel") } },
        )
    }
    if (offerOriginal) AlertDialog(
        onDismissRequest = { offerOriginal = false },
        title = { Text("Send the video as it is?") },
        text = { Text("Your phone couldn't add the greeting on top. Kaalam can send your video without it, with your message.") },
        confirmButton = {
            TextButton(onClick = {
                offerOriginal = false
                val v = chosenVideo ?: return@TextButton
                scope.launch {
                    val f = WishCard.newShareFile(ctx, "mp4")
                    withContext(Dispatchers.IO) { v.file.copyTo(f, overwrite = true) }
                    Repo.logWish(person.id, event.id, "myvideo")
                    (ctx as? MainActivity)?.openExternal(Wishes.intent(ctx, person.phone, message, WishCard.uriFor(ctx, f), false, "video/mp4"))
                }
            }) { Text("Send video") }
        },
        dismissButton = { TextButton(onClick = { offerOriginal = false }) { Text("Cancel") } },
    )

}

/** Plays a [WishAnimation] live. */
@Composable
fun AnimatedWishPreview(anim: WishAnimation, modifier: Modifier = Modifier) {
    var t by remember(anim) { mutableFloatStateOf(0f) }
    LaunchedEffect(anim) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> t = ((now - start) / 1e9f) % anim.style.seconds }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val tt = t
        drawIntoCanvas { anim.draw(it.nativeCanvas, tt, size.width.toInt(), size.height.toInt()) }
    }
}

@Composable
fun ChipRow(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        options.forEach { (key, label) -> KChip(label, key == selected) { onPick(key) } }
    }
}

@Composable
fun ColorSwatches(selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        MASCOT_COLORS.forEach { col ->
            val sel = col == selected
            Box(
                Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (col == 0) K.Line else Color(col))
                    .border(if (sel) 3.dp else 1.dp, if (sel) K.Teal else K.Line, androidx.compose.foundation.shape.CircleShape)
                    .clickable { onPick(col) },
                contentAlignment = Alignment.Center,
            ) { if (col == 0) Text("↺", fontSize = 14.sp, color = K.Muted) }
        }
    }
}

/** Live, animated character. */
@Composable
fun CharacterView(ref: String, motion: Motion, modifier: Modifier = Modifier, animate: Boolean = true) {
    val ctx = LocalContext.current
    var t by remember { mutableFloatStateOf(0.4f) }
    if (animate && Prefs.animations) LaunchedEffect(ref, motion) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> t = (now - start) / 1e9f }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val tt = t
        drawIntoCanvas {
            Characters.draw(ctx, it.nativeCanvas, ref, motion, tt, size.width / 2, size.height * 0.95f, size.height * 0.86f)
        }
    }
}

@Composable
fun CharacterPicker(selected: String, customs: List<Characters.Custom>, onPick: (String) -> Unit, onManage: () -> Unit) {
    val sel = Characters.parse(selected)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        Mascot.entries.forEach { m ->
            val isSel = sel is Characters.Ref.Builtin && sel.mascot == m
            val ref = if (isSel) selected else Characters.builtin(m)
            PickTile(isSel, onClick = { onPick(ref) }) { CharacterView(ref, Motion.WAVE, Modifier.fillMaxSize(), animate = isSel) }
        }
        customs.forEach { c ->
            val ref = "c:${c.id}"
            val isSel = sel is Characters.Ref.Own && sel.id == c.id
            PickTile(isSel, onClick = { onPick(ref) }) { CharacterView(ref, Motion.WAVE, Modifier.fillMaxSize(), animate = isSel) }
        }
        PickTile(sel is Characters.Ref.Nothing, onClick = { onPick(Characters.NONE) }) {
            Text("None", fontSize = 12.sp, color = K.Muted)
        }
        PickTile(false, onClick = onManage) {
            Text("＋ My\ncharacters", fontSize = 11.sp, color = K.Teal, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PickTile(selected: Boolean, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)).background(K.Card)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) K.Teal else K.Line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(4.dp),
        contentAlignment = Alignment.Center, content = content,
    )
}

// ============================ DEFAULT MESSAGES (Admin) ============================

@Composable
fun WishTemplatesScreen(nav: Nav, data: AppData) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Wish messages", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                "Your default WhatsApp message for each kind of event. You can still change it before sending.\n" +
                    "Use {name}, {age} (e.g. 34th), {event} and {from} (your name).",
                fontSize = 13.sp, color = K.Muted,
            )
            EventType.entries.forEach { t ->
                var text by remember(data.wishDefaults[t.key]) { mutableStateOf(data.wishDefaults[t.key] ?: Wishes.templates(t).first().text) }
                SectionTitle("${t.emoji} ${t.label}")
                OutlinedTextField(
                    text, { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                    shape = RoundedCornerShape(12.dp), colors = kFieldColors(),
                )
                Row {
                    TextButton(onClick = {
                        Repo.setWishDefault(t, text)
                        Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
                    }) { Text("Save", color = K.Teal, fontWeight = FontWeight.SemiBold) }
                    TextButton(onClick = {
                        Repo.setWishDefault(t, null)
                        text = Wishes.templates(t).first().text
                    }) { Text("Reset", color = K.Muted) }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** Avatar that shows the person's photo when they have one. */
@Composable
fun PersonPhotoAvatar(p: Person, size: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp, fontSize: Int) {
    val ctx = LocalContext.current
    val bmp = remember(p.id, p.photo) { PhotoStore.bitmap(ctx, p) }
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(), p.name, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(RoundedCornerShape(corner)),
        )
    } else Avatar(p.name, p.color, size, corner, fontSize)
}
