package com.consolegaming.admin.data

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// ---------------------------------------------------------------------------
// Helpers for reading Firestore maps written by the website (numbers may be
// Long or Double, maps have String keys).
// ---------------------------------------------------------------------------
fun Any?.num(): Double = when (this) {
    is Number -> this.toDouble()
    is String -> this.toDoubleOrNull() ?: 0.0
    else -> 0.0
}
fun Any?.str(): String = when (this) {
    null -> ""
    is String -> this
    is Long -> this.toString()
    is Double -> if (this % 1.0 == 0.0) this.toLong().toString() else this.toString()
    else -> this.toString()
}
fun Any?.bool(default: Boolean = false): Boolean = (this as? Boolean) ?: default
@Suppress("UNCHECKED_CAST")
fun Any?.asMap(): Map<String, Any?> = (this as? Map<String, Any?>) ?: emptyMap()
@Suppress("UNCHECKED_CAST")
fun Any?.asList(): List<Any?> = (this as? List<Any?>) ?: emptyList()

private val inrFmt: NumberFormat = NumberFormat.getIntegerInstance(Locale("en", "IN"))
fun inr(v: Double): String = "₹" + inrFmt.format(Math.round(v))
fun inr(v: Int): String = inr(v.toDouble())

// ---------------------------------------------------------------------------
// Dates — stored as "yyyy-MM-dd" strings, same as the website.
// ---------------------------------------------------------------------------
object D {
    fun today(): String = LocalDate.now().toString()
    fun parse(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
    fun add(s: String, n: Int): String = (parse(s) ?: LocalDate.now()).plusDays(n.toLong()).toString()
    fun diff(a: String, b: String): Int {
        val x = parse(a) ?: return 0; val y = parse(b) ?: return 0
        return ChronoUnit.DAYS.between(x, y).toInt()
    }
    /** Days from start (inclusive) to end (exclusive) — the days a booking holds the console. */
    fun range(start: String, end: String): List<String> {
        val s = parse(start) ?: return emptyList(); val e = parse(end) ?: return emptyList()
        val out = mutableListOf<String>(); var d = s
        while (d.isBefore(e) && out.size < 400) { out += d.toString(); d = d.plusDays(1) }
        return out
    }
    private val short = DateTimeFormatter.ofPattern("EEE, d MMM", Locale("en", "IN"))
    private val long = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("en", "IN"))
    fun short(s: String): String = parse(s)?.format(short) ?: s
    fun long(s: String): String = parse(s)?.format(long) ?: s
    fun ts(ms: Long): String = if (ms <= 0) "" else java.text.SimpleDateFormat("d MMM, h:mm a", Locale("en", "IN")).format(java.util.Date(ms))
}

// ---------------------------------------------------------------------------
// Pricing — identical rules to the website's pricing.js
// ---------------------------------------------------------------------------
data class Price(val total: Int, val note: String)

fun calcPrice(tiers: Map<Int, Int>, days: Int, cap: Boolean): Price {
    val ks = tiers.filter { it.key > 0 && it.value > 0 }.keys.sorted()
    if (ks.isEmpty() || days < 1) return Price(0, "")
    tiers[days]?.takeIf { it > 0 }?.let { return Price(it, "$days-day package") }
    val base = ks.lastOrNull { it < days } ?: ks.first()
    val perDay = tiers[base]!!.toDouble() / base
    var total = Math.round(perDay * days).toInt()
    val next = ks.firstOrNull { it > days }
    if (cap && next != null && tiers[next]!! < total) return Price(tiers[next]!!, "Capped at the $next-day package price")
    return Price(total, "$days × ${inr(perDay)}/day ($base-day rate)")
}

// ---------------------------------------------------------------------------
// Booking
// ---------------------------------------------------------------------------
enum class Status(val key: String, val label: String) {
    PAYMENT("payment_submitted", "Verify payment"),
    CONFIRMED("confirmed", "Confirmed"),
    ACTIVE("active", "With customer"),
    RETURNED("returned", "Returned"),
    REJECTED("rejected", "Payment rejected"),
    CANCELLED("cancelled", "Cancelled");
    companion object { fun of(k: String) = entries.firstOrNull { it.key == k } ?: PAYMENT }
}

data class ReturnInfo(
    val date: String, val lateDays: Int, val lateFee: Int, val damages: List<Pair<String, Int>>,
    val extra: Int, val extraNote: String, val charges: Int, val notes: String, val collected: Boolean,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "date" to date, "lateDays" to lateDays, "lateFee" to lateFee,
        "damages" to damages.map { mapOf("item" to it.first, "amount" to it.second) },
        "extra" to extra, "extraNote" to extraNote, "charges" to charges, "notes" to notes, "collected" to collected,
    )
    companion object {
        fun from(m: Map<String, Any?>): ReturnInfo? {
            if (m.isEmpty()) return null
            return ReturnInfo(
                m["date"].str(), m["lateDays"].num().toInt(), m["lateFee"].num().toInt(),
                m["damages"].asList().map { it.asMap()["item"].str() to it.asMap()["amount"].num().toInt() },
                m["extra"].num().toInt(), m["extraNote"].str(), m["charges"].num().toInt(), m["notes"].str(), m["collected"].bool(),
            )
        }
    }
}

data class Booking(
    val id: String, val uid: String, val source: String,
    val customerName: String, val phone: String, val email: String,
    val bundleId: String, val bundleName: String,
    val start: String, val end: String, val days: Int,
    val baseAmount: Int, val couponCode: String, val discount: Int, val total: Int,
    val fields: Map<String, String>, val fieldLabels: Map<String, String>,
    val files: Map<String, String>, val paymentUpload: String, val utr: String,
    val status: Status, val createdAt: Long, val termsAcceptedAt: Long,
    val adminNote: String, val returnInfo: ReturnInfo?, val history: List<Map<String, Any?>>,
    /** "upi" (default), "cash" (already paid in cash) or "cash_pickup" (pays cash on pickup day). */
    val paymentMode: String = "upi", val cashDue: Boolean = false,
    /** Money given back to the customer (0 = no refund). */
    val refundAmount: Int = 0, val refundMode: String = "", val refundNote: String = "", val refundAt: Long = 0,
) {
    val isRefunded get() = refundAmount > 0
    /** Customer has actually paid something that could be refunded. */
    val canRefund get() = !isRefunded && !cashDue && total > 0 &&
        (status == Status.CONFIRMED || status == Status.ACTIVE || status == Status.RETURNED || status == Status.CANCELLED)
    val isLive get() = status == Status.CONFIRMED || status == Status.ACTIVE || status == Status.RETURNED
    /** Money actually received: cash-at-pickup bookings count only after the cash is marked received. */
    val revenue: Int get() = when {
        isLive -> (if (cashDue) 0 else total) + (if (returnInfo?.collected == true) returnInfo.charges else 0) - refundAmount
        status == Status.CANCELLED && isRefunded -> maxOf(0, total - refundAmount)   // kept part of a cancelled booking
        else -> 0
    }
    val cashPending: Int get() = if (cashDue && (status == Status.CONFIRMED || status == Status.ACTIVE)) total else 0
    val customerKey get() = uid.ifEmpty { "ph:$phone" }

    /** Overdue / due today / pickup flags, same as the website. */
    val overdueDays: Int get() {
        val t = D.today()
        return if ((status == Status.ACTIVE || status == Status.CONFIRMED) && t > end) D.diff(end, t) else 0
    }
    val isOverdue get() = overdueDays > 0
    val dueToday get() = status == Status.ACTIVE && D.today() == end
    val pickupToday get() = status == Status.CONFIRMED && D.today() == start
    val pickupMissed get() = status == Status.CONFIRMED && D.today() > start && !isOverdue

    companion object {
        fun from(m: Map<String, Any?>): Booking = Booking(
            id = m["id"].str(), uid = m["uid"].str(), source = m["source"].str(),
            customerName = m["customerName"].str(), phone = m["phone"].str(), email = m["email"].str(),
            bundleId = m["bundleId"].str(), bundleName = m["bundleName"].str(),
            start = m["start"].str(), end = m["end"].str(), days = m["days"].num().toInt(),
            baseAmount = m["baseAmount"].num().toInt(), couponCode = m["couponCode"].str(),
            discount = m["discount"].num().toInt(), total = m["total"].num().toInt(),
            fields = m["fields"].asMap().mapValues { it.value.str() },
            fieldLabels = m["fieldLabels"].asMap().mapValues { it.value.str() },
            files = m["files"].asMap().mapValues { it.value.str() },
            paymentUpload = m["paymentUpload"].str(), utr = m["utr"].str(),
            status = Status.of(m["status"].str()), createdAt = m["createdAt"].num().toLong(),
            termsAcceptedAt = m["termsAcceptedAt"].num().toLong(), adminNote = m["adminNote"].str(),
            returnInfo = ReturnInfo.from(m["returnInfo"].asMap()),
            history = m["history"].asList().map { it.asMap() },
            paymentMode = m["paymentMode"].str().ifEmpty { "upi" }, cashDue = m["cashDue"].bool(),
            refundAmount = m["refund"].asMap()["amount"].num().toInt(), refundMode = m["refund"].asMap()["mode"].str(),
            refundNote = m["refund"].asMap()["note"].str(), refundAt = m["refund"].asMap()["at"].num().toLong(),
        )
    }
}

// ---------------------------------------------------------------------------
// Settings (the website's settings/main document)
// ---------------------------------------------------------------------------
data class Game(val name: String, val image: String)

data class Bundle(
    val id: String, val name: String, val tagline: String, val badge: String,
    val highlight: Boolean, val active: Boolean, val image: String,
    val lateFeePerDay: Int, val tiers: Map<Int, Int>, val features: List<String>, val games: List<Game>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id, "name" to name, "tagline" to tagline, "badge" to badge, "highlight" to highlight,
        "active" to active, "image" to image, "lateFeePerDay" to lateFeePerDay,
        "tiers" to tiers.toSortedMap().mapKeys { it.key.toString() },
        "features" to features, "games" to games.map { mapOf("name" to it.name, "image" to it.image) },
    )
    companion object {
        fun from(m: Map<String, Any?>) = Bundle(
            m["id"].str(), m["name"].str(), m["tagline"].str(), m["badge"].str(), m["highlight"].bool(),
            m["active"].bool(true), m["image"].str(), m["lateFeePerDay"].num().toInt(),
            m["tiers"].asMap().mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v.num().toInt() } }.toMap(),
            m["features"].asList().map { it.str() },
            m["games"].asList().map { Game(it.asMap()["name"].str(), it.asMap()["image"].str()) },
        )
    }
}

data class FormField(
    val id: String, val label: String, val type: String, val required: Boolean, val enabled: Boolean,
    val locked: Boolean, val placeholder: String, val options: List<String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id, "label" to label, "type" to type, "required" to required, "enabled" to enabled,
        "locked" to locked, "placeholder" to placeholder, "options" to options,
    )
    companion object {
        fun from(m: Map<String, Any?>) = FormField(
            m["id"].str(), m["label"].str(), m["type"].str().ifEmpty { "text" }, m["required"].bool(),
            m["enabled"].bool(true), m["locked"].bool(), m["placeholder"].str(), m["options"].asList().map { it.str() },
        )
        val TYPES = listOf(
            "text" to "Short text", "textarea" to "Long text", "tel" to "Mobile number", "email" to "Email",
            "number" to "Number", "date" to "Date", "select" to "Dropdown", "checkbox" to "Tick box", "file" to "Photo upload",
        )
    }
}

data class Faq(val q: String, val a: String)
data class Damage(val item: String, val price: String)

data class Settings(
    val raw: Map<String, Any?>,
    val businessName: String, val tagline: String, val whatsapp: String,
    val pickupAddress: String, val pickupMapLink: String, val upiId: String, val upiName: String,
    val qrImage: String, val heroImage: String, val maxDays: Int, val capAtNextTier: Boolean,
    val bundles: List<Bundle>, val formFields: List<FormField>, val terms: List<String>,
    val faqs: List<Faq>, val damageCharges: List<Damage>,
) {
    fun bundle(id: String): Bundle? = bundles.firstOrNull { it.id == id }

    /** Keeps any keys this app doesn't know about, so the website never loses data. */
    fun toMap(): Map<String, Any?> = raw.toMutableMap().apply {
        put("businessName", businessName); put("tagline", tagline); put("whatsapp", whatsapp)
        put("pickupAddress", pickupAddress); put("pickupMapLink", pickupMapLink); put("upiId", upiId)
        put("upiName", upiName); put("qrImage", qrImage); put("heroImage", heroImage); put("maxDays", maxDays)
        put("capAtNextTier", capAtNextTier); put("bundles", bundles.map { it.toMap() })
        put("formFields", formFields.map { it.toMap() }); put("terms", terms)
        put("faqs", faqs.map { mapOf("q" to it.q, "a" to it.a) })
        put("damageCharges", damageCharges.map { mapOf("item" to it.item, "price" to it.price) })
    }

    companion object {
        fun from(m: Map<String, Any?>?): Settings {
            val d = m ?: emptyMap()
            val def = Defaults.settings
            fun s(k: String, dv: String) = d[k]?.str() ?: dv
            return Settings(
                raw = d,
                businessName = s("businessName", def.businessName), tagline = s("tagline", def.tagline),
                whatsapp = s("whatsapp", ""), pickupAddress = s("pickupAddress", def.pickupAddress),
                pickupMapLink = s("pickupMapLink", ""), upiId = s("upiId", ""), upiName = s("upiName", def.upiName),
                qrImage = s("qrImage", ""), heroImage = s("heroImage", ""),
                maxDays = (d["maxDays"]?.num()?.toInt() ?: def.maxDays).coerceAtLeast(1),
                capAtNextTier = d["capAtNextTier"]?.bool(true) ?: true,
                bundles = d["bundles"]?.asList()?.map { Bundle.from(it.asMap()) } ?: def.bundles,
                formFields = d["formFields"]?.asList()?.map { FormField.from(it.asMap()) } ?: def.formFields,
                terms = d["terms"]?.asList()?.map { it.str() } ?: def.terms,
                faqs = d["faqs"]?.asList()?.map { Faq(it.asMap()["q"].str(), it.asMap()["a"].str()) } ?: def.faqs,
                damageCharges = d["damageCharges"]?.asList()?.map { Damage(it.asMap()["item"].str(), it.asMap()["price"].str()) } ?: def.damageCharges,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Coupons & customers
// ---------------------------------------------------------------------------
data class Coupon(
    val code: String, val type: String, val value: Int, val maxDiscount: Int, val minAmount: Int,
    val minDays: Int, val validFrom: String, val validTo: String, val usageLimit: Int, val perUserLimit: Int,
    val bundles: List<String>, val active: Boolean, val usedCount: Int, val createdAt: Long,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "code" to code, "type" to type, "value" to value, "maxDiscount" to maxDiscount, "minAmount" to minAmount,
        "minDays" to minDays, "validFrom" to validFrom, "validTo" to validTo, "usageLimit" to usageLimit,
        "perUserLimit" to perUserLimit, "bundles" to bundles, "active" to active, "usedCount" to usedCount,
        "createdAt" to createdAt,
    )
    val summary: String get() = (if (type == "percent") "$value% off" + (if (maxDiscount > 0) " (max ${inr(maxDiscount)})" else "") else "${inr(value)} off") +
        (if (minAmount > 0) " · min ${inr(minAmount)}" else "") + (if (minDays > 0) " · $minDays+ days" else "")
    companion object {
        fun from(m: Map<String, Any?>) = Coupon(
            m["code"].str(), m["type"].str().ifEmpty { "percent" }, m["value"].num().toInt(), m["maxDiscount"].num().toInt(),
            m["minAmount"].num().toInt(), m["minDays"].num().toInt(), m["validFrom"].str(), m["validTo"].str(),
            m["usageLimit"].num().toInt(), m["perUserLimit"].num().toInt(), m["bundles"].asList().map { it.str() },
            m["active"].bool(), m["usedCount"].num().toInt(), m["createdAt"].num().toLong(),
        )
    }
}

data class Customer(
    val key: String, val name: String, val phone: String, val email: String,
    val fields: Map<String, String>, val files: Map<String, String>, val bookings: List<Booking>,
) {
    val live get() = bookings.filter { it.isLive }
    val count get() = live.size
    val days get() = live.sumOf { it.days }
    val spent get() = live.sumOf { it.revenue }
    val last get() = bookings.maxOfOrNull { it.createdAt } ?: 0L
    val hasOverdue get() = bookings.any { it.isOverdue }
}

/** Dates the owner closed for bookings (stored in settings/blocks). From and To are both blocked. */
data class Block(val id: String, val from: String, val to: String, val reason: String) {
    val days: List<String> get() = D.range(from, D.add(to, 1))
    fun toMap(): Map<String, Any?> = mapOf("id" to id, "from" to from, "to" to to, "reason" to reason)
    companion object {
        fun from(m: Map<String, Any?>) = Block(m["id"].str(), m["from"].str(), m["to"].str(), m["reason"].str())
    }
}
