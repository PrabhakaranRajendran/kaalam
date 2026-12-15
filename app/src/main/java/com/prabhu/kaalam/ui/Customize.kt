package com.prabhu.kaalam.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prabhu.kaalam.Boot
import com.prabhu.kaalam.art.Characters
import com.prabhu.kaalam.art.Mascot
import com.prabhu.kaalam.art.Motion
import com.prabhu.kaalam.data.AppData
import com.prabhu.kaalam.data.Repo
import com.prabhu.kaalam.data.Snapshots
import com.prabhu.kaalam.data.Store
import com.prabhu.kaalam.data.TamilCalendar
import com.prabhu.kaalam.security.Prefs
import com.prabhu.kaalam.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ============================ APPEARANCE ============================

@Composable
fun AppearanceScreen(nav: Nav) {
    val ctx = LocalContext.current
    var anim by remember { mutableStateOf(Prefs.animations) }
    var place by remember { mutableStateOf(Prefs.placeName) }
    var twice by remember { mutableStateOf(Prefs.starTwiceRule) }
    var placeOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Appearance", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // live preview
            Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp)).background(HeaderBrush)) {
                Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CharacterView(Prefs.mascot, Motion.DANCE, Modifier.size(90.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Kaalam", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("${ThemeState.accent.label} · ${ThemeState.mode.label}", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }
            }
            SectionTitle("Colour theme")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Accent.entries.forEach { a ->
                    val sel = ThemeState.accent == a
                    Column(
                        Modifier.width(100.dp).clip(RoundedCornerShape(16.dp)).background(K.Card)
                            .border(if (sel) 2.5.dp else 1.dp, if (sel) K.Teal else K.Line, RoundedCornerShape(16.dp))
                            .clickable { ThemeState.accent = a; Prefs.themeAccent = a.name; Widgets.refreshAll(ctx) }.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            listOf(a.mid, a.primary, a.dark).forEach { c -> Box(Modifier.size(22.dp).clip(CircleShape).background(Color(c))) }
                        }
                        Text(a.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center)
                    }
                }
            }
            SectionTitle("Light or dark")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Mode.entries.forEach { m -> KChip(m.label, ThemeState.mode == m) { ThemeState.mode = m; Prefs.themeMode = m.name } }
            }
            SectionTitle("Characters")
            KCard(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                NavRow(Icons.Rounded.Face, K.tint(K.Coral), "Characters", "Choose your default character, colours, or add your own", iconTint = K.CoralInk) { nav.go(Route.Characters) }
                ThinDivider()
                ToggleRow("Animations", "Characters move on screen and in the widget", anim) { anim = it; Prefs.animations = it }
            }
            SectionTitle("Star birthday (நட்சத்திர பிறந்தநாள்)")
            KCard(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                Box {
                    ValueRow("Calculate for", "Sunrise / sunset of this town", "$place ▾") { placeOpen = true }
                    DropdownMenu(expanded = placeOpen, onDismissRequest = { placeOpen = false }) {
                        TamilCalendar.places.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name) }, onClick = { place = p.name; Prefs.placeName = p.name; Boot.applyStarSettings(); placeOpen = false })
                        }
                    }
                }
                ThinDivider()
                Text("If the star comes twice in the Tamil month", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    KChip("Use the 2nd day (traditional)", twice != "FIRST") { twice = "SECOND"; Prefs.starTwiceRule = "SECOND"; Boot.applyStarSettings() }
                    KChip("Use the 1st day", twice == "FIRST") { twice = "FIRST"; Prefs.starTwiceRule = "FIRST"; Boot.applyStarSettings() }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

// ============================ CHARACTERS ============================

@Composable
fun CharactersScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(Prefs.mascot) }
    var motion by remember { mutableStateOf(Motion.WAVE) }
    var customs by remember { mutableStateOf(Characters.list(ctx)) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var importing by remember { mutableStateOf<Float?>(null) }
    var toDelete by remember { mutableStateOf<Characters.Custom?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) picked = uri }
    fun setDefault(ref: String) { current = ref; Prefs.mascot = ref; Widgets.refreshAll(ctx) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Characters", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(22.dp)).background(HeaderBrush), contentAlignment = Alignment.Center) {
                CharacterView(current, motion, Modifier.size(200.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Motion.entries.forEach { m -> KChip(m.label, motion == m) { motion = m } }
            }
            SectionTitle("Default character")
            CharacterPicker(current, customs, onPick = { setDefault(it) }, onManage = {
                AppState.allowExternal(); picker.launch(arrayOf("image/*", "video/*"))
            })
            val ref = Characters.parse(current)
            if (ref is Characters.Ref.Builtin) {
                SectionTitle("${ref.mascot.label} · colour")
                ColorSwatches(ref.body) { col -> setDefault(Characters.builtin(ref.mascot, col, ref.accent)) }
                Spacer(Modifier.height(8.dp))
                Text("Second colour", fontSize = 12.sp, color = K.Muted)
                Spacer(Modifier.height(6.dp))
                ColorSwatches(ref.accent) { col -> setDefault(Characters.builtin(ref.mascot, ref.body, col)) }
            }

            SectionTitle("My characters")
            Text(
                "Add your own picture, GIF or short video (up to 4 seconds are used). A plain background can be removed automatically. " +
                    "They stay on this phone.",
                fontSize = 12.sp, color = K.Muted,
            )
            Spacer(Modifier.height(10.dp))
            customs.forEach { c ->
                KCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = PaddingValues(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(K.TealLight)) {
                            CharacterView("c:${c.id}", Motion.WAVE, Modifier.fillMaxSize())
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(c.name, fontWeight = FontWeight.SemiBold)
                            Text(if (c.frames > 1) "${c.frames} frames · moving" else "Picture", fontSize = 12.sp, color = K.Muted)
                        }
                        TextButton(onClick = { setDefault("c:${c.id}") }) { Text(if (current == "c:${c.id}") "Default ✓" else "Use") }
                        IconButton(onClick = { toDelete = c }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = K.Red) }
                    }
                }
            }
            PrimaryButton("＋ Add picture, GIF or video", Modifier.fillMaxWidth(), loading = importing != null) {
                AppState.allowExternal(); picker.launch(arrayOf("image/*", "video/*"))
            }
            importing?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
            Spacer(Modifier.height(30.dp))
        }
    }

    picked?.let { uri ->
        var name by remember(uri) { mutableStateOf("My character ${customs.size + 1}") }
        var cut by remember(uri) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Add character") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, colors = kFieldColors(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                    ToggleRow("Remove plain background", "Best for plain white or single-colour backgrounds", cut) { cut = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    picked = null; importing = 0f
                    scope.launch {
                        try {
                            val c = withContext(Dispatchers.Default) { Characters.import(ctx, uri, name.ifBlank { "My character" }, cut) { p -> importing = p } }
                            Characters.invalidate()
                            customs = Characters.list(ctx)
                            setDefault("c:${c.id}")
                            Toast.makeText(ctx, "Added ${c.name}", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "Couldn't use that file: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                        importing = null
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete ${c.name}?") },
            confirmButton = {
                TextButton(onClick = {
                    Characters.delete(ctx, c.id); Characters.invalidate(); customs = Characters.list(ctx)
                    if (current == "c:${c.id}") setDefault(Characters.builtin(Mascot.CUPCAKE))
                    toDelete = null
                }) { Text("Delete", color = K.Red) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

// ============================ GROUPS ============================

@Composable
fun GroupsScreen(nav: Nav, data: AppData) {
    var newName by remember { mutableStateOf("") }
    var toRemove by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Groups", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Use groups to filter people and in Reports. Set a person's group with ✎ on their page.", fontSize = 13.sp, color = K.Muted)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    newName, { newName = it }, label = { Text("New group (e.g. Temple, School)") }, singleLine = true,
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), colors = kFieldColors(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Spacer(Modifier.width(8.dp))
                PrimaryButton("Add", enabled = newName.isNotBlank()) { Repo.addGroup(newName); newName = "" }
            }
            Spacer(Modifier.height(12.dp))
            if (data.groups.isNotEmpty()) KCard(padding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) {
                data.groups.forEachIndexed { i, g ->
                    if (i > 0) ThinDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("👥  $g", modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Text("${data.people.count { it.group == g }} people", fontSize = 12.sp, color = K.Muted)
                        IconButton(onClick = { toRemove = g }) { Icon(Icons.Rounded.Close, "Remove", tint = K.Muted) }
                    }
                }
            }
        }
    }
    toRemove?.let { g ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove group “$g”?") },
            text = { Text("The people stay in Kaalam — they just won't be in a group.") },
            confirmButton = { TextButton(onClick = { Repo.removeGroup(g); toRemove = null }) { Text("Remove", color = K.Red) } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}

// ============================ COPIES ON THIS PHONE ============================

@Composable
fun SnapshotsScreen(nav: Nav) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Snapshots.list(ctx)) }
    var chosen by remember { mutableStateOf<Snapshots.Snap?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Copies on this phone", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                "Kaalam keeps a copy of your list every day (last 14 days) and before every restore — besides Google Drive. " +
                    "Use one if something went wrong.",
                fontSize = 13.sp, color = K.Muted,
            )
            Spacer(Modifier.height(12.dp))
            if (list.isEmpty()) EmptyState("🗂️", "No copies yet", "The first copy is made today.")
            list.forEach { s ->
                KCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { chosen = s }) {
                    Text(s.label, fontWeight = FontWeight.SemiBold)
                    Text("${s.people} people", fontSize = 12.sp, color = K.Muted)
                }
            }
        }
    }
    chosen?.let { s ->
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text("Restore this copy?") },
            text = { Text("${s.label}\n${s.people} people.\n\nYour current list is saved as a copy first, so you can come back to it.") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { Repo.replaceAll(Store.fromJson(s.file.readText())) }
                        .onSuccess { Toast.makeText(ctx, "Restored", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(ctx, "That copy couldn't be read", Toast.LENGTH_LONG).show() }
                    chosen = null; list = Snapshots.list(ctx)
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Cancel") } },
        )
    }
}

// ============================ MY WISH VIDEOS ============================

@Composable
fun WishVideosScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf(com.prabhu.kaalam.wish.WishVideos.list(ctx)) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<com.prabhu.kaalam.wish.WishVideos.Video?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) picked = u }
    val kinds = listOf("any" to "Any wish", "birthday" to "🎂 Birthdays", "anniversary" to "💍 Anniversaries", "star" to "🌟 Star birthdays", "custom" to "⭐ Custom")

    Column(Modifier.fillMaxSize()) {
        TopBar("My wish videos", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                "Make a short video in Gemini (or any app) and save it to your phone. Add it here once — then on any person's " +
                    "Send wish › 🎥 My video, Kaalam adds their name, age, photo and an effect on top and sends it on WhatsApp. " +
                    "Videos stay on this phone.",
                fontSize = 13.sp, color = K.Muted,
            )
            Spacer(Modifier.height(12.dp))
            list.forEach { v ->
                val thumb = remember(v.id) { com.prabhu.kaalam.wish.WishVideos.thumbnail(v) }
                KCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = PaddingValues(8.dp), onClick = { editing = v }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(96.dp).height(56.dp).clip(RoundedCornerShape(10.dp)).background(K.Line), contentAlignment = Alignment.Center) {
                            if (thumb != null) androidx.compose.foundation.Image(
                                thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                            Text("▶", color = Color.White)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(v.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${kinds.firstOrNull { it.first == v.kind }?.second ?: "Any wish"} · ${v.durationMs / 1000}s", fontSize = 12.sp, color = K.Muted)
                        }
                        Icon(Icons.Rounded.DeleteOutline, "Edit", tint = K.Muted)
                    }
                }
            }
            PrimaryButton("＋ Add a video", Modifier.fillMaxWidth(), loading = busy) { AppState.allowExternal(); picker.launch(arrayOf("video/*")) }
            Spacer(Modifier.height(30.dp))
        }
    }
    picked?.let { uri ->
        var name by remember(uri) { mutableStateOf("Wish video ${list.size + 1}") }
        var kind by remember(uri) { mutableStateOf("any") }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Add wish video") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, colors = kFieldColors())
                    Spacer(Modifier.height(10.dp))
                    ChipRow(kinds, kind) { kind = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    picked = null; busy = true
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { com.prabhu.kaalam.wish.WishVideos.import(ctx, uri, name.ifBlank { "Wish video" }, kind) } }
                            .onFailure { Toast.makeText(ctx, "Couldn't use that video: ${it.message}", Toast.LENGTH_LONG).show() }
                        list = com.prabhu.kaalam.wish.WishVideos.list(ctx); busy = false
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
    editing?.let { v ->
        var name by remember(v.id) { mutableStateOf(v.name) }
        var kind by remember(v.id) { mutableStateOf(v.kind) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Wish video") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, colors = kFieldColors())
                    Spacer(Modifier.height(10.dp))
                    ChipRow(kinds, kind) { kind = it }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = {
                        com.prabhu.kaalam.wish.WishVideos.delete(v); list = com.prabhu.kaalam.wish.WishVideos.list(ctx); editing = null
                    }) { Text("Delete this video", color = K.Red) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    com.prabhu.kaalam.wish.WishVideos.update(v, name.ifBlank { v.name }, kind); list = com.prabhu.kaalam.wish.WishVideos.list(ctx); editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}
