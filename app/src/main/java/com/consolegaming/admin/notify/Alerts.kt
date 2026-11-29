package com.consolegaming.admin.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.consolegaming.admin.MainActivity
import com.consolegaming.admin.R
import com.consolegaming.admin.data.Booking
import com.consolegaming.admin.data.D
import com.consolegaming.admin.data.inr
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Free "push" alerts: every ~15 minutes Android lets this worker check Firestore for
 * new payments to verify, overdue returns and returns due today, and shows a notification.
 */
object Alerts {
    const val CHANNEL = "bookings"

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Bookings", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New bookings, overdue returns and returns due today"
            }
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<CheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("booking-check", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun notify(ctx: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_cg)
            .setColor(0xFF0B5FD6.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

class CheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (FirebaseAuth.getInstance().currentUser == null) return Result.success()
        val prefs = applicationContext.getSharedPreferences("alerts", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet())!!.toMutableSet()
        val today = D.today()
        return try {
            val snap = FirebaseFirestore.getInstance().collection("bookings")
                .whereIn("status", listOf("payment_submitted", "active", "confirmed"))
                .get(Source.SERVER).await()
            val list = snap.documents.map { Booking.from(it.data ?: emptyMap()) }
            for (b in list) {
                val key: String; val title: String; val text: String
                when {
                    b.status.key == "payment_submitted" -> {
                        key = "pay:${b.id}"; title = "New booking · ${inr(b.total)}"
                        text = "${b.customerName} · ${b.bundleName} · ${D.short(b.start)}. Verify the payment."
                    }
                    b.isOverdue -> {
                        key = "over:${b.id}:$today"; title = "Overdue: ${b.customerName}"
                        text = "${b.overdueDays} day(s) late. Was due ${D.short(b.end)}."
                    }
                    b.dueToday -> {
                        key = "due:${b.id}"; title = "Return due today"
                        text = "${b.customerName} · ${b.bundleName}"
                    }
                    b.pickupToday -> {
                        key = "pick:${b.id}"; title = "Pickup today"
                        text = "${b.customerName} · ${b.bundleName}${b.fields["pickupTime"]?.let { " · $it" } ?: ""}"
                    }
                    else -> continue
                }
                if (key in seen) continue
                Alerts.notify(applicationContext, key.hashCode(), title, text)
                seen += key
            }
            // keep the set small
            val trimmed = if (seen.size > 400) seen.toList().takeLast(300).toSet() else seen
            prefs.edit().putStringSet("seen", trimmed).apply()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
