package com.consolegaming.admin.data

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.consolegaming.admin.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await

class SignInCancelled : Exception("Sign-in cancelled")
class DatesTaken : Exception("Some of those dates are already booked")

/** Everything the admin app reads and writes. Same Firestore collections as the website. */
class Repo(private val context: Context) {
    private val auth = FirebaseAuth.getInstance()
    val db: FirebaseFirestore = FirebaseFirestore.getInstance()
    private val credentialManager = CredentialManager.create(context)

    val user: FirebaseUser? get() = auth.currentUser

    // ---------------- auth ----------------
    suspend fun signInWithGoogle(activity: Activity): FirebaseUser {
        val clientId = context.getString(R.string.default_web_client_id)
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            credentialManager.getCredential(activity, request)
        } catch (e: GetCredentialCancellationException) {
            throw SignInCancelled()
        } catch (e: NoCredentialException) {
            throw Exception("No Google account found on this phone. Add one in phone Settings → Accounts.")
        } catch (e: GetCredentialException) {
            throw Exception("Google sign-in failed: ${e.message ?: e.type}")
        }
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw Exception("Unexpected sign-in response. Please try again.")
        }
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        return auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await().user
            ?: throw Exception("Sign-in failed. Please try again.")
    }

    suspend fun signOut() {
        auth.signOut()
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
    }

    suspend fun isAdmin(uid: String): Boolean =
        runCatching { db.collection("admins").document(uid).get().await().exists() }.getOrDefault(false)

    // ---------------- live listeners ----------------
    fun listenBookings(onChange: (List<Booking>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration =
        db.collection("bookings").addSnapshotListener { snap, e ->
            if (e != null) { onError(e); return@addSnapshotListener }
            onChange(snap?.documents?.map { Booking.from(it.data ?: emptyMap()) }?.sortedByDescending { it.createdAt } ?: emptyList())
        }

    fun listenSettings(onChange: (Settings) -> Unit): ListenerRegistration =
        db.collection("settings").document("main").addSnapshotListener { snap, _ ->
            onChange(Settings.from(snap?.data))
        }

    fun listenCoupons(onChange: (List<Coupon>) -> Unit): ListenerRegistration =
        db.collection("coupons").addSnapshotListener { snap, _ ->
            onChange(snap?.documents?.map { Coupon.from(it.data ?: emptyMap()) }?.sortedByDescending { it.createdAt } ?: emptyList())
        }

    fun listenUsers(onChange: (List<Map<String, Any?>>) -> Unit): ListenerRegistration =
        db.collection("users").addSnapshotListener { snap, _ ->
            onChange(snap?.documents?.map { it.data ?: emptyMap() } ?: emptyList())
        }

    // ---------------- images ----------------
    suspend fun getUpload(id: String): String =
        db.collection("uploads").document(id).get().await().getString("data").orEmpty()

    suspend fun getPublicImage(ref: String): String {
        if (!ref.startsWith("img:")) return ""
        return db.collection("publicImages").document(ref.removePrefix("img:")).get().await().getString("data").orEmpty()
    }

    suspend fun savePublicImage(dataUrl: String): String {
        val r = db.collection("publicImages").add(mapOf("data" to dataUrl, "createdAt" to System.currentTimeMillis())).await()
        return "img:" + r.id
    }

    // ---------------- bookings ----------------
    private fun historyEntry(status: Status, note: String = "") =
        mapOf("at" to System.currentTimeMillis(), "status" to status.key, "by" to "admin", "note" to note)

    suspend fun setStatus(b: Booking, status: Status, extra: Map<String, Any?> = emptyMap(), note: String = "") {
        val patch = mutableMapOf<String, Any?>(
            "status" to status.key, "updatedAt" to System.currentTimeMillis(),
            "history" to FieldValue.arrayUnion(historyEntry(status, note)),
        )
        patch.putAll(extra)
        db.collection("bookings").document(b.id).update(patch).await()
    }

    suspend fun updateBooking(id: String, patch: Map<String, Any?>) {
        db.collection("bookings").document(id).update(patch + ("updatedAt" to System.currentTimeMillis())).await()
    }

    /** Blocks [dates] for this booking. Fails if another booking already holds any of them. */
    suspend fun addLocks(bookingId: String, dates: List<String>) {
        if (dates.isEmpty()) return
        for (d in dates) {
            val s = db.collection("locks").document(d).get().await()
            if (s.exists() && s.getString("bookingId") != bookingId) throw DatesTaken()
        }
        val batch = db.batch()
        dates.forEach { batch.set(db.collection("locks").document(it), mapOf("date" to it, "bookingId" to bookingId, "uid" to "")) }
        batch.commit().await()
    }

    suspend fun releaseLocks(bookingId: String, dates: List<String>) {
        for (d in dates) {
            val ref = db.collection("locks").document(d)
            val s = ref.get().await()
            if (s.exists() && s.getString("bookingId") == bookingId) ref.delete().await()
        }
    }

    suspend fun createOffline(b: Map<String, Any?>, start: String, end: String) {
        val id = b["id"].str()
        addLocks(id, D.range(start, end))
        db.collection("bookings").document(id).set(b).await()
    }

    // ---------------- blocked dates ----------------
    private val blocksDoc get() = db.collection("settings").document("blocks")

    fun listenBlocks(onChange: (List<Block>) -> Unit): ListenerRegistration =
        blocksDoc.addSnapshotListener { snap, _ ->
            onChange(snap?.get("list").asList().map { Block.from(it.asMap()) }.sortedBy { it.from })
        }

    /** Marks the days as booked on the website. Fails if a customer booking already holds any of them. */
    suspend fun addBlock(from: String, to: String, reason: String) {
        val b = Block("blk" + System.currentTimeMillis().toString(36), from, to, reason)
        addLocks("block:" + b.id, b.days)
        blocksDoc.set(mapOf("list" to FieldValue.arrayUnion(b.toMap())), com.google.firebase.firestore.SetOptions.merge()).await()
    }

    suspend fun removeBlock(b: Block) {
        releaseLocks("block:" + b.id, b.days)
        blocksDoc.update("list", FieldValue.arrayRemove(b.toMap())).await()
    }

    // ---------------- settings & coupons ----------------
    suspend fun saveSettings(s: Settings) { db.collection("settings").document("main").set(s.toMap()).await() }
    suspend fun saveCoupon(c: Coupon) { db.collection("coupons").document(c.code).set(c.toMap()).await() }
    suspend fun deleteCoupon(code: String) { db.collection("coupons").document(code).delete().await() }

    companion object {
        fun newCode(): String {
            val a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            return "CG" + (1..6).map { a.random() }.joinToString("")
        }
    }
}
