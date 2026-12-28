package com.consolegaming.admin.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.data.Booking
import com.consolegaming.admin.data.D
import com.consolegaming.admin.data.DatesTaken
import com.consolegaming.admin.data.Repo
import com.consolegaming.admin.data.ReturnInfo
import com.consolegaming.admin.data.Status
import com.consolegaming.admin.data.calcPrice
import com.consolegaming.admin.data.inr

private sealed interface Mode {
    data object Detail : Mode
    data class Reason(val status: Status) : Mode
    data object Return : Mode
    data object Extend : Mode
    data object EditDetails : Mode
    data object Refund : Mode
    data class Image(val uploadId: String, val label: String) : Mode
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingSheet(vm: AdminViewModel, id: String, onDismiss: () -> Unit) {
    val bookings by vm.bookings.collectAsState()
    val b = bookings.firstOrNull { it.id == id } ?: return
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember { mutableStateOf<Mode>(Mode.Detail) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = C.Surface) {
        AnimatedContent(mode, transitionSpec = {
            (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { if (targetState == Mode.Detail) -it / 10 else it / 10 }) togetherWith fadeOut(tween(120))
        }, label = "mode") { m ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                when (m) {
                    Mode.Detail -> Detail(vm, b, onMode = { mode = it }, onDismiss = onDismiss)
                    is Mode.Reason -> ReasonForm(vm, b, m.status) { mode = Mode.Detail }
                    Mode.Return -> ReturnForm(vm, b) { mode = Mode.Detail }
                    Mode.Extend -> ExtendForm(vm, b) { mode = Mode.Detail }
                    Mode.EditDetails -> EditDetailsForm(vm, b) { mode = Mode.Detail }
                    Mode.Refund -> RefundForm(vm, b) { mode = Mode.Detail }
                    is Mode.Image -> {
                        BackRow(m.label) { mode = Mode.Detail }
                        AsyncDataImage(m.uploadId, Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(14.dp)), ContentScale.Fit) {
                            vm.repo.getUpload(m.uploadId)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackRow(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        androidx.compose.material3.IconButton(onClick = onBack) { androidx.compose.material3.Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Detail(vm: AdminViewModel, b: Booking, onMode: (Mode) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsState()
    val bundle = settings.bundle(b.bundleId)
    var busy by remember { mutableStateOf(false) }
    var note by remember(b.id) { mutableStateOf(b.adminNote) }
    val first = b.customerName.substringBefore(' ')
    val labels = settings.formFields.associate { it.id to it.label } + b.fieldLabels
    val expected = bundle?.let { calcPrice(it.tiers, b.days, settings.capAtNextTier).total } ?: 0
    val mismatch = b.source != "manual" && expected > 0 && expected != b.baseAmount

    Text(b.customerName.ifEmpty { "—" }, style = MaterialTheme.typography.titleLarge)
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusChip(b.status); BookingFlags(b)
    }
    if (b.isOverdue && bundle != null) {
        Text("Late fee so far: ${inr(b.overdueDays * bundle.lateFeePerDay)}", color = C.Red, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    }
    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GhostButton("Call", Modifier.weight(1f), Icons.Outlined.Call) { callPhone(ctx, b.phone) }
        GhostButton(if (b.status == Status.ACTIVE) "Remind" else "WhatsApp", Modifier.weight(1f), Icons.Outlined.Chat) {
            val msg = when {
                b.status == Status.CONFIRMED -> "Hi $first, your ${settings.businessName} booking ${b.id} is CONFIRMED ✅\n${b.bundleName}\nPickup: ${D.long(b.start)}${b.fields["pickupTime"]?.let { " ($it)" } ?: ""}\nReturn by: ${D.long(b.end)}\nPickup address: ${settings.pickupAddress}\nPlease bring your original Aadhaar card."
                b.isOverdue -> "Hi $first, your PS5 rental (${b.id}) was due back on ${D.long(b.end)}. It is now ${b.overdueDays} day(s) late. Late fee is ${inr(bundle?.lateFeePerDay ?: 0)}/day. Please return it today."
                b.status == Status.ACTIVE -> "Hi $first, reminder: your PS5 rental (${b.id}) is due back on ${D.long(b.end)}. Thank you!"
                else -> "Hi $first, about your ${settings.businessName} booking ${b.id}"
            }
            whatsapp(ctx, b.phone, msg)
        }
    }

    if (b.cashDue && b.status != Status.CANCELLED && b.status != Status.REJECTED) {
        CGCard(Modifier.padding(top = 12.dp), color = C.GreenSoft, border = Color(0xFFB6E3C8)) {
            Text("Cash at pickup: collect ${inr(b.total)}", color = Color(0xFF0C6A35), fontWeight = FontWeight.Bold)
            CGButton("Cash received", Modifier.fillMaxWidth().padding(top = 10.dp), Icons.Outlined.Check, color = C.Green) {
                vm.run("Cash marked as received", { vm.repo.updateBooking(b.id, mapOf("cashDue" to false, "paymentMode" to "cash", "cashReceivedAt" to System.currentTimeMillis())) })
            }
        }
    }

    // ---- actions ----
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (b.status) {
            Status.PAYMENT -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CGButton("Confirm payment", Modifier.weight(1.4f), Icons.Outlined.Check, color = C.Green, busy = busy) {
                    busy = true; vm.run("Payment confirmed", { vm.repo.setStatus(b, Status.CONFIRMED) }) { busy = false }
                }
                GhostButton("Reject", Modifier.weight(1f), Icons.Outlined.Close) { onMode(Mode.Reason(Status.REJECTED)) }
            }
            Status.CONFIRMED -> {
                CGButton(if (b.cashDue) "Handed over + cash received" else "Mark handed over", Modifier.fillMaxWidth(), Icons.Outlined.Inventory2, busy = busy) {
                    busy = true
                    val extra = mutableMapOf<String, Any?>("handedOverAt" to System.currentTimeMillis())
                    if (b.cashDue) { extra["cashDue"] = false; extra["paymentMode"] = "cash"; extra["cashReceivedAt"] = System.currentTimeMillis() }
                    vm.run("Marked as with customer", { vm.repo.setStatus(b, Status.ACTIVE, extra) }) { busy = false }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Change dates", Modifier.weight(1f), Icons.Outlined.DateRange) { onMode(Mode.Extend) }
                    GhostButton("Cancel", Modifier.weight(1f), Icons.Outlined.Close) { onMode(Mode.Reason(Status.CANCELLED)) }
                }
            }
            Status.ACTIVE -> {
                CGButton("Mark return done", Modifier.fillMaxWidth(), Icons.AutoMirrored.Outlined.Undo, color = C.Green) { onMode(Mode.Return) }
                GhostButton("Extend rental", Modifier.fillMaxWidth(), Icons.Outlined.DateRange) { onMode(Mode.Extend) }
            }
            Status.REJECTED, Status.CANCELLED -> GhostButton("Restore booking", Modifier.fillMaxWidth(), Icons.Outlined.Restore) {
                vm.run("Restored", {
                    vm.repo.addLocks(b.id, D.range(b.start, b.end))
                    vm.repo.setStatus(b, Status.PAYMENT, note = "restored")
                })
            }
            Status.RETURNED -> {}
        }
    }

    if (b.canRefund) {
        GhostButton("Give refund", Modifier.fillMaxWidth().padding(top = 10.dp), Icons.Outlined.Restore) { onMode(Mode.Refund) }
    }
    if (b.isRefunded) {
        CGCard(Modifier.padding(top = 12.dp), color = C.PurpleSoft, border = Color(0xFFD9CCF7)) {
            Text("Refunded ${inr(b.refundAmount)}", color = C.Purple, fontWeight = FontWeight.Bold)
            Text(listOf(b.refundMode.ifEmpty { null }, D.ts(b.refundAt).ifEmpty { null }, b.refundNote.ifEmpty { null }).filterNotNull().joinToString(" · "),
                fontSize = 13.sp, color = C.Muted)
            androidx.compose.material3.TextButton(onClick = {
                vm.run("Refund removed", { vm.repo.updateBooking(b.id, mapOf("refund" to com.google.firebase.firestore.FieldValue.delete())) })
            }) { Text("Undo refund (entered by mistake)", color = C.Red) }
        }
    }

    CGCard(Modifier.padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Details", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = { onMode(Mode.EditDetails) }) { Text("Edit name / mobile / details", fontWeight = FontWeight.SemiBold) }
        }
        KV("Booking ID", b.id, bold = true)
        KV("Bundle", b.bundleName)
        KV("Pickup", D.long(b.start))
        KV("Return by", D.long(b.end))
        KV("Days", "${b.days}")
        KV("Rent", inr(b.baseAmount))
        if (b.discount > 0) KV("Coupon ${b.couponCode}", "− ${inr(b.discount)}", vColor = C.Green)
        KV(if (b.cashDue) "To collect (cash)" else "Paid", inr(b.total), bold = true)
        if (b.paymentMode != "upi") KV("Payment", if (b.cashDue) "Cash at pickup · pending" else "Cash · received")
        if (b.utr.isNotEmpty()) KV("UTR", b.utr)
        KV("Mobile", b.phone)
        if (b.email.isNotEmpty()) KV("Email", b.email)
        b.fields.filter { it.value.isNotBlank() && it.key !in listOf("fullName", "phone") }.forEach { (k, v) -> KV(labels[k] ?: k, v) }
        KV("Booked", D.ts(b.createdAt) + if (b.source == "manual") " · offline" else " · website")
        if (b.termsAcceptedAt > 0) KV("Terms", "Agreed ${D.ts(b.termsAcceptedAt)}")
        if (mismatch) {
            Text("Price check: current pricing gives ${inr(expected)} for ${b.days} days, but this booking shows ${inr(b.baseAmount)}. Check the payment carefully.",
                color = Color(0xFF9B1C13), fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp).background(C.RedSoft, RoundedCornerShape(10.dp)).padding(10.dp))
        }
    }

    val docs = buildList {
        if (b.paymentUpload.isNotEmpty()) add(b.paymentUpload to "Payment")
        b.files.forEach { (k, v) -> add(v to (labels[k] ?: k)) }
    }
    if (docs.isNotEmpty()) {
        SectionLabel("Documents")
        docs.chunked(3).forEach { row ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (up, label) ->
                    Column(Modifier.weight(1f)) {
                        AsyncDataImage(up, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .noRipple { onMode(Mode.Image(up, label)) }) { vm.repo.getUpload(up) }
                        Text(label, fontSize = 11.sp, color = C.Muted, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    b.returnInfo?.let { r ->
        SectionLabel("Return")
        CGCard {
            KV("Returned on", D.long(r.date))
            KV("Late days", "${r.lateDays} (${inr(r.lateFee)})")
            r.damages.forEach { (item, amt) -> KV(item, inr(amt)) }
            if (r.extra > 0) KV(r.extraNote.ifEmpty { "Other" }, inr(r.extra))
            KV("Extra charges", inr(r.charges) + if (r.collected) " · collected" else " · not collected", bold = true,
                vColor = if (r.collected || r.charges == 0) C.Ink else C.Amber)
            if (r.notes.isNotEmpty()) KV("Notes", r.notes)
            if (!r.collected && r.charges > 0) {
                CGButton("Mark charges collected", Modifier.fillMaxWidth().padding(top = 10.dp), color = C.Green) {
                    vm.run("Marked collected", { vm.repo.updateBooking(b.id, mapOf("returnInfo" to r.copy(collected = true).toMap())) })
                }
            }
        }
    }

    Field("Note to customer (shows in their booking)", note, { note = it }, placeholder = "e.g. Pickup after 5 PM")
    GhostButton("Save note", Modifier.fillMaxWidth().padding(top = 8.dp)) {
        vm.run("Note saved", { vm.repo.updateBooking(b.id, mapOf("adminNote" to note.trim())) })
    }

    if (b.history.isNotEmpty()) {
        SectionLabel("History")
        b.history.forEach { h ->
            val st = Status.of(h["status"]?.toString() ?: "")
            val at = (h["at"] as? Number)?.toLong() ?: 0L
            val n = h["note"]?.toString().orEmpty()
            Text("${D.ts(at)} · ${st.label}${if (n.isNotEmpty()) " · $n" else ""}", fontSize = 12.5.sp, color = C.Muted, modifier = Modifier.padding(vertical = 2.dp))
        }
    }
}


@Composable
private fun ReasonForm(vm: AdminViewModel, b: Booking, status: Status, onBack: () -> Unit) {
    val title = if (status == Status.REJECTED) "Reject payment" else "Cancel booking"
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    BackRow(title, onBack)
    Text("The dates will be freed up for other customers.", color = C.Muted)
    Field("Reason (customer will see this)", reason, { reason = it },
        placeholder = if (status == Status.REJECTED) "Payment not received" else "Cancelled on request")
    CGButton(title, Modifier.fillMaxWidth().padding(top = 16.dp), color = C.Red, busy = busy) {
        busy = true
        val r = reason.trim().ifEmpty { if (status == Status.REJECTED) "Payment not received" else "Cancelled" }
        vm.run("Done", {
            vm.repo.releaseLocks(b.id, D.range(b.start, D.add(b.end, 30)))
            vm.repo.setStatus(b, status, mapOf("adminNote" to r), r)
        }) { busy = false; if (it) onBack() }
    }
}

@Composable
private fun ReturnForm(vm: AdminViewModel, b: Booking, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val bundle = settings.bundle(b.bundleId)
    var date by remember { mutableStateOf(D.today()) }
    var fee by remember { mutableStateOf((bundle?.lateFeePerDay ?: 0).toString()) }
    val dmgOn = remember { mutableStateListOf(*Array(settings.damageCharges.size) { false }) }
    val dmgAmt = remember { mutableStateListOf(*settings.damageCharges.map { if (it.price.all(Char::isDigit) && it.price.isNotEmpty()) it.price else "" }.toTypedArray()) }
    var extraNote by remember { mutableStateOf("") }
    var extra by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var collected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val lateDays = maxOf(0, D.diff(b.end, date))
    val lateFee = lateDays * (fee.toIntOrNull() ?: 0)
    val damages = settings.damageCharges.indices.filter { dmgOn.getOrElse(it) { false } }
        .map { settings.damageCharges[it].item to (dmgAmt.getOrElse(it) { "" }.toIntOrNull() ?: 0) }
    val charges = lateFee + damages.sumOf { it.second } + (extra.toIntOrNull() ?: 0)

    BackRow("Return · ${b.customerName}", onBack)
    Text("Due ${D.long(b.end)}", color = C.Muted)
    DateField("Returned on", date) { date = it }
    CGCard(Modifier.padding(top = 12.dp)) {
        KV("Late days", "$lateDays", bold = true)
        Field("Late fee per day (₹)", fee, { fee = it.filter(Char::isDigit) }, number = true)
        KV("Late fee", inr(lateFee), bold = true)
    }
    SectionLabel("Damage (tick if any)")
    settings.damageCharges.forEachIndexed { i, d ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(dmgOn[i], { dmgOn[i] = it }, colors = CheckboxDefaults.colors(checkedColor = C.Blue))
            Text(d.item, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Box(Modifier.width(110.dp)) { Field("", dmgAmt[i], { v -> dmgAmt[i] = v.filter(Char::isDigit) }, placeholder = "₹", number = true) }
        }
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field("Other charge", extraNote, { extraNote = it }, Modifier.weight(1f), placeholder = "What for")
        Box(Modifier.width(110.dp)) { Field("", extra, { extra = it.filter(Char::isDigit) }, placeholder = "₹", number = true) }
    }
    Field("Condition notes", notes, { notes = it }, placeholder = "e.g. All OK, box and cables returned", singleLine = false, minLines = 2)
    CGCard(Modifier.padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Extra to collect", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            AnimatedNumber(charges, true, 20.sp, C.Ink)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(collected, { collected = it }, colors = CheckboxDefaults.colors(checkedColor = C.Green))
            Text("Customer has paid these charges")
        }
    }
    CGButton("Mark return done", Modifier.fillMaxWidth().padding(top = 16.dp), color = C.Green, busy = busy) {
        busy = true
        val info = ReturnInfo(date, lateDays, lateFee, damages, extra.toIntOrNull() ?: 0, extraNote.trim(), charges, notes.trim(), collected || charges == 0)
        vm.run("Return recorded", {
            vm.repo.releaseLocks(b.id, D.range(date, D.add(b.end, 30)))
            vm.repo.setStatus(b, Status.RETURNED, mapOf("returnInfo" to info.toMap(), "returnedAt" to System.currentTimeMillis()),
                if (charges > 0) "extra ${inr(charges)}" else "")
        }) { busy = false; if (it) onBack() }
    }
}

@Composable
private fun ExtendForm(vm: AdminViewModel, b: Booking, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val bundle = settings.bundle(b.bundleId)
    var start by remember { mutableStateOf(b.start) }
    var end by remember { mutableStateOf(b.end) }
    val days = D.diff(start, end)
    val auto = if (days > 0 && bundle != null) calcPrice(bundle.tiers, days, settings.capAtNextTier).total else 0
    var amt by remember(auto) { mutableStateOf(auto.toString()) }
    var busy by remember { mutableStateOf(false) }
    val rent = amt.toIntOrNull() ?: auto
    val extra = maxOf(0, rent - b.discount - b.total)

    BackRow("Change dates", onBack)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DateField("Pickup", start, Modifier.weight(1f), enabled = b.status != Status.ACTIVE) { start = it }
        DateField("Return", end, Modifier.weight(1f)) { end = it }
    }
    CGCard(Modifier.padding(top = 12.dp)) {
        KV("Days", "$days", bold = true)
        KV("New rent (pricing rules)", inr(auto))
        KV("Already paid", inr(b.total))
        Field("Rent to record (edit if you agreed another price)", amt, { amt = it.filter(Char::isDigit) }, number = true)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Collect extra", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            AnimatedNumber(extra, true, 20.sp, C.Ink)
        }
    }
    CGButton("Save new dates", Modifier.fillMaxWidth().padding(top = 16.dp), enabled = days >= 1, busy = busy) {
        busy = true
        val oldD = D.range(b.start, b.end); val newD = D.range(start, end)
        vm.run("Dates updated", {
            try {
                vm.repo.addLocks(b.id, newD.filter { it !in oldD })
            } catch (e: DatesTaken) { throw Exception("Some of those dates are booked by another customer") }
            vm.repo.releaseLocks(b.id, oldD.filter { it !in newD })
            vm.repo.updateBooking(b.id, mapOf(
                "start" to start, "end" to end, "days" to days, "baseAmount" to rent, "total" to maxOf(0, rent - b.discount),
                "history" to com.google.firebase.firestore.FieldValue.arrayUnion(mapOf(
                    "at" to System.currentTimeMillis(), "status" to b.status.key, "by" to "admin",
                    "note" to "dates changed ${D.short(b.start)}–${D.short(b.end)} → ${D.short(start)}–${D.short(end)}")),
            ))
        }) { busy = false; if (it) onBack() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineBookingSheet(vm: AdminViewModel, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var bundleId by remember { mutableStateOf(settings.bundles.firstOrNull()?.id ?: "") }
    var start by remember { mutableStateOf(D.today()) }
    var end by remember { mutableStateOf(D.add(D.today(), 1)) }
    var active by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var payMode by remember { mutableStateOf("cash_pickup") }   // "paid" or "cash_pickup"
    var picked by remember { mutableStateOf<String?>(null) }
    val customers by vm.customers.collectAsState()
    val q = (if (phone.length >= 3) phone else name.trim()).lowercase()
    val suggestions = if (q.length < 2 || picked != null) emptyList() else customers.filter { c ->
        c.phone.contains(q) || c.name.lowercase().contains(q)
    }.take(5)
    val bundle = settings.bundle(bundleId)
    val days = D.diff(start, end)
    val auto = if (days > 0 && bundle != null) calcPrice(bundle.tiers, days, settings.capAtNextTier).total else 0
    var amt by remember(auto) { mutableStateOf(auto.toString()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = C.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Offline booking", style = MaterialTheme.typography.titleLarge)
            Text("For walk-in or phone bookings. Blocks the dates on the website too.", color = C.Muted)
            Field("Customer name", name, { name = it; picked = null }, placeholder = "Type a name or mobile to find a customer")
            Field("Mobile", phone, { phone = it.filter(Char::isDigit).takeLast(10); picked = null }, phone = true)
            AnimatedVisibility(suggestions.isNotEmpty()) {
                Column(Modifier.padding(top = 8.dp)) {
                    Text("Existing customers", style = MaterialTheme.typography.labelMedium)
                    suggestions.forEach { c ->
                        CGCard(Modifier.padding(top = 6.dp), padding = 12.dp, onClick = {
                            name = c.name; phone = c.phone; picked = c.key
                            address = c.fields["address"].orEmpty().ifEmpty { c.bookings.firstNotNullOfOrNull { it.fields["address"]?.takeIf(String::isNotBlank) }.orEmpty() }
                        }) {
                            Text(c.name.ifEmpty { "—" }, fontWeight = FontWeight.Bold, color = C.Ink)
                            Text("${c.phone} · ${c.count} booking${if (c.count == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (picked != null) Text("Details filled from the existing customer.", color = C.Green, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
            Text("Bundle", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                settings.bundles.forEach { bu ->
                    val on = bu.id == bundleId
                    CGButton(bu.name.removePrefix("PS5 + "), Modifier.weight(1f), color = if (on) C.Ink else C.Surface,
                        content = if (on) Color.White else C.Ink, border = if (on) null else C.Line, height = 44.dp) { bundleId = bu.id }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Pickup", start, Modifier.weight(1f)) { start = it }
                DateField("Return", end, Modifier.weight(1f)) { end = it }
            }
            Text("Payment", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("cash_pickup" to "Cash at pickup", "paid" to "Already paid").forEach { (k, l) ->
                    val on = payMode == k
                    CGButton(l, Modifier.weight(1f), color = if (on) C.Ink else C.Surface, content = if (on) Color.White else C.Ink,
                        border = if (on) null else C.Line, height = 44.dp) { payMode = k }
                }
            }
            Field((if (payMode == "paid") "Amount received (₹)" else "Amount to collect (₹)") + " · $days day${if (days == 1) "" else "s"}", amt, { amt = it.filter(Char::isDigit) }, number = true)
            SwitchRow("Already with customer", active, "Off = confirmed, not picked up yet") { active = it }
            Field("Address / notes", address, { address = it }, singleLine = false, minLines = 2)
            CGButton("Save booking", Modifier.fillMaxWidth().padding(top = 16.dp), busy = busy) {
                when {
                    name.isBlank() -> vm.toast("Enter the customer's name")
                    phone.length != 10 -> vm.toast("Enter a 10-digit mobile number")
                    days < 1 -> vm.toast("Return must be after pickup")
                    bundle == null -> vm.toast("Pick a bundle")
                    else -> {
                        busy = true
                        val now = System.currentTimeMillis()
                        val st = if (active) Status.ACTIVE else Status.CONFIRMED
                        val total = amt.toIntOrNull() ?: auto
                        val id = Repo.newCode()
                        vm.run("Booking saved", {
                            try {
                                vm.repo.createOffline(mapOf(
                                    "id" to id, "uid" to "", "source" to "manual", "customerName" to name.trim(), "phone" to phone,
                                    "email" to "", "bundleId" to bundle.id, "bundleName" to bundle.name, "start" to start, "end" to end,
                                    "days" to days, "baseAmount" to total, "priceRule" to "offline", "couponCode" to "", "discount" to 0,
                                    "total" to total, "fields" to mapOf("address" to address.trim()), "status" to st.key,
                                    "paymentMode" to (if (payMode == "paid" || active) "cash" else "cash_pickup"), "cashDue" to (payMode == "cash_pickup" && !active),
                                    "createdAt" to now, "updatedAt" to now,
                                    "history" to listOf(mapOf("at" to now, "status" to st.key, "by" to "admin", "note" to "offline booking")),
                                ), start, end)
                            } catch (e: DatesTaken) { throw Exception("Those dates are already booked") }
                        }) { busy = false; if (it) onDismiss() }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockDatesSheet(vm: AdminViewModel, onDismiss: () -> Unit) {
    val blocks by vm.blocks.collectAsState()
    var from by remember { mutableStateOf(D.today()) }
    var to by remember { mutableStateOf(D.today()) }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val n = D.diff(from, to) + 1
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Block dates", style = MaterialTheme.typography.titleLarge)
            Text("Customers will see these days as booked on the website. Both dates are included.", color = C.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("From", from, Modifier.weight(1f)) { from = it; if (to < it) to = it }
                DateField("To", to, Modifier.weight(1f)) { to = it }
            }
            Field("Reason (only you see this)", reason, { reason = it }, placeholder = "e.g. Personal use, travelling")
            CGButton(if (n >= 1) "Block $n day${if (n == 1) "" else "s"}" else "Pick valid dates", Modifier.fillMaxWidth().padding(top = 16.dp),
                enabled = n >= 1, busy = busy) {
                busy = true
                vm.run("Dates blocked", {
                    try { vm.repo.addBlock(from, to, reason.trim()) }
                    catch (e: DatesTaken) { throw Exception("A customer booking already holds some of those dates") }
                }) { busy = false; if (it) reason = "" }
            }
            val current = blocks.filter { it.to >= D.today() }
            if (current.isNotEmpty()) {
                SectionLabel("Blocked now")
                current.forEach { b ->
                    CGCard(Modifier.padding(bottom = 10.dp), padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (b.from == b.to) D.long(b.from) else "${D.short(b.from)} – ${D.short(b.to)}", style = MaterialTheme.typography.titleSmall)
                                Text("${b.days.size} day${if (b.days.size == 1) "" else "s"}${if (b.reason.isNotEmpty()) " · " + b.reason else ""}", style = MaterialTheme.typography.bodySmall)
                            }
                            androidx.compose.material3.TextButton(onClick = { vm.run("Unblocked", { vm.repo.removeBlock(b) }) }) {
                                Text("Unblock", color = C.Red, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EditDetailsForm(vm: AdminViewModel, b: Booking, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val labels = settings.formFields.associate { it.id to it.label } + b.fieldLabels
    var name by remember { mutableStateOf(b.customerName) }
    var phone by remember { mutableStateOf(b.phone) }
    var email by remember { mutableStateOf(b.email) }
    val keys = remember { (b.fields.keys + listOf("address")).filter { it !in listOf("fullName", "phone") }.distinct() }
    val values = remember { androidx.compose.runtime.mutableStateMapOf<String, String>().apply { keys.forEach { put(it, b.fields[it].orEmpty()) } } }
    var busy by remember { mutableStateOf(false) }
    BackRow("Edit details", onBack)
    Field("Customer name", name, { name = it })
    Field("Mobile", phone, { phone = it.filter(Char::isDigit).takeLast(10) }, phone = true)
    Field("Email", email, { email = it.trim() })
    keys.forEach { k -> Field(labels[k] ?: k, values[k].orEmpty(), { values[k] = it }, singleLine = k != "address", minLines = if (k == "address") 2 else 1) }
    CGButton("Save changes", Modifier.fillMaxWidth().padding(top = 16.dp), busy = busy) {
        when {
            name.isBlank() -> vm.toast("Enter the customer's name")
            phone.length != 10 -> vm.toast("Enter a 10-digit mobile number")
            else -> {
                busy = true
                val f = b.fields.toMutableMap().apply { values.forEach { (k, v) -> put(k, v.trim()) }; if (containsKey("fullName")) put("fullName", name.trim()); if (containsKey("phone")) put("phone", phone) }
                vm.run("Details updated", { vm.repo.updateBooking(b.id, mapOf("customerName" to name.trim(), "phone" to phone, "email" to email, "fields" to f)) }) { busy = false; if (it) onBack() }
            }
        }
    }
}

@Composable
private fun RefundForm(vm: AdminViewModel, b: Booking, onBack: () -> Unit) {
    var amt by remember { mutableStateOf(b.total.toString()) }
    var mode by remember { mutableStateOf("UPI") }
    var note by remember { mutableStateOf("") }
    val canCancel = b.status == Status.CONFIRMED
    var cancel by remember { mutableStateOf(canCancel) }
    var busy by remember { mutableStateOf(false) }
    val amount = amt.toIntOrNull() ?: 0
    BackRow("Give refund", onBack)
    Text("Paid ${inr(b.total)} · ${b.customerName}", color = C.Muted)
    Field("Refund amount (₹)", amt, { amt = it.filter(Char::isDigit) }, number = true)
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(b.total to "Full", b.total / 2 to "Half").forEach { (v, l) ->
            CGButton("$l · ${inr(v)}", Modifier.weight(1f), color = if (amount == v) C.Ink else C.Surface,
                content = if (amount == v) Color.White else C.Ink, border = if (amount == v) null else C.Line, height = 40.dp) { amt = v.toString() }
        }
    }
    Text("Refunded by", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("UPI", "Cash", "Bank").forEach { m ->
            val on = mode == m
            CGButton(m, Modifier.weight(1f), color = if (on) C.Ink else C.Surface, content = if (on) Color.White else C.Ink,
                border = if (on) null else C.Line, height = 40.dp) { mode = m }
        }
    }
    Field("Reason / note (customer sees this)", note, { note = it }, placeholder = "e.g. Cancelled due to console issue")
    if (canCancel) SwitchRow("Also cancel the booking", cancel, "Frees the dates for other customers") { cancel = it }
    Text("Send the money yourself from your UPI app or in cash. This only records the refund.", style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 10.dp))
    CGButton("Record refund of ${inr(amount)}", Modifier.fillMaxWidth().padding(top = 14.dp), color = C.Purple,
        enabled = amount in 1..b.total, busy = busy) {
        busy = true
        val refund = mapOf("amount" to amount, "mode" to mode, "note" to note.trim(), "at" to System.currentTimeMillis())
        vm.run("Refund recorded", {
            if (cancel && canCancel) {
                vm.repo.releaseLocks(b.id, D.range(b.start, D.add(b.end, 30)))
                vm.repo.setStatus(b, Status.CANCELLED, mapOf("refund" to refund, "adminNote" to note.trim().ifEmpty { "Cancelled · refunded ${inr(amount)}" }),
                    "refunded ${inr(amount)}")
            } else {
                vm.repo.updateBooking(b.id, mapOf("refund" to refund,
                    "history" to com.google.firebase.firestore.FieldValue.arrayUnion(mapOf("at" to System.currentTimeMillis(), "status" to b.status.key,
                        "by" to "admin", "note" to "refunded ${inr(amount)} by $mode"))))
                if (note.isNotBlank()) vm.repo.updateBooking(b.id, mapOf("adminNote" to note.trim()))
            }
        }) { busy = false; if (it) onBack() }
    }
}
