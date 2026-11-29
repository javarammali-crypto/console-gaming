package com.consolegaming.admin.data

/** Starting settings — same as the website's config.js. Used only until settings are saved once. */
object Defaults {
    val settings = Settings(
        raw = emptyMap(),
        businessName = "Console Gaming",
        tagline = "Rent a PS5. Play at home.",
        whatsapp = "",
        pickupAddress = "Set your pickup address in Admin → Settings",
        pickupMapLink = "", upiId = "", upiName = "Console Gaming", qrImage = "", heroImage = "",
        maxDays = 10, capAtNextTier = true,
        bundles = listOf(
            Bundle(
                "deluxe", "PS5 + PS Plus Deluxe", "1 controller · 100+ games from the PS Plus Deluxe catalogue", "",
                false, true, "", 600, mapOf(1 to 600, 3 to 1600, 7 to 3000, 10 to 4500),
                listOf("PS5 console", "1 DualSense controller", "100+ PS Plus Deluxe games", "HDMI + power cable"), emptyList(),
            ),
            Bundle(
                "gta6", "PS5 + GTA VI", "1 controller · GTA VI + every PS Plus Deluxe game", "GTA VI INCLUDED",
                true, true, "", 1000, mapOf(1 to 1000, 3 to 2600, 7 to 5000, 10 to 6500),
                listOf("PS5 console", "1 DualSense controller", "Grand Theft Auto VI", "100+ PS Plus Deluxe games", "HDMI + power cable"),
                listOf(Game("Grand Theft Auto VI", "")),
            ),
        ),
        formFields = listOf(
            FormField("fullName", "Full name (as on Aadhaar)", "text", true, true, true, "", emptyList()),
            FormField("phone", "Mobile number", "tel", true, true, true, "10-digit mobile", emptyList()),
            FormField("altPhone", "Alternate mobile (family / friend)", "tel", false, true, false, "", emptyList()),
            FormField("address", "Full address", "textarea", true, true, false, "House no, street, area, city, pincode", emptyList()),
            FormField("pickupTime", "Preferred pickup time", "select", true, true, false, "", listOf("10 AM – 12 PM", "12 PM – 4 PM", "4 PM – 8 PM")),
            FormField("aadhaarFront", "Aadhaar card – front photo", "file", true, true, false, "", emptyList()),
            FormField("aadhaarBack", "Aadhaar card – back photo", "file", true, true, false, "", emptyList()),
        ),
        terms = listOf(
            "Booking is confirmed only after we verify your payment.",
            "Bring your original Aadhaar card at pickup. It must match the photo you uploaded.",
            "Late return: every extra day (or part of a day) is charged at the bundle's per-day late fee (₹600/day for Deluxe, ₹1,000/day for GTA VI).",
            "Damage: any damage to the console, controller, cables or accessories is charged as per the damage price list below. Loss is charged at full replacement cost.",
            "Do not sign out of, or change, the PlayStation account and its password. Do not buy anything on the PlayStation Store. Any charges will be recovered from you.",
            "No sub-renting, opening, modifying or jailbreaking the console.",
            "Keep the console indoors, ventilated, and away from water, heat and pets.",
            "Rent is non-refundable once the console is picked up. Cancellation 24 hours before pickup gets a full refund.",
            "We may refuse handover if the ID doesn't match or the details are found to be false.",
        ),
        faqs = listOf(
            Faq("How do I book?", "Pick a bundle and your dates, sign in, add your details and pay by UPI. Upload the payment screenshot and you're done. We confirm after checking the payment."),
            Faq("What do I need at pickup?", "Your original Aadhaar card. It must match the photo you uploaded while booking."),
            Faq("What's included?", "The PS5 console, 1 DualSense controller, HDMI and power cables, and 100+ games from the PS Plus Deluxe catalogue. The GTA VI bundle also includes Grand Theft Auto VI."),
            Faq("What if I return it late?", "Every extra day is charged at the bundle's per-day late fee. Message us on WhatsApp if you want to extend before the return date."),
            Faq("What if something gets damaged?", "Damage is charged as per the damage price list in the terms. Please handle the console and controller with care."),
            Faq("Can I cancel?", "Cancel at least 24 hours before pickup for a full refund. Rent isn't refundable once the console is picked up."),
        ),
        damageCharges = listOf(
            Damage("Controller lost / broken", "6000"),
            Damage("Controller stick drift / button damage", "2000"),
            Damage("HDMI or power cable", "800"),
            Damage("Console body scratches / cracks", "Actual repair cost"),
            Damage("Console lost / not repairable", "Full replacement cost"),
        ),
    )
}
