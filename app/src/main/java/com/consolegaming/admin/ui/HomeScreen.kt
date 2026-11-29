package com.consolegaming.admin.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.BuildConfig
import com.consolegaming.admin.data.Booking
import com.consolegaming.admin.data.D
import com.consolegaming.admin.data.Status
import com.consolegaming.admin.data.inr
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HomeScreen(vm: AdminViewModel, pad: PaddingValues, onOpen: (String) -> Unit, onFilter: (String) -> Unit) {
    val bookings by vm.bookings.collectAsState()
    val customers by vm.customers.collectAsState()
    val ctx = LocalContext.current
    var offline by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf(false) }
    val blocks by vm.blocks.collectAsState()
    val t = D.today()
    val live = bookings.filter { it.isLive }
    val rev = live.sumOf { it.revenue }
    val month = t.take(7)
    val revM = live.filter { it.start.take(7) == month }.sumOf { it.revenue }
    val days = live.sumOf { it.days }
    val overdue = bookings.count { it.isOverdue }
    val verify = bookings.count { it.status == Status.PAYMENT }
    val pickups = bookings.count { it.pickupToday || it.pickupMissed }
    val returns = bookings.count { it.dueToday }
    val upcoming = bookings.filter { (it.status == Status.CONFIRMED || it.status == Status.ACTIVE || it.status == Status.PAYMENT) }
        .map { b -> b to (if (b.status == Status.ACTIVE) b.end else b.start) }
        .filter { (_, d) -> d >= t && d <= D.add(t, 14) }.sortedBy { it.second }.take(8)

    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PageTitle("Dashboard", LocalDate.now().let { "${it.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}, ${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}" }) }
        if (overdue > 0) item { AlertRow(Icons.Outlined.Schedule, "Overdue returns", overdue, C.Red, C.RedSoft, pulse = true) { onFilter("overdue") } }
        if (verify > 0) item { AlertRow(Icons.Outlined.ReceiptLong, "Payments to verify", verify, C.Amber, C.AmberSoft) { onFilter("verify") } }
        if (pickups > 0) item { AlertRow(Icons.Outlined.Inventory2, "Pickups today / pending", pickups, C.Blue, C.BlueSoft) { onFilter("upcoming") } }
        if (returns > 0) item { AlertRow(Icons.AutoMirrored.Outlined.Undo, "Returns due today", returns, C.Purple, C.PurpleSoft) { onFilter("active") } }
        if (overdue + verify + pickups + returns == 0) item {
            CGCard(color = C.GreenSoft, border = Color(0xFFB6E3C8)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.TaskAlt, null, tint = C.Green); Spacer(Modifier.width(10.dp))
                    Text("All clear. Nothing needs your attention right now.", color = Color(0xFF0C6A35), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            CGCard(color = C.Ink, border = C.Ink, padding = 18.dp) {
                Text("Total revenue", color = Color(0xFFAAB3C2), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                AnimatedNumber(rev, true, 32.sp, Color.White)
                Text("${inr(revM)} this month · money received", color = Color(0xFFAAB3C2), fontSize = 12.5.sp)
                val pendingCash = bookings.sumOf { it.cashPending }
                if (pendingCash > 0) Text("+ ${inr(pendingCash)} cash still to collect", color = Color(0xFF7EE2A8), fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).noRipple { onFilter("cash") })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kpi("Bookings", live.size, "${bookings.size - live.size} pending or cancelled", Modifier.weight(1f))
                Kpi("Days rented", days, "avg ${if (live.isEmpty()) "0" else String.format(Locale.US, "%.1f", days.toDouble() / live.size)} per booking", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kpi("With customer", bookings.count { it.status == Status.ACTIVE }, "${bookings.count { it.status == Status.CONFIRMED }} upcoming", Modifier.weight(1f))
                Kpi("Customers", customers.count { it.bookings.isNotEmpty() }, "avg ${inr(if (live.isEmpty()) 0 else rev / live.size)} per booking", Modifier.weight(1f))
            }
        }
        item { CGCard { AvailabilityCalendar(bookings, onOpen, blocks) { blocking = true } } }
        item {
            GhostButton(if (blocks.any { it.to >= t }) "Blocked dates (${blocks.count { it.to >= t }})" else "Block dates (no bookings)",
                Modifier.fillMaxWidth(), Icons.Outlined.Block) { blocking = true }
        }
        item { SectionLabel("Next 14 days") }
        if (upcoming.isEmpty()) item { EmptyState(Icons.Outlined.CalendarMonth, "No pickups or returns in the next 14 days.") }
        items(upcoming, key = { "u" + it.first.id }) { (b, d) ->
            CGCard(Modifier.animateItem(), onClick = { onOpen(b.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${if (b.status == Status.ACTIVE) "Return" else "Pickup"} · ${D.short(d)}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    StatusChip(b.status)
                }
                Text("${b.customerName} · ${b.bundleName} · ${b.days}d", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp))
            }
        }
        item {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Offline booking", Modifier.weight(1f), Icons.Outlined.Add) { offline = true }
                GhostButton("Website", Modifier.weight(1f), Icons.Outlined.OpenInNew) { openUrl(ctx, BuildConfig.SITE_URL) }
            }
        }
        item {
            GhostButton("Share website link", Modifier.fillMaxWidth(), Icons.Outlined.Share) {
                val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, "Rent a PS5 with 100+ games or GTA VI 🎮 Book online: ${BuildConfig.SITE_URL}")
                ctx.startActivity(android.content.Intent.createChooser(i, "Share").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        item { Text("CG Admin ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) }
    }
    if (offline) OfflineBookingSheet(vm) { offline = false }
    if (blocking) BlockDatesSheet(vm) { blocking = false }
}

@Composable
private fun AlertRow(icon: ImageVector, text: String, n: Int, fg: Color, bg: Color, pulse: Boolean = false, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "pulse")
    val s by inf.animateFloat(1f, 1.18f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s")
    CGCard(onClick = onClick, border = if (pulse) Color(0xFFF5C2BD) else C.Line, color = if (pulse) Color(0xFFFFF7F6) else C.Surface, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.scale(if (pulse) s else 1f)) { IconCircle(icon, if (pulse) Color.White else fg, if (pulse) fg else bg) }
            Spacer(Modifier.width(12.dp))
            Text(text, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.weight(1f))
            Text("$n", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = C.Ink)
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = C.Dim, modifier = Modifier.padding(start = 6.dp).size(18.dp))
        }
    }
}

@Composable
private fun Kpi(label: String, value: Int, sub: String, modifier: Modifier) {
    CGCard(modifier, padding = 14.dp) {
        Text(label, fontSize = 12.5.sp, color = C.Muted, fontWeight = FontWeight.SemiBold)
        AnimatedNumber(value, false, 23.sp, C.Ink)
        Text(sub, fontSize = 12.sp, color = C.Dim, maxLines = 2)
    }
}

@Composable
fun AvailabilityCalendar(bookings: List<Booking>, onOpen: (String) -> Unit, blocks: List<com.consolegaming.admin.data.Block> = emptyList(), onBlockTap: () -> Unit = {}) {
    val blocked = remember(blocks) { blocks.flatMap { it.days }.toSet() }
    var month by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    val today = D.today()
    val map = remember(bookings) {
        val m = mutableMapOf<String, Pair<Booking, Boolean>>()
        bookings.filter { it.status in listOf(Status.PAYMENT, Status.CONFIRMED, Status.ACTIVE, Status.RETURNED) }.forEach { b ->
            val end = if (b.status == Status.ACTIVE && b.isOverdue) D.add(today, 1) else b.end
            D.range(b.start, end).forEach { d -> m[d] = b to (d >= b.end) }
        }
        m
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Outlined.ChevronLeft, "Previous month") }
        Text("Availability · ${month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${month.year}", style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Outlined.ChevronRight, "Next month") }
    }
    Row { listOf("S", "M", "T", "W", "T", "F", "S").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = C.Dim, fontWeight = FontWeight.Bold) } }
    val first = month.dayOfWeek.value % 7
    val count = month.lengthOfMonth()
    val cells = first + count
    for (r in 0 until (cells + 6) / 7) {
        Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (c in 0 until 7) {
                val i = r * 7 + c - first + 1
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    if (i in 1..count) {
                        val d = month.withDayOfMonth(i).toString()
                        val hit = map[d]
                        val isBlocked = d in blocked
                        val (fg, bg) = when {
                            isBlocked -> C.Muted to Color(0xFFE3E6EB)
                            hit == null -> C.Ink to Color.Transparent
                            hit.second -> Color.White to C.Red
                            else -> statusColors(hit.first.status)
                        }
                        val bgAnim by animateColorAsState(bg, tween(300), label = "day")
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(bgAnim)
                                .let { if (d == today) it.border(1.5.dp, C.Blue, RoundedCornerShape(10.dp)) else it }
                                .let { m -> if (isBlocked) m.noRipple(onBlockTap) else if (hit != null) m.noRipple { onOpen(hit.first.id) } else m },
                            contentAlignment = Alignment.Center,
                        ) { Text("$i", color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Legend(C.AmberSoft, "Verify"); Legend(C.BlueSoft, "Confirmed"); Legend(C.PurpleSoft, "With customer"); Legend(C.Red, "Overdue"); Legend(Color(0xFFE3E6EB), "Blocked")
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color).border(1.dp, C.Line, CircleShape))
        Spacer(Modifier.width(4.dp)); Text(text, fontSize = 11.sp, color = C.Muted)
    }
}

@Suppress("unused")
private val spacer = Modifier.height(1.dp).fillMaxWidth()
