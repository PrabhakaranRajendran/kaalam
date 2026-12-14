package com.prabhu.kaalam.ui

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prabhu.kaalam.data.DateMath
import com.prabhu.kaalam.data.TamilCalendar
import com.prabhu.kaalam.data.Texts
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hhmm = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** Picks a phone number from the phone's contacts (no contacts permission needed). */
@Composable
fun ContactPhoneButton(onPicked: (name: String, phone: String) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.query(
                uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME), null, null, null,
            )?.use { c -> if (c.moveToFirst()) onPicked(c.getString(1).orEmpty(), c.getString(0).orEmpty()) }
        }
    }
    IconButton(onClick = {
        AppState.allowExternal()
        runCatching { launcher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
    }) { Icon(Icons.Rounded.ContactPhone, "Pick from contacts", tint = K.Teal) }
}

@Composable
fun GroupField(value: String, groups: List<String>, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        PickerField("Group", value.ifBlank { "No group" }, Modifier.fillMaxWidth()) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("No group") }, onClick = { onChange(""); open = false })
            groups.forEach { g -> DropdownMenuItem(text = { Text(g) }, onClick = { onChange(g); open = false }) }
        }
    }
}

/** Star birthday inputs: date + time of birth → star and Tamil month (can be changed by hand). */
@Composable
fun StarFields(
    date: LocalDate?,
    onPickDate: () -> Unit,
    birthTime: String,
    onTime: (String) -> Unit,
    star: Int,
    month: Int,
    manual: Boolean,
    onStar: (star: Int, month: Int, manual: Boolean) -> Unit,
) {
    var pickTime by remember { mutableStateOf(false) }
    var pickStar by remember { mutableStateOf(false) }
    var pickMonth by remember { mutableStateOf(false) }
    val place = DateMath.starPlace
    val time = birthTime.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    val dayStars = remember(date) { date?.let { TamilCalendar.starsOfDay(it, place) } }

    // Work out the star and month automatically (unless changed by hand).
    LaunchedEffect(date, birthTime, manual) {
        if (manual || date == null) return@LaunchedEffect
        val m = TamilCalendar.monthOf(date, place)
        val s = if (time != null) TamilCalendar.starAtMoment(LocalDateTime.of(date, time)) else dayStars?.first ?: -1
        onStar(s, m, false)
    }

    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PickerField("Date of birth", date?.format(Texts.dMMMyyyy) ?: "Tap to choose", Modifier.weight(1f), onClick = onPickDate)
        PickerField("Birth time", time?.format(hhmm) ?: "Not known", Modifier.width(130.dp)) { pickTime = true }
    }
    if (date != null && time == null && dayStars?.second != null && !manual) {
        Text(
            "The star changed that day at ${dayStars.changeAt?.format(hhmm)}. Add the birth time, or choose:",
            fontSize = 12.sp, color = K.Muted, modifier = Modifier.padding(top = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            KChip("Before: ${TamilCalendar.starsEn[dayStars.first]}", star == dayStars.first, K.Star) { onStar(dayStars.first, month, true) }
            KChip("After: ${TamilCalendar.starsEn[dayStars.second]}", star == dayStars.second, K.Star) { onStar(dayStars.second, month, true) }
        }
    }
    Spacer(Modifier.height(10.dp))
    KCard(Modifier.fillMaxWidth(), color = K.StarBg) {
        Text("🌟 நட்சத்திரம் · Star", fontSize = 12.sp, color = K.StarInk, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (star in 0..26) TamilCalendar.starName(star) else "—", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { pickStar = true }) { Text("Change", color = K.StarInk) }
        }
        Text("📅 தமிழ் மாதம் · Tamil month", fontSize = 12.sp, color = K.StarInk, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (month in 0..11) TamilCalendar.monthName(month) else "—", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { pickMonth = true }) { Text("Change", color = K.StarInk) }
        }
        if (manual) Text("Set by you", fontSize = 11.sp, color = K.Muted)
        val next = if (star in 0..26 && month in 0..11)
            remember(star, month) { TamilCalendar.nextStarBirthday(month, star, LocalDate.now(), place, DateMath.starSecondIfTwice) } else null
        if (next != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Next star birthday: ${next.format(Texts.eeeeDMMMMyyyy)}",
                fontWeight = FontWeight.SemiBold, color = K.StarInk, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(K.Card).padding(10.dp),
            )
        }
        Text(
            "Worked out for ${place.name} (Lahiri). If your family panchangam says a different day, change the star or month above.",
            fontSize = 11.sp, color = K.Muted, modifier = Modifier.padding(top = 6.dp),
        )
    }

    if (pickTime) {
        val state = rememberTimePickerState(time?.hour ?: 6, time?.minute ?: 0, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Time of birth") },
            text = { TimePicker(state = state) },
            confirmButton = { TextButton(onClick = { onTime("%02d:%02d".format(state.hour, state.minute)); pickTime = false }) { Text("OK") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { onTime(""); pickTime = false }) { Text("Not known") }
                    TextButton(onClick = { pickTime = false }) { Text("Cancel") }
                }
            },
        )
    }
    if (pickStar) ListPickDialog("Choose the star", TamilCalendar.starsEn.indices.map { TamilCalendar.starName(it) }, star, { pickStar = false }) {
        onStar(it, month, true); pickStar = false
    }
    if (pickMonth) ListPickDialog("Choose the Tamil month", TamilCalendar.monthsEn.indices.map { TamilCalendar.monthName(it) }, month, { pickMonth = false }) {
        onStar(star, it, true); pickMonth = false
    }
}

@Composable
fun ListPickDialog(title: String, items: List<String>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(items.size) { i ->
                    Text(
                        items[i], fontSize = 15.sp,
                        fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == selected) K.Teal else K.Ink,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(i) }.padding(vertical = 10.dp, horizontal = 6.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
