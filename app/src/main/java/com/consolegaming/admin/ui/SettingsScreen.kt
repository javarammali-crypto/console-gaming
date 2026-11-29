package com.consolegaming.admin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.BuildConfig
import com.consolegaming.admin.data.Bundle
import com.consolegaming.admin.data.D
import com.consolegaming.admin.data.Damage
import com.consolegaming.admin.data.Faq
import com.consolegaming.admin.data.FormField
import com.consolegaming.admin.data.Game
import com.consolegaming.admin.data.Settings
import com.consolegaming.admin.data.calcPrice
import com.consolegaming.admin.data.inr
import kotlinx.coroutines.launch

/** Which image slot the photo picker fills. */
private sealed interface Slot {
    data object Qr : Slot
    data object Hero : Slot
    data class BundleImg(val i: Int) : Slot
    data class GameImg(val b: Int, val g: Int) : Slot
}

@Composable
fun SettingsScreen(vm: AdminViewModel, pad: PaddingValues) {
    val live by vm.settings.collectAsState()
    var draft by remember { mutableStateOf<Settings?>(null) }
    val s = draft ?: live
    val dirty = draft != null
    fun edit(f: (Settings) -> Settings) { draft = f(s) }
    fun bundleEdit(i: Int, f: (Bundle) -> Bundle) = edit { st -> st.copy(bundles = st.bundles.mapIndexed { j, b -> if (j == i) f(b) else b }) }

    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var slot by remember { mutableStateOf<Slot?>(null) }
    var uploading by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = slot ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            try {
                val data = Images.compress(ctx, uri, if (target is Slot.GameImg) 700 else if (target is Slot.Qr) 1000 else 1400)
                val ref = vm.repo.savePublicImage(data)
                when (target) {
                    Slot.Qr -> edit { it.copy(qrImage = ref) }
                    Slot.Hero -> edit { it.copy(heroImage = ref) }
                    is Slot.BundleImg -> bundleEdit(target.i) { it.copy(image = ref) }
                    is Slot.GameImg -> bundleEdit(target.b) { b -> b.copy(games = b.games.mapIndexed { k, g -> if (k == target.g) g.copy(image = ref) else g }) }
                }
                vm.toast("Photo added. Tap Save to publish.")
            } catch (e: Exception) {
                vm.toast("Couldn't add photo: ${e.message}")
            } finally { uploading = false }
        }
    }
    fun pick(t: Slot) { slot = t; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    var fieldEdit by remember { mutableStateOf<Int?>(null) }   // -1 = new field
    var saving by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { PageTitle("Settings", "Changes go live on the website when you tap Save.") }

            item {
                Section("Business & payment", initiallyOpen = true) {
                    Field("Business name", s.businessName, { v -> edit { it.copy(businessName = v) } })
                    Field("Headline on website", s.tagline, { v -> edit { it.copy(tagline = v) } })
                    Field("Your WhatsApp number (with 91)", s.whatsapp, { v -> edit { it.copy(whatsapp = v.filter(Char::isDigit)) } }, placeholder = "919876543210", phone = true)
                    Field("Pickup address", s.pickupAddress, { v -> edit { it.copy(pickupAddress = v) } }, singleLine = false, minLines = 2)
                    Field("Google Maps link (optional)", s.pickupMapLink, { v -> edit { it.copy(pickupMapLink = v.trim()) } })
                    Field("UPI ID", s.upiId, { v -> edit { it.copy(upiId = v.trim()) } }, placeholder = "name@okhdfcbank")
                    Field("UPI name", s.upiName, { v -> edit { it.copy(upiName = v) } })
                    ImagePick("Payment QR code", s.qrImage, vm, uploading, onPick = { pick(Slot.Qr) }, onRemove = { edit { it.copy(qrImage = "") } })
                    ImagePick("Website banner photo", s.heroImage, vm, uploading, onPick = { pick(Slot.Hero) }, onRemove = { edit { it.copy(heroImage = "") } })
                }
            }

            item {
                Section("Bundles & pricing") {
                    Field("Max days per booking", s.maxDays.toString(), { v -> edit { it.copy(maxDays = v.filter(Char::isDigit).toIntOrNull() ?: 1) } }, number = true)
                    SwitchRow("Never charge more than the next package", s.capAtNextTier, "e.g. 6 days is never dearer than 7 days") { on -> edit { it.copy(capAtNextTier = on) } }
                    s.bundles.forEachIndexed { i, b -> BundleEditor(b, s.capAtNextTier, vm, uploading, { f -> bundleEdit(i, f) }, { pick(Slot.BundleImg(i)) }, { g -> pick(Slot.GameImg(i, g)) }) }
                }
            }

            item {
                Section("Booking form fields") {
                    Text("Details customers fill before paying. Add, edit, reorder or hide fields.", style = MaterialTheme.typography.bodySmall)
                    s.formFields.forEachIndexed { i, f ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(f.label + if (f.required) " *" else "", fontWeight = FontWeight.SemiBold, color = if (f.enabled) C.Ink else C.Dim, fontSize = 14.5.sp)
                                Text((FormField.TYPES.firstOrNull { it.first == f.type }?.second ?: f.type) + (if (!f.enabled) " · hidden" else "") + (if (f.locked) " · always on" else ""),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { edit { st -> st.copy(formFields = st.formFields.toMutableList().apply { add(i - 1, removeAt(i)) }) } }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                            IconButton(onClick = { edit { st -> st.copy(formFields = st.formFields.toMutableList().apply { add(i + 1, removeAt(i)) }) } }, enabled = i < s.formFields.size - 1) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                            IconButton(onClick = { fieldEdit = i }) { Icon(Icons.Outlined.Edit, "Edit") }
                        }
                    }
                    GhostButton("Add field", Modifier.fillMaxWidth().padding(top = 8.dp), Icons.Outlined.Add) { fieldEdit = -1 }
                }
            }

            item {
                Section("Terms & conditions") {
                    Text("One rule per line. Customers must agree before payment.", style = MaterialTheme.typography.bodySmall)
                    Field("", s.terms.joinToString("\n"), { v -> edit { it.copy(terms = v.split("\n")) } }, singleLine = false, minLines = 8)
                }
            }

            item {
                Section("Damage price list") {
                    s.damageCharges.forEachIndexed { i, d ->
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field("", d.item, { v -> edit { st -> st.copy(damageCharges = st.damageCharges.mapIndexed { j, x -> if (j == i) x.copy(item = v) else x }) } }, Modifier.weight(1f))
                            Field("", d.price, { v -> edit { st -> st.copy(damageCharges = st.damageCharges.mapIndexed { j, x -> if (j == i) x.copy(price = v) else x }) } }, Modifier.width(110.dp), placeholder = "₹ or text")
                            IconButton(onClick = { edit { st -> st.copy(damageCharges = st.damageCharges.filterIndexed { j, _ -> j != i }) } }) { Icon(Icons.Outlined.Close, "Remove", tint = C.Muted) }
                        }
                    }
                    TextButton(onClick = { edit { it.copy(damageCharges = it.damageCharges + Damage("", "")) } }) { Text("+ Add item") }
                    Text("Use a number (e.g. 2000) or text (e.g. Actual repair cost).", style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                Section("FAQs on website") {
                    s.faqs.forEachIndexed { i, f ->
                        CGCard(Modifier.padding(top = 10.dp), color = C.Surface2, border = C.Surface2, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Question ${i + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { edit { st -> st.copy(faqs = st.faqs.filterIndexed { j, _ -> j != i }) } }) { Icon(Icons.Outlined.Close, "Remove", tint = C.Muted) }
                            }
                            Field("", f.q, { v -> edit { st -> st.copy(faqs = st.faqs.mapIndexed { j, x -> if (j == i) x.copy(q = v) else x }) } }, placeholder = "Question")
                            Field("", f.a, { v -> edit { st -> st.copy(faqs = st.faqs.mapIndexed { j, x -> if (j == i) x.copy(a = v) else x }) } }, placeholder = "Answer", singleLine = false, minLines = 2)
                        }
                    }
                    TextButton(onClick = { edit { it.copy(faqs = it.faqs + Faq("", "")) } }) { Text("+ Add question") }
                }
            }

            item {
                Section("App & account") {
                    KV("App version", BuildConfig.VERSION_NAME)
                    KV("Signed in as", vm.repo.user?.email.orEmpty())
                    GhostButton("Check for updates", Modifier.fillMaxWidth().padding(top = 10.dp)) { vm.checkForUpdate(); vm.toast("Checking for updates…") }
                    GhostButton("Sign out", Modifier.fillMaxWidth().padding(top = 10.dp), Icons.AutoMirrored.Outlined.Logout) { vm.signOut() }
                }
            }
        }

        AnimatedVisibility(dirty, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Row(Modifier.fillMaxWidth().background(C.Bg).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Discard", Modifier.weight(1f)) { draft = null }
                CGButton("Save settings", Modifier.weight(1.6f), Icons.Outlined.Save, color = C.Green, busy = saving) {
                    val out = s.copy(terms = s.terms.map { it.trim() }.filter { it.isNotEmpty() },
                        faqs = s.faqs.filter { it.q.isNotBlank() && it.a.isNotBlank() },
                        damageCharges = s.damageCharges.filter { it.item.isNotBlank() })
                    when {
                        out.bundles.any { b -> b.tiers.none { it.key > 0 && it.value > 0 } } -> vm.toast("Each bundle needs at least one package price")
                        out.bundles.none { it.active } -> vm.toast("At least one bundle must be on")
                        else -> { saving = true; vm.run("Saved. Website updated.", { vm.repo.saveSettings(out) }) { ok -> saving = false; if (ok) draft = null } }
                    }
                }
            }
        }
    }

    fieldEdit?.let { idx -> FieldEditor(if (idx >= 0) s.formFields[idx] else null, onDone = { fieldEdit = null },
        onSave = { f -> edit { st -> st.copy(formFields = if (idx >= 0) st.formFields.mapIndexed { j, x -> if (j == idx) f else x } else st.formFields + f) } },
        onDelete = { edit { st -> st.copy(formFields = st.formFields.filterIndexed { j, _ -> j != idx }) } }) }
}

@Composable
private fun Section(title: String, initiallyOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "chev")
    CGCard(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().noRipple { open = !open }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, null, tint = C.Dim, modifier = Modifier.rotate(rot))
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().background(C.Surface).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
        }
    }
}

@Composable
private fun ImagePick(label: String, ref: String, vm: AdminViewModel, uploading: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(88.dp, 60.dp).clip(RoundedCornerShape(10.dp)).background(C.Surface2)) {
            if (ref.isNotEmpty()) AsyncDataImage(ref, Modifier.fillMaxSize()) { vm.repo.getPublicImage(ref) }
        }
        Spacer(Modifier.width(12.dp))
        GhostButton(if (ref.isEmpty()) "Upload" else "Change", icon = Icons.Outlined.PhotoCamera, onClick = { if (!uploading) onPick() })
        if (ref.isNotEmpty()) TextButton(onClick = onRemove) { Text("Remove", color = C.Red) }
    }
}

@Composable
private fun BundleEditor(b: Bundle, cap: Boolean, vm: AdminViewModel, uploading: Boolean, edit: ((Bundle) -> Bundle) -> Unit, pickImage: () -> Unit, pickGame: (Int) -> Unit) {
    CGCard(Modifier.padding(top = 14.dp), color = C.Surface2, border = C.Surface2, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(b.active, { on -> edit { it.copy(active = on) } })
        }
        Field("Name", b.name, { v -> edit { it.copy(name = v) } })
        Field("Short description", b.tagline, { v -> edit { it.copy(tagline = v) } })
        Field("Badge (optional)", b.badge, { v -> edit { it.copy(badge = v) } })
        SwitchRow("Highlight (sunset style)", b.highlight) { on -> edit { it.copy(highlight = on) } }
        ImagePick("Bundle photo", b.image, vm, uploading, pickImage) { edit { it.copy(image = "") } }

        Text("Package prices", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 14.dp))
        val keys = b.tiers.keys.sorted()
        keys.forEach { k ->
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("", k.toString(), { v ->
                    val nk = v.filter(Char::isDigit).toIntOrNull() ?: return@Field
                    if (nk > 0 && nk !in b.tiers.keys) edit { it.copy(tiers = it.tiers - k + (nk to (it.tiers[k] ?: 0))) }
                }, Modifier.width(76.dp), number = true)
                Text("days", color = C.Muted, modifier = Modifier.padding(bottom = 18.dp))
                Field("", (b.tiers[k] ?: 0).toString(), { v -> edit { it.copy(tiers = it.tiers + (k to (v.filter(Char::isDigit).toIntOrNull() ?: 0))) } }, Modifier.weight(1f), number = true)
                IconButton(onClick = { edit { it.copy(tiers = it.tiers - k) } }, modifier = Modifier.padding(bottom = 6.dp)) { Icon(Icons.Outlined.Close, "Remove", tint = C.Muted) }
            }
        }
        TextButton(onClick = { edit { var k = 1; while (k in it.tiers) k++; it.copy(tiers = it.tiers + (k to 0)) } }) { Text("+ Add package") }
        Text(listOf(2, 5, 6, 9).joinToString(" · ") { d -> "${d}d = ${inr(calcPrice(b.tiers, d, cap).total)}" }, style = MaterialTheme.typography.bodySmall)
        Field("Late fee per day (₹)", b.lateFeePerDay.toString(), { v -> edit { it.copy(lateFeePerDay = v.filter(Char::isDigit).toIntOrNull() ?: 0) } }, number = true)
        Field("What's included (one per line)", b.features.joinToString("\n"), { v -> edit { it.copy(features = v.split("\n")) } }, singleLine = false, minLines = 3)

        Text("Featured games", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 14.dp))
        b.games.forEachIndexed { gi, g ->
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.padding(bottom = 4.dp).size(48.dp).clip(RoundedCornerShape(10.dp)).background(C.Surface).noRipple { if (!uploading) pickGame(gi) }, contentAlignment = Alignment.Center) {
                    if (g.image.isNotEmpty()) AsyncDataImage(g.image, Modifier.fillMaxSize()) { vm.repo.getPublicImage(g.image) }
                    else Icon(Icons.Outlined.PhotoCamera, "Add photo", tint = C.Dim)
                }
                Field("", g.name, { v -> edit { bb -> bb.copy(games = bb.games.mapIndexed { k, x -> if (k == gi) x.copy(name = v) else x }) } }, Modifier.weight(1f))
                IconButton(onClick = { edit { bb -> bb.copy(games = bb.games.filterIndexed { k, _ -> k != gi }) } }, modifier = Modifier.padding(bottom = 6.dp)) { Icon(Icons.Outlined.Close, "Remove", tint = C.Muted) }
            }
        }
        TextButton(onClick = { edit { it.copy(games = it.games + Game("New game", "")) } }) { Text("+ Add game") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FieldEditor(existing: FormField?, onDone: () -> Unit, onSave: (FormField) -> Unit, onDelete: () -> Unit) {
    val f = existing ?: FormField("", "", "text", false, true, false, "", emptyList())
    var label by remember { mutableStateOf(f.label) }
    var type by remember { mutableStateOf(f.type) }
    var options by remember { mutableStateOf(f.options.joinToString("\n")) }
    var hint by remember { mutableStateOf(f.placeholder) }
    var required by remember { mutableStateOf(f.required) }
    var enabled by remember { mutableStateOf(f.enabled) }
    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(if (existing == null) "Add field" else "Edit field", style = MaterialTheme.typography.titleLarge)
            Field("Question / label", label, { label = it }, placeholder = "e.g. Instagram ID")
            Text("Type", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = C.Ink, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            FormField.TYPES.chunked(3).forEach { row ->
                Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (k, l) ->
                        val on = type == k
                        CGButton(l, Modifier.weight(1f), color = if (on) C.Ink else C.Surface, content = if (on) Color.White else C.Ink,
                            border = if (on) null else C.Line, height = 40.dp, enabled = !f.locked || on) { type = k }
                    }
                }
            }
            AnimatedVisibility(type == "select") { Field("Dropdown options (one per line)", options, { options = it }, singleLine = false, minLines = 3) }
            Field("Hint text (optional)", hint, { hint = it })
            if (!f.locked) {
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(required, { required = it }, colors = CheckboxDefaults.colors(checkedColor = C.Blue)); Text("Required") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(enabled, { enabled = it }, colors = CheckboxDefaults.colors(checkedColor = C.Blue)); Text("Show on booking form") }
            } else Text("Name and mobile are needed for every booking, so they can't be removed.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            CGButton(if (existing == null) "Add field" else "Done", Modifier.fillMaxWidth().padding(top = 16.dp)) {
                val opts = options.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                if (label.isBlank()) return@CGButton
                if (type == "select" && opts.isEmpty()) return@CGButton
                val id = f.id.ifEmpty { label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(24) + "_" + (100..999).random() }
                onSave(f.copy(id = id, label = label.trim(), type = type, options = opts, placeholder = hint.trim(),
                    required = if (f.locked) true else required, enabled = if (f.locked) true else enabled))
                onDone()
            }
            if (existing != null && !f.locked) GhostButton("Remove field", Modifier.fillMaxWidth().padding(top = 8.dp)) { onDelete(); onDone() }
            Text("Remember to tap Save settings afterwards.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Suppress("unused") private val unusedD = D
