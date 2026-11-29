package com.consolegaming.admin.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.consolegaming.admin.AdminViewModel
import com.consolegaming.admin.BuildConfig
import com.consolegaming.admin.Session
import com.consolegaming.admin.UpdateState
import com.consolegaming.admin.data.Status

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Outlined.Home), Bookings("Bookings", Icons.Outlined.CalendarMonth),
    Customers("Customers", Icons.Outlined.People), Coupons("Coupons", Icons.Outlined.LocalOffer),
    Settings("Settings", Icons.Outlined.Settings),
}

@Composable
fun AdminRoot(vm: AdminViewModel, activity: Activity) {
    val session by vm.session.collectAsState()
    val update by vm.update.collectAsState()
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        AnimatedContent(session, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "session",
            contentKey = { it::class }) { s ->
            when (s) {
                Session.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = C.Blue) }
                is Session.SignedOut -> LoginScreen(s) { vm.signIn(activity) }
                is Session.NotAdmin -> NotAdminScreen(s, onRetry = vm::recheckAdmin, onSignOut = vm::signOut)
                Session.Ready -> MainShell(vm)
            }
        }
        (update as? UpdateState.Required)?.let { UpdateScreen(it) { vm.startUpdate(activity) } }
    }
}

@Composable
private fun BrandMark(size: Int = 64) {
    val t = rememberInfiniteTransition(label = "float")
    val y by t.animateFloat(-4f, 4f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "y")
    Box(
        Modifier.size(size.dp).graphicsLayer { translationY = y }
            .background(C.Blue, RoundedCornerShape((size * 0.3).dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.SportsEsports, null, tint = Color.White, modifier = Modifier.size((size * 0.55).dp)) }
}

@Composable
private fun LoginScreen(s: Session.SignedOut, onSignIn: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.BlueSoft, C.Bg))).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        BrandMark(72)
        Spacer(Modifier.height(22.dp))
        Text("Console Gaming", style = MaterialTheme.typography.headlineSmall)
        Text("Admin", color = C.Muted, fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        Text("Manage bookings, returns, customers and your website.", color = C.Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        CGButton("Continue with Google", Modifier.fillMaxWidth(), busy = s.busy, onClick = onSignIn)
        AnimatedVisibility(s.error != null) {
            Text(s.error.orEmpty(), color = C.Red, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun NotAdminScreen(s: Session.NotAdmin, onRetry: () -> Unit, onSignOut: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Not an admin yet", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Signed in as ${s.email}. To make this account an admin, open Firebase console → Firestore → collection \"admins\" → add a document with this ID:", color = C.Muted)
        Spacer(Modifier.height(14.dp))
        CGCard {
            Text(s.uid, color = C.Ink, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            GhostButton("Copy ID", Modifier.fillMaxWidth(), Icons.Outlined.ContentCopy) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("uid", s.uid))
            }
        }
        Spacer(Modifier.height(16.dp))
        CGButton("I've added it – check again", Modifier.fillMaxWidth(), Icons.Outlined.Refresh, onClick = onRetry)
        Spacer(Modifier.height(10.dp))
        GhostButton("Sign out", Modifier.fillMaxWidth(), onClick = onSignOut)
    }
}

@Composable
private fun MainShell(vm: AdminViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var bookingFilter by rememberSaveable { mutableStateOf("action") }
    var openBooking by remember { mutableStateOf<String?>(null) }
    val bookings by vm.bookings.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.toast.collect { snackbar.showSnackbar(it) } }
    val badge = bookings.count { it.status == Status.PAYMENT || it.isOverdue }

    BackHandler(enabled = tab != Tab.Home) { tab = Tab.Home }

    Scaffold(
        containerColor = C.Bg,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = {
                            if (t == Tab.Bookings && badge > 0) BadgedBox(badge = { Badge(containerColor = C.Red) { Text("$badge") } }) { Icon(t.icon, null) }
                            else Icon(t.icon, null)
                        },
                        label = { Text(t.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = C.Blue, selectedTextColor = C.Blue,
                            indicatorColor = C.BlueSoft, unselectedIconColor = C.Dim, unselectedTextColor = C.Dim),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()).statusBarsPadding()) {
            AnimatedContent(tab, transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 24 }) togetherWith fadeOut(tween(120))
            }, label = "tab") { t ->
                val contentPad = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
                when (t) {
                    Tab.Home -> HomeScreen(vm, contentPad, onOpen = { openBooking = it }, onFilter = { bookingFilter = it; tab = Tab.Bookings })
                    Tab.Bookings -> BookingsScreen(vm, contentPad, bookingFilter, { bookingFilter = it }) { openBooking = it }
                    Tab.Customers -> CustomersScreen(vm, contentPad) { openBooking = it }
                    Tab.Coupons -> CouponsScreen(vm, contentPad)
                    Tab.Settings -> SettingsScreen(vm, contentPad)
                }
            }
        }
    }
    openBooking?.let { id -> BookingSheet(vm, id, onDismiss = { openBooking = null }) }
}

/** Full-screen, non-dismissable update screen (same as Upsell Leads). */
@Composable
private fun UpdateScreen(state: UpdateState.Required, onUpdate: () -> Unit) {
    BackHandler(enabled = true) {}
    val progress by animateFloatAsState(state.progress, tween(200), label = "progress")
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.BlueSoft, Color.White)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(80)
            Spacer(Modifier.height(24.dp))
            Text("Update available", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text("Version ${state.info.versionName} is ready. You're on ${BuildConfig.VERSION_NAME}.", color = C.Muted, textAlign = TextAlign.Center)
            if (state.info.notes.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(state.info.notes, color = C.Ink, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(14.dp)).padding(14.dp))
            }
            Spacer(Modifier.height(26.dp))
            AnimatedVisibility(state.downloading) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LinearProgressIndicator(progress = { progress }, strokeCap = StrokeCap.Round, color = C.Blue, trackColor = C.Line,
                        modifier = Modifier.fillMaxWidth().height(8.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Downloading… ${(progress * 100).toInt()}%", color = C.Muted)
                    Spacer(Modifier.height(18.dp))
                }
            }
            val label = when {
                state.downloading -> "Downloading…"
                state.waitingForPermission -> "Allow install, then come back"
                state.installing -> "Install update"
                else -> "Update now"
            }
            CGButton(label, Modifier.fillMaxWidth(), color = C.Ink, enabled = !state.downloading, onClick = onUpdate)
            if (state.waitingForPermission) {
                Text("Turn on \"Allow from this source\" for CG Admin, then press back.", color = C.Muted, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
            }
            AnimatedVisibility(state.error != null) {
                Text(state.error.orEmpty(), color = C.Red, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }
}

@Composable
fun rowSpacer() = Row(Modifier.fillMaxWidth()) {}
