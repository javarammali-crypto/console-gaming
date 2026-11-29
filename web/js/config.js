// ============================================================
//  CONSOLE GAMING — configuration
//  1) Paste your Firebase web config below (Firebase console →
//     Project settings → Your apps → Web app → SDK config).
//  2) While apiKey still says PASTE..., the site runs in DEMO MODE
//     (data is saved only in this browser) so you can try it out.
// ============================================================
export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyAQIyJ3slOmC4LcvKURSXdSBYWYHdum5AA",
  authDomain: "console-gaming-bf98a.firebaseapp.com",
  projectId: "console-gaming-bf98a",
  storageBucket: "console-gaming-bf98a.firebasestorage.app",
  messagingSenderId: "558886117602",
  appId: "1:558886117602:web:825d4d5bec6a0af2affebb"
};

export const DEMO_MODE = !FIREBASE_CONFIG.apiKey || FIREBASE_CONFIG.apiKey.startsWith("PASTE");

// "Mobile number + password" accounts are stored as <number>@this-domain.
// Never change this after you go live, or existing customers can't log in.
export const PHONE_EMAIL_DOMAIN = "phone.consolegaming.app";

// Everything below is only the STARTING setup. You can change all of it
// later from the admin app (Settings tab) without touching code.
export const DEFAULT_SETTINGS = {
  businessName: "Console Gaming",
  tagline: "Rent a PS5. Play at home.",
  whatsapp: "",            // e.g. 919876543210 (country code, no +)
  pickupAddress: "Set your pickup address in Admin → Settings",
  pickupMapLink: "",
  upiId: "",               // e.g. yourname@okhdfcbank
  upiName: "Console Gaming",
  qrImage: "",             // upload from Admin → Settings
  heroImage: "",
  maxDays: 10,
  capAtNextTier: true,
  bundles: [
    {
      id: "deluxe",
      name: "PS5 + PS Plus Deluxe",
      tagline: "1 controller · 100+ games from the PS Plus Deluxe catalogue",
      badge: "",
      highlight: false,
      active: true,
      image: "",
      lateFeePerDay: 600,
      tiers: { 1: 600, 3: 1600, 7: 3000, 10: 4500 },
      features: ["PS5 console", "1 DualSense controller", "100+ PS Plus Deluxe games", "HDMI + power cable"],
      games: []
    },
    {
      id: "gta6",
      name: "PS5 + GTA VI",
      tagline: "1 controller · GTA VI + every PS Plus Deluxe game",
      badge: "GTA VI INCLUDED",
      highlight: true,
      active: true,
      image: "",
      lateFeePerDay: 1000,
      tiers: { 1: 1000, 3: 2600, 7: 5000, 10: 6500 },
      features: ["PS5 console", "1 DualSense controller", "Grand Theft Auto VI", "100+ PS Plus Deluxe games", "HDMI + power cable"],
      games: [{ name: "Grand Theft Auto VI", image: "" }]
    }
  ],
  formFields: [
    { id: "fullName", label: "Full name (as on Aadhaar)", type: "text", required: true, enabled: true, locked: true, placeholder: "" },
    { id: "phone", label: "Mobile number", type: "tel", required: true, enabled: true, locked: true, placeholder: "10-digit mobile" },
    { id: "altPhone", label: "Alternate mobile (family / friend)", type: "tel", required: false, enabled: true, placeholder: "" },
    { id: "address", label: "Full address", type: "textarea", required: true, enabled: true, placeholder: "House no, street, area, city, pincode" },
    { id: "pickupTime", label: "Preferred pickup time", type: "select", required: true, enabled: true, options: ["10 AM – 12 PM", "12 PM – 4 PM", "4 PM – 8 PM"] },
    { id: "aadhaarFront", label: "Aadhaar card – front photo", type: "file", required: true, enabled: true },
    { id: "aadhaarBack", label: "Aadhaar card – back photo", type: "file", required: true, enabled: true }
  ],
  terms: [
    "Booking is confirmed only after we verify your payment.",
    "Bring your original Aadhaar card at pickup. It must match the photo you uploaded.",
    "Late return: every extra day (or part of a day) is charged at the bundle's per-day late fee (₹600/day for Deluxe, ₹1,000/day for GTA VI).",
    "Damage: any damage to the console, controller, cables or accessories is charged as per the damage price list below. Loss is charged at full replacement cost.",
    "Do not sign out of, or change, the PlayStation account and its password. Do not buy anything on the PlayStation Store. Any charges will be recovered from you.",
    "No sub-renting, opening, modifying or jailbreaking the console.",
    "Keep the console indoors, ventilated, and away from water, heat and pets.",
    "Rent is non-refundable once the console is picked up. Cancellation 24 hours before pickup gets a full refund.",
    "We may refuse handover if the ID doesn't match or the details are found to be false."
  ],
  faqs: [
    { q: "How do I book?", a: "Pick a bundle and your dates, sign in, add your details and pay by UPI. Upload the payment screenshot and you're done. We confirm after checking the payment." },
    { q: "What do I need at pickup?", a: "Your original Aadhaar card. It must match the photo you uploaded while booking." },
    { q: "What's included?", a: "The PS5 console, 1 DualSense controller, HDMI and power cables, and 100+ games from the PS Plus Deluxe catalogue. The GTA VI bundle also includes Grand Theft Auto VI." },
    { q: "What if I return it late?", a: "Every extra day is charged at the bundle's per-day late fee. Message us on WhatsApp if you want to extend before the return date." },
    { q: "What if something gets damaged?", a: "Damage is charged as per the damage price list in the terms. Please handle the console and controller with care." },
    { q: "Can I cancel?", a: "Cancel at least 24 hours before pickup for a full refund. Rent isn't refundable once the console is picked up." }
  ],
  damageCharges: [
    { item: "Controller lost / broken", price: "6000" },
    { item: "Controller stick drift / button damage", price: "2000" },
    { item: "HDMI or power cable", price: "800" },
    { item: "Console body scratches / cracks", price: "Actual repair cost" },
    { item: "Console lost / not repairable", price: "Full replacement cost" }
  ]
};
