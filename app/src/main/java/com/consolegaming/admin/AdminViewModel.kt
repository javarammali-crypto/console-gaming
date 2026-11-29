package com.consolegaming.admin

import android.app.Activity
import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.consolegaming.admin.data.Booking
import com.consolegaming.admin.data.Coupon
import com.consolegaming.admin.data.Customer
import com.consolegaming.admin.data.Defaults
import com.consolegaming.admin.data.Repo
import com.consolegaming.admin.data.Settings
import com.consolegaming.admin.data.SignInCancelled
import com.consolegaming.admin.data.asMap
import com.consolegaming.admin.data.str
import com.consolegaming.admin.update.ReleaseInfo
import com.consolegaming.admin.update.UpdateManager
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface Session {
    data object Loading : Session
    data class SignedOut(val error: String? = null, val busy: Boolean = false) : Session
    data class NotAdmin(val uid: String, val email: String) : Session
    data object Ready : Session
}

sealed interface UpdateState {
    data object None : UpdateState
    data class Required(
        val info: ReleaseInfo,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val installing: Boolean = false,
        val waitingForPermission: Boolean = false,
        val error: String? = null,
    ) : UpdateState
}

class AdminViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    private val updater = UpdateManager(app)

    private val _session = MutableStateFlow<Session>(Session.Loading)
    val session: StateFlow<Session> = _session.asStateFlow()

    private val _bookings = MutableStateFlow<List<Booking>>(emptyList())
    val bookings: StateFlow<List<Booking>> = _bookings.asStateFlow()
    private val _settings = MutableStateFlow(Defaults.settings)
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    private val _coupons = MutableStateFlow<List<Coupon>>(emptyList())
    val coupons: StateFlow<List<Coupon>> = _coupons.asStateFlow()
    private val _blocks = MutableStateFlow<List<com.consolegaming.admin.data.Block>>(emptyList())
    val blocks: StateFlow<List<com.consolegaming.admin.data.Block>> = _blocks.asStateFlow()
    private val _users = MutableStateFlow<List<Map<String, Any?>>>(emptyList())
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Short messages shown as a snackbar ("Confirmed", "Saved", errors). */
    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toast = _toast.asSharedFlow()
    fun toast(msg: String) { _toast.tryEmit(msg) }

    /**
     * One customer per mobile number. Offline bookings, website bookings and the customer's
     * saved profile all merge when the 10-digit mobile matches. A website account without a
     * mobile yet falls back to its login ID.
     */
    val customers: StateFlow<List<Customer>> = combine(_users, _bookings) { users, bookings ->
        fun phoneKey(p: String) = p.filter { it.isDigit() }.takeLast(10).takeIf { it.length == 10 }
        val out = linkedMapOf<String, Customer>()
        val uidToKey = mutableMapOf<String, String>()
        users.forEach { u ->
            val uid = u["uid"].str(); if (uid.isEmpty()) return@forEach
            val k = phoneKey(u["phone"].str()) ?: "uid:$uid"
            uidToKey[uid] = k
            val prev = out[k]
            out[k] = Customer(k, prev?.name?.ifEmpty { null } ?: u["name"].str(), phoneKey(u["phone"].str()) ?: "", u["email"].str(),
                u["fields"].asMap().mapValues { it.value.str() }, u["files"].asMap().mapValues { it.value.str() }, prev?.bookings ?: emptyList())
        }
        bookings.forEach { b ->
            val k = phoneKey(b.phone) ?: uidToKey[b.uid] ?: "uid:${b.uid}"
            val c = out[k] ?: Customer(k, b.customerName, phoneKey(b.phone) ?: "", b.email, b.fields, b.files, emptyList())
            out[k] = c.copy(name = c.name.ifEmpty { b.customerName }, email = c.email.ifEmpty { b.email },
                bookings = c.bookings + b, fields = c.fields.ifEmpty { b.fields }, files = c.files.ifEmpty { b.files })
        }
        out.values.sortedByDescending { it.last }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val listeners = mutableListOf<ListenerRegistration>()
    private var lastUpdateCheck = 0L

    init {
        checkForUpdate()
        val u = repo.user
        if (u == null) _session.value = Session.SignedOut() else viewModelScope.launch { afterSignIn() }
    }

    private suspend fun afterSignIn() {
        val u = repo.user ?: run { _session.value = Session.SignedOut(); return }
        if (!repo.isAdmin(u.uid)) { _session.value = Session.NotAdmin(u.uid, u.email.orEmpty()); return }
        startListening()
        _session.value = Session.Ready
    }

    private fun startListening() {
        stopListening()
        listeners += repo.listenBookings({ _bookings.value = it; _loaded.value = true }, { toast("Couldn't load bookings: ${it.message}") })
        listeners += repo.listenSettings { _settings.value = it }
        listeners += repo.listenCoupons { _coupons.value = it }
        listeners += repo.listenUsers { _users.value = it }
        listeners += repo.listenBlocks { _blocks.value = it }
    }

    private fun stopListening() { listeners.forEach { it.remove() }; listeners.clear() }

    fun signIn(activity: Activity) {
        _session.value = Session.SignedOut(busy = true)
        viewModelScope.launch {
            try {
                repo.signInWithGoogle(activity)
                afterSignIn()
            } catch (e: SignInCancelled) {
                _session.value = Session.SignedOut()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _session.value = Session.SignedOut(error = e.message ?: "Sign-in failed")
            }
        }
    }

    fun recheckAdmin() { _session.value = Session.Loading; viewModelScope.launch { afterSignIn() } }

    fun signOut() {
        viewModelScope.launch {
            stopListening(); repo.signOut()
            _bookings.value = emptyList(); _loaded.value = false
            _session.value = Session.SignedOut()
        }
    }

    /** Runs a write and reports success/failure as a snackbar. */
    fun run(success: String? = null, block: suspend () -> Unit, after: (ok: Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                block(); success?.let { toast(it) }; after(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.message ?: "Something went wrong"); after(false)
            }
        }
    }

    override fun onCleared() { stopListening(); super.onCleared() }

    // ---------------- Forced updates (same as Upsell Leads) ----------------
    private val _update = MutableStateFlow<UpdateState>(UpdateState.None)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    fun onAppResumed(activity: Activity) {
        when (val s = _update.value) {
            is UpdateState.Required -> {
                if (s.waitingForPermission && updater.canInstall()) startUpdate(activity)
                else if (s.installing) _update.value = s.copy(installing = false)
            }
            UpdateState.None -> if (SystemClock.elapsedRealtime() - lastUpdateCheck > 10 * 60_000L) checkForUpdate()
        }
    }

    fun checkForUpdate() {
        lastUpdateCheck = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            val info = updater.fetchLatest() ?: return@launch
            if (updater.isNewer(info) && _update.value == UpdateState.None) _update.value = UpdateState.Required(info)
        }
    }

    fun startUpdate(activity: Activity) {
        val s = _update.value as? UpdateState.Required ?: return
        if (s.downloading) return
        if (!updater.canInstall()) {
            _update.value = s.copy(waitingForPermission = true, error = null)
            updater.openInstallPermissionSettings(activity)
            return
        }
        viewModelScope.launch {
            _update.value = s.copy(downloading = true, progress = 0f, waitingForPermission = false, error = null)
            try {
                val file = updater.download(s.info) { p ->
                    (_update.value as? UpdateState.Required)?.let { _update.value = it.copy(progress = p) }
                }
                _update.value = s.copy(downloading = false, progress = 1f, installing = true, error = null)
                updater.install(activity, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _update.value = s.copy(downloading = false, error = "Download failed. Check your internet and try again. (${e.message})")
            }
        }
    }
}
