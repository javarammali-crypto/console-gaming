package com.consolegaming.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.data.Booking
import com.consolegaming.admin.data.Status

val FILTERS: List<Triple<String, String, (Booking) -> Boolean>> = listOf(
    Triple("all", "All bookings") { _: Booking -> true },
    Triple("action", "Needs action") { b: Booking -> b.status == Status.PAYMENT || b.isOverdue || b.pickupToday || b.pickupMissed || b.dueToday },
    Triple("verify", "Verify payment") { b: Booking -> b.status == Status.PAYMENT },
    Triple("overdue", "Overdue") { b: Booking -> b.isOverdue },
    Triple("upcoming", "Upcoming") { b: Booking -> b.status == Status.CONFIRMED },
    Triple("active", "With customer") { b: Booking -> b.status == Status.ACTIVE },
    Triple("cash", "Cash to collect") { b: Booking -> b.cashPending > 0 },
    Triple("refunded", "Refunded") { b: Booking -> b.isRefunded },
    Triple("returned", "Returned") { b: Booking -> b.status == Status.RETURNED },
    Triple("closed", "Cancelled / rejected") { b: Booking -> b.status == Status.CANCELLED || b.status == Status.REJECTED },
)

@Composable
fun BookingsScreen(vm: AdminViewModel, pad: PaddingValues, filter: String, onFilter: (String) -> Unit, onOpen: (String) -> Unit) {
    val bookings by vm.bookings.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var offline by remember { mutableStateOf(false) }
    val f = FILTERS.firstOrNull { it.first == filter } ?: FILTERS[0]
    val list = bookings.filter(f.third).filter { b ->
        q.isBlank() || listOf(b.customerName, b.phone, b.id, b.email).joinToString(" ").contains(q.trim(), ignoreCase = true)
    }.let { if (filter == "upcoming") it.sortedBy { b: Booking -> b.start } else it }

    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageTitle("Bookings") { CGButton("Offline", icon = Icons.Outlined.Add, height = 40.dp) { offline = true } }
        }
        item {
            OutlinedTextField(
                q, { q = it }, placeholder = { Text("Search name, mobile or booking ID", color = C.Dim) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = C.Dim) }, singleLine = true,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = C.Line, focusedBorderColor = C.Blue,
                    unfocusedContainerColor = C.Surface, focusedContainerColor = C.Surface),
            )
        }
        item {
            var menu by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (filter == "all") "${list.size} bookings" else "${f.second} · ${list.size}",
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (filter != "all") TextButton(onClick = { onFilter("all") }) { Text("Clear") }
                Box {
                    CGButton(if (filter == "all") "Filter" else "Filtered", icon = Icons.Outlined.FilterList, height = 40.dp,
                        color = if (filter == "all") C.Surface else C.Ink, content = if (filter == "all") C.Ink else Color.White,
                        border = if (filter == "all") C.Line else null) { menu = true }
                    DropdownMenu(menu, { menu = false }, containerColor = C.Surface) {
                        FILTERS.forEach { (k, label, fn) ->
                            DropdownMenuItem(
                                text = { Text("$label  (${bookings.count(fn)})", fontWeight = if (k == filter) FontWeight.Bold else FontWeight.Normal, color = if (k == filter) C.Blue else C.Ink) },
                                onClick = { onFilter(k); menu = false },
                            )
                        }
                    }
                }
            }
        }
        if (list.isEmpty()) item { EmptyState(Icons.Outlined.CalendarMonth, "No bookings here.") }
        items(list, key = { it.id }) { b -> BookingRow(b, Modifier.animateItem().padding(0.dp)) { onOpen(b.id) } }
    }
    if (offline) OfflineBookingSheet(vm) { offline = false }
}
