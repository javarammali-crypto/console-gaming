package com.consolegaming.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.data.Customer
import com.consolegaming.admin.data.inr

@Composable
fun CustomersScreen(vm: AdminViewModel, pad: PaddingValues, onOpenBooking: (String) -> Unit) {
    val customers by vm.customers.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val list = customers.filter { it.bookings.isNotEmpty() || it.name.isNotEmpty() }
        .filter { q.isBlank() || listOf(it.name, it.phone, it.email).joinToString(" ").contains(q.trim(), ignoreCase = true) }

    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PageTitle("Customers", "${list.size} customers") }
        item {
            OutlinedTextField(q, { q = it }, placeholder = { Text("Search name or mobile", color = C.Dim) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = C.Dim) }, singleLine = true,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = C.Line, focusedBorderColor = C.Blue,
                    unfocusedContainerColor = C.Surface, focusedContainerColor = C.Surface))
        }
        if (list.isEmpty()) item { EmptyState(Icons.Outlined.People, "No customers yet.") }
        items(list, key = { it.key }) { c ->
            CGCard(Modifier.animateItem(), onClick = { open = c.key }, border = if (c.hasOverdue) Color(0xFFF5C2BD) else C.Line) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name.ifEmpty { "—" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(inr(c.spent), fontWeight = FontWeight.ExtraBold, color = C.Ink)
                }
                Text("${c.phone.ifEmpty { c.email }} · ${c.count} booking${if (c.count == 1) "" else "s"} · ${c.days} days",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp))
                if (c.hasOverdue) Row(Modifier.padding(top = 8.dp)) { Flag("HAS OVERDUE RENTAL", Color.White, C.Red) }
            }
        }
    }
    open?.let { k -> customers.firstOrNull { it.key == k }?.let { CustomerSheet(vm, it, { open = null }) { id -> open = null; onOpenBooking(id) } } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerSheet(vm: AdminViewModel, c: Customer, onDismiss: () -> Unit, onOpenBooking: (String) -> Unit) {
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsState()
    val labels = settings.formFields.associate { it.id to it.label }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(c.name.ifEmpty { "—" }, style = MaterialTheme.typography.titleLarge)
            Text(listOf(c.phone, c.email).filter { it.isNotEmpty() }.joinToString(" · "), color = C.Muted)
            if (c.phone.isNotEmpty()) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Call", Modifier.weight(1f), Icons.Outlined.Call) { callPhone(ctx, c.phone) }
                GhostButton("WhatsApp", Modifier.weight(1f), Icons.Outlined.Chat) { whatsapp(ctx, c.phone, "Hi ${c.name.substringBefore(' ')}, ") }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Bookings", "${c.count}", Modifier.weight(1f)); Stat("Days", "${c.days}", Modifier.weight(1f)); Stat("Spent", inr(c.spent), Modifier.weight(1f))
            }
            val fields = c.fields.filter { it.value.isNotBlank() }
            if (fields.isNotEmpty()) CGCard(Modifier.padding(top = 12.dp)) { fields.forEach { (k, v) -> KV(labels[k] ?: k, v) } }
            if (c.files.isNotEmpty()) {
                SectionLabel("Saved ID photos")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    c.files.entries.take(3).forEach { (k, up) ->
                        Column(Modifier.weight(1f)) {
                            AsyncDataImage(up, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))) { vm.repo.getUpload(up) }
                            Text(labels[k] ?: k, fontSize = 11.sp, color = C.Muted, maxLines = 2)
                        }
                    }
                    repeat(3 - minOf(3, c.files.size)) { Spacer(Modifier.weight(1f)) }
                }
            }
            SectionLabel("Bookings")
            c.bookings.sortedByDescending { it.createdAt }.forEach { b ->
                BookingRow(b, Modifier.padding(bottom = 10.dp)) { onOpenBooking(b.id) }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    CGCard(modifier, padding = 12.dp) {
        Text(label, fontSize = 12.sp, color = C.Muted, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 18.sp, color = C.Ink, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}
