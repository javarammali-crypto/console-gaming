package com.consolegaming.admin.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.BuildConfig
import com.consolegaming.admin.data.Coupon
import com.consolegaming.admin.data.D
import com.consolegaming.admin.data.inr

@Composable
fun CouponsScreen(vm: AdminViewModel, pad: PaddingValues) {
    val coupons by vm.coupons.collectAsState()
    val bookings by vm.bookings.collectAsState()
    val settings by vm.settings.collectAsState()
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf<Coupon?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PageTitle("Coupons", "Customers enter these on the payment step.") { CGButton("New", icon = Icons.Outlined.Add, height = 40.dp) { creating = true } } }
        if (coupons.isEmpty()) item { EmptyState(Icons.Outlined.LocalOffer, "No coupons yet. Create one to share with customers.") }
        items(coupons, key = { it.code }) { c ->
            val given = bookings.filter { it.couponCode == c.code && it.isLive }.sumOf { it.discount }
            val expired = c.validTo.isNotEmpty() && c.validTo < D.today()
            CGCard(Modifier.animateItem()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.code, style = MaterialTheme.typography.titleMedium, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    Switch(c.active, { on -> vm.run(if (on) "Coupon on" else "Coupon off", { vm.repo.saveCoupon(c.copy(active = on)) }) },
                        colors = SwitchDefaults.colors(checkedTrackColor = C.Green, checkedThumbColor = Color.White, uncheckedTrackColor = C.Line, uncheckedBorderColor = C.Line, uncheckedThumbColor = Color.White))
                }
                Text(c.summary + (if (c.bundles.isNotEmpty()) " · " + c.bundles.joinToString { settings.bundle(it)?.name ?: it } else ""), style = MaterialTheme.typography.bodySmall)
                Text("Used ${c.usedCount}${if (c.usageLimit > 0) "/${c.usageLimit}" else ""} · ${inr(given)} given" +
                    (if (c.validTo.isNotEmpty()) " · " + (if (expired) "expired" else "till ${D.short(c.validTo)}") else ""),
                    style = MaterialTheme.typography.bodySmall, color = if (expired) C.Red else C.Muted)
                Row(Modifier.padding(top = 4.dp)) {
                    TextButton(onClick = { edit = c }) { Text("Edit", fontWeight = FontWeight.SemiBold) }
                    TextButton(onClick = {
                        val t = "Use code ${c.code} to get ${if (c.type == "percent") "${c.value}%" else inr(c.value)} off your PS5 rental at ${settings.businessName}! Book: ${BuildConfig.SITE_URL}"
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Share", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { deleting = c.code }) { Text("Delete", color = C.Red, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
    if (creating || edit != null) CouponEditor(vm, edit, coupons.map { it.code }) { creating = false; edit = null }
    deleting?.let { code ->
        AlertDialog(onDismissRequest = { deleting = null }, containerColor = C.Surface,
            title = { Text("Delete $code?") }, text = { Text("Customers won't be able to use it any more.") },
            confirmButton = { TextButton(onClick = { vm.run("Deleted", { vm.repo.deleteCoupon(code) }); deleting = null }) { Text("Delete", color = C.Red) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CouponEditor(vm: AdminViewModel, existing: Coupon?, codes: List<String>, onDone: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val c = existing ?: Coupon("", "percent", 10, 0, 0, 0, "", "", 0, 1, emptyList(), true, 0, 0)
    var code by remember { mutableStateOf(c.code) }
    var percent by remember { mutableStateOf(c.type == "percent") }
    var value by remember { mutableStateOf(c.value.toString()) }
    var maxD by remember { mutableStateOf(if (c.maxDiscount > 0) c.maxDiscount.toString() else "") }
    var minA by remember { mutableStateOf(if (c.minAmount > 0) c.minAmount.toString() else "") }
    var minDays by remember { mutableStateOf(if (c.minDays > 0) c.minDays.toString() else "") }
    var perUser by remember { mutableStateOf(if (c.perUserLimit > 0) c.perUserLimit.toString() else "") }
    var limit by remember { mutableStateOf(if (c.usageLimit > 0) c.usageLimit.toString() else "") }
    var from by remember { mutableStateOf(c.validFrom) }
    var to by remember { mutableStateOf(c.validTo) }
    var active by remember { mutableStateOf(c.active) }
    val bundles = remember { mutableStateListOf(*settings.bundles.map { c.bundles.isEmpty() || it.id in c.bundles }.toTypedArray()) }
    var busy by remember { mutableStateOf(false) }
    fun n(s: String) = s.toIntOrNull() ?: 0

    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(if (existing == null) "New coupon" else "Edit ${c.code}", style = MaterialTheme.typography.titleLarge)
            Field("Code", code, { code = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '-' || ch == '_' }.take(20) }, placeholder = "e.g. GTA200", enabled = existing == null)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CGButton("% off", Modifier.weight(1f), color = if (percent) C.Ink else C.Surface, content = if (percent) Color.White else C.Ink, border = if (percent) null else C.Line, height = 44.dp) { percent = true }
                CGButton("₹ off", Modifier.weight(1f), color = if (!percent) C.Ink else C.Surface, content = if (!percent) Color.White else C.Ink, border = if (!percent) null else C.Line, height = 44.dp) { percent = false }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(if (percent) "Percent" else "Amount (₹)", value, { value = it.filter(Char::isDigit) }, Modifier.weight(1f), number = true)
                if (percent) Field("Max discount ₹", maxD, { maxD = it.filter(Char::isDigit) }, Modifier.weight(1f), placeholder = "No limit", number = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Min booking ₹", minA, { minA = it.filter(Char::isDigit) }, Modifier.weight(1f), placeholder = "None", number = true)
                Field("Min days", minDays, { minDays = it.filter(Char::isDigit) }, Modifier.weight(1f), placeholder = "Any", number = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Uses per customer", perUser, { perUser = it.filter(Char::isDigit) }, Modifier.weight(1f), placeholder = "Unlimited", number = true)
                Field("Total uses", limit, { limit = it.filter(Char::isDigit) }, Modifier.weight(1f), placeholder = "Unlimited", number = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Valid from", from, Modifier.weight(1f)) { from = it }
                DateField("Valid till", to, Modifier.weight(1f)) { to = it }
            }
            if (from.isNotEmpty() || to.isNotEmpty()) TextButton(onClick = { from = ""; to = "" }) { Text("Clear dates") }
            Text("Works on", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 12.dp))
            settings.bundles.forEachIndexed { i, b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(bundles[i], { bundles[i] = it }, colors = CheckboxDefaults.colors(checkedColor = C.Blue)); Text(b.name)
                }
            }
            SwitchRow("Active", active) { active = it }
            CGButton("Save coupon", Modifier.fillMaxWidth().padding(top = 12.dp), busy = busy) {
                val sel = settings.bundles.filterIndexed { i, _ -> bundles[i] }.map { it.id }
                when {
                    code.length < 3 -> vm.toast("Code needs 3–20 letters or numbers")
                    existing == null && code in codes -> vm.toast("That code already exists")
                    n(value) <= 0 -> vm.toast("Enter a discount value")
                    percent && n(value) > 100 -> vm.toast("Max 100%")
                    sel.isEmpty() -> vm.toast("Pick at least one bundle")
                    else -> {
                        busy = true
                        val out = c.copy(code = code, type = if (percent) "percent" else "flat", value = n(value), maxDiscount = n(maxD),
                            minAmount = n(minA), minDays = n(minDays), perUserLimit = n(perUser), usageLimit = n(limit),
                            validFrom = from, validTo = to, active = active,
                            bundles = if (sel.size == settings.bundles.size) emptyList() else sel,
                            createdAt = if (c.createdAt > 0) c.createdAt else System.currentTimeMillis())
                        vm.run("Coupon saved", { vm.repo.saveCoupon(out) }) { busy = false; if (it) onDone() }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
