package com.consolegaming.admin.ui

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.data.Booking
import com.consolegaming.admin.data.D
import com.consolegaming.admin.data.Status
import com.consolegaming.admin.data.inr
import java.time.LocalDate

val CardShape = RoundedCornerShape(18.dp)

@Composable
fun CGCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: Color = C.Line,
    color: Color = C.Surface,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val m = modifier.fillMaxWidth().let { if (onClick != null) it.pressScale(interaction, 0.985f) else it }
    if (onClick != null) {
        Surface(onClick = onClick, interactionSource = interaction, shape = CardShape, color = color,
            border = BorderStroke(1.dp, border), shadowElevation = 0.5.dp, modifier = m) {
            Column(Modifier.padding(padding), content = content)
        }
    } else {
        Surface(shape = CardShape, color = color, border = BorderStroke(1.dp, border), shadowElevation = 0.5.dp, modifier = m) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

fun statusColors(s: Status): Pair<Color, Color> = when (s) {
    Status.PAYMENT -> C.Amber to C.AmberSoft
    Status.CONFIRMED -> C.Blue to C.BlueSoft
    Status.ACTIVE -> C.Purple to C.PurpleSoft
    Status.RETURNED -> C.Green to C.GreenSoft
    Status.REJECTED -> C.Red to C.RedSoft
    Status.CANCELLED -> C.Muted to C.Surface2
}

@Composable
fun StatusChip(s: Status) {
    val (fg, bg) = statusColors(s)
    Row(
        Modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text(s.label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun Flag(text: String, fg: Color, bg: Color) {
    Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun BookingFlags(b: Booking) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (b.isOverdue) Flag("OVERDUE ${b.overdueDays} DAY${if (b.overdueDays > 1) "S" else ""}", Color.White, C.Red)
        if (b.dueToday) Flag("RETURN TODAY", C.Amber, C.AmberSoft)
        if (b.pickupToday) Flag("PICKUP TODAY", C.Blue, C.BlueSoft)
        if (b.pickupMissed) Flag("PICKUP PENDING", C.Amber, C.AmberSoft)
        if (b.isRefunded) Flag("REFUNDED ${inr(b.refundAmount)}", C.Purple, C.PurpleSoft)
        if (b.cashDue && b.status != Status.CANCELLED && b.status != Status.REJECTED) Flag("CASH DUE", C.Green, C.GreenSoft)
    }
}

@Composable
fun BookingRow(b: Booking, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val border = when { b.isOverdue -> Color(0xFFF5C2BD); b.status == Status.PAYMENT -> Color(0xFFF1D9A8); else -> C.Line }
    CGCard(modifier, onClick = onClick, border = border, color = if (b.isOverdue) Color(0xFFFFFBFA) else C.Surface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.customerName.ifEmpty { "—" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            StatusChip(b.status)
        }
        Spacer(Modifier.height(4.dp))
        Text("${b.bundleName} · ${D.short(b.start)} – ${D.short(b.end)} · ${b.days}d", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(inr(b.total), fontWeight = FontWeight.ExtraBold, color = C.Ink, fontSize = 15.sp)
            Spacer(Modifier.width(10.dp))
            BookingFlags(b)
            Spacer(Modifier.weight(1f))
            Text(b.id + if (b.source == "manual") " · offline" else "", style = MaterialTheme.typography.labelSmall, color = C.Dim)
        }
    }
}

@Composable
fun PageTitle(title: String, sub: String? = null, action: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, fontSize = 14.sp)
        }
        action?.invoke()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 20.dp, bottom = 8.dp))
}

@Composable
fun KV(k: String, v: String, bold: Boolean = false, vColor: Color = C.Ink) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(k, color = C.Muted, fontSize = 14.sp, modifier = Modifier.padding(end = 12.dp))
        Text(v, color = vColor, fontSize = 14.sp, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
fun CGButton(
    text: String, modifier: Modifier = Modifier, icon: ImageVector? = null,
    color: Color = C.Blue, content: Color = Color.White, border: Color? = null,
    enabled: Boolean = true, busy: Boolean = false, height: Dp = 50.dp, onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, enabled = enabled && !busy, interactionSource = interaction,
        shape = RoundedCornerShape(14.dp), color = if (enabled) color else Color(0xFFE9ECF1),
        border = border?.let { BorderStroke(1.dp, it) },
        modifier = modifier.height(height).pressScale(interaction),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = content, strokeWidth = 2.dp)
            else if (icon != null) Icon(icon, null, tint = if (enabled) content else C.Dim, modifier = Modifier.size(19.dp))
            if (busy || icon != null) Spacer(Modifier.width(8.dp))
            Text(text, color = if (enabled) content else C.Dim, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
        }
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) =
    CGButton(text, modifier, icon, color = C.Surface, content = C.Ink, border = C.Line, onClick = onClick)

@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    placeholder: String = "", number: Boolean = false, phone: Boolean = false,
    singleLine: Boolean = true, minLines: Int = 1, enabled: Boolean = true,
) {
    Column(modifier.padding(top = 12.dp)) {
        if (label.isNotEmpty()) Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(bottom = 6.dp))
        OutlinedTextField(
            value = value, onValueChange = onChange, enabled = enabled,
            placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, color = C.Dim) },
            singleLine = singleLine, minLines = minLines,
            keyboardOptions = KeyboardOptions(keyboardType = when { number -> KeyboardType.Number; phone -> KeyboardType.Phone; else -> KeyboardType.Text }),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = C.Line, focusedBorderColor = C.Blue,
                unfocusedContainerColor = C.Surface, focusedContainerColor = C.Surface),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.5.sp, color = C.Ink, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Green, checkedThumbColor = Color.White,
            uncheckedTrackColor = C.Line, uncheckedBorderColor = C.Line, uncheckedThumbColor = Color.White))
    }
}

@Composable
fun DateField(label: String, value: String, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(modifier.padding(top = 12.dp)) {
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(bottom = 6.dp))
        Surface(
            onClick = { pickDate(ctx, value, onChange) }, enabled = enabled,
            shape = RoundedCornerShape(12.dp), color = if (enabled) C.Surface else C.Surface2, border = BorderStroke(1.dp, C.Line),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) {
            Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                Text(if (value.isEmpty()) "Select date" else D.long(value), color = if (value.isEmpty()) C.Dim else C.Ink, fontSize = 15.sp)
            }
        }
    }
}

fun pickDate(ctx: Context, current: String, onPick: (String) -> Unit) {
    val d = D.parse(current) ?: LocalDate.now()
    DatePickerDialog(ctx, { _, y, m, day -> onPick(LocalDate.of(y, m + 1, day).toString()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
}

@Composable
fun EmptyState(icon: ImageVector, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = C.Dim, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(8.dp))
        Text(text, color = C.Muted, textAlign = TextAlign.Center)
    }
}

/** Number that counts up when it first appears or changes. */
@Composable
fun AnimatedNumber(value: Int, money: Boolean, fontSize: androidx.compose.ui.unit.TextUnit, color: Color) {
    val v by animateIntAsState(value, tween(700), label = "count")
    Text(if (money) inr(v) else String.format(java.util.Locale("en", "IN"), "%,d", v),
        fontSize = fontSize, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
}

/** Loads a base64 image lazily and fades it in. */
@Composable
fun AsyncDataImage(key: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, load: suspend () -> String) {
    val img by produceState<ImageBitmap?>(null, key) {
        value = runCatching { Images.decode(key, load()) }.getOrNull()
    }
    Box(modifier.background(C.Surface2)) {
        AnimatedVisibility(img != null, enter = fadeIn(tween(350)), modifier = Modifier.fillMaxSize()) {
            img?.let { Image(it, null, contentScale = contentScale, modifier = Modifier.fillMaxSize()) }
        }
    }
}

fun openUrl(ctx: Context, url: String) = runCatching {
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
fun callPhone(ctx: Context, phone: String) = runCatching {
    ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+91$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
/** Opens a WhatsApp chat. If both WhatsApp and WhatsApp Business are installed, asks which one to use. */
fun whatsapp(ctx: Context, phone: String, text: String) {
    val p = phone.filter { it.isDigit() }
    val num = if (p.length == 10) "91$p" else p
    val uri = Uri.parse("https://api.whatsapp.com/send?phone=$num&text=" + Uri.encode(text))
    fun installed(pkg: String) = runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)
    val apps = listOf("com.whatsapp" to "WhatsApp", "com.whatsapp.w4b" to "WhatsApp Business").filter { installed(it.first) }
    fun open(pkg: String?) = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { if (pkg != null) setPackage(pkg) }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    when (apps.size) {
        0 -> open(null)
        1 -> open(apps[0].first)
        else -> android.app.AlertDialog.Builder(ctx)
            .setTitle("Open chat in")
            .setItems(apps.map { it.second }.toTypedArray()) { _, i -> open(apps[i].first) }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

@Composable
fun IconCircle(icon: ImageVector, fg: Color, bg: Color, size: Dp = 38.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun RowScope.Weighted(content: @Composable () -> Unit) { Box(Modifier.weight(1f)) { content() } }

fun Modifier.noRipple(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClick)
)
