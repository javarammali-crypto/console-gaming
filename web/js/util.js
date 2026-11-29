// Shared helpers for the customer site and the admin app
export const $ = (s, el = document) => el.querySelector(s);
export const $$ = (s, el = document) => [...el.querySelectorAll(s)];

export function esc(s) {
  return String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}
export const inr = n => "₹" + Math.round(Number(n) || 0).toLocaleString("en-IN");

// ---- Dates (always local "YYYY-MM-DD" strings) ----
const pad = n => String(n).padStart(2, "0");
export const ymd = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
export const parseYmd = s => { const [y, m, d] = s.split("-").map(Number); return new Date(y, m - 1, d); };
export const today = () => ymd(new Date());
export function addDays(s, n) { const d = parseYmd(s); d.setDate(d.getDate() + n); return ymd(d); }
export const diffDays = (a, b) => Math.round((parseYmd(b) - parseYmd(a)) / 86400000);
export function rangeDays(start, end) { const out = []; for (let d = start; d < end; d = addDays(d, 1)) out.push(d); return out; }
export const fmtDate = s => s ? parseYmd(s).toLocaleDateString("en-IN", { weekday: "short", day: "numeric", month: "short" }) : "";
export const fmtDateLong = s => s ? parseYmd(s).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" }) : "";
export function fmtTs(ts) {
  if (!ts) return "";
  const d = new Date(ts);
  return d.toLocaleString("en-IN", { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
}

export function genCode() {
  const a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let s = "CG";
  for (let i = 0; i < 6; i++) s += a[Math.floor(Math.random() * a.length)];
  return s;
}

export const normPhone = p => String(p || "").replace(/\D/g, "").replace(/^91(?=\d{10}$)/, "").replace(/^0(?=\d{10}$)/, "");
export const validPhone = p => /^[6-9]\d{9}$/.test(normPhone(p));

// Shrink a photo so it stays small (fits the free database plan)
export function compressImage(file, maxDim = 1400, quality = 0.72) {
  return new Promise((resolve, reject) => {
    if (!file || !file.type.startsWith("image/")) return reject(new Error("Please choose an image file"));
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      let { width: w, height: h } = img;
      let dim = maxDim, q = quality, out = "";
      const canvas = document.createElement("canvas");
      const ctx = canvas.getContext("2d");
      for (let i = 0; i < 6; i++) {
        const s = Math.min(1, dim / Math.max(w, h));
        canvas.width = Math.round(w * s); canvas.height = Math.round(h * s);
        ctx.fillStyle = "#fff"; ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        out = canvas.toDataURL("image/jpeg", q);
        if (out.length < 700000) break;
        dim *= 0.8; q = Math.max(0.5, q - 0.06);
      }
      URL.revokeObjectURL(url);
      resolve(out);
    };
    img.onerror = () => { URL.revokeObjectURL(url); reject(new Error("Couldn't read that image")); };
    img.src = url;
  });
}

// ---- UI bits ----
export function toast(msg, type = "") {
  let wrap = $("#toasts");
  if (!wrap) { wrap = document.createElement("div"); wrap.id = "toasts"; document.body.appendChild(wrap); }
  const t = document.createElement("div");
  t.className = "toast " + type;
  t.textContent = msg;
  wrap.appendChild(t);
  setTimeout(() => t.classList.add("out"), 3200);
  setTimeout(() => t.remove(), 3700);
}

export function openSheet(html, { onClose } = {}) {
  $$(".sheet-overlay").forEach(o => o.remove());
  const ov = document.createElement("div");
  ov.className = "sheet-overlay";
  ov.innerHTML = `<div class="sheet" role="dialog"><div class="sheet-grip"></div><button class="sheet-x" aria-label="Close">${ic("x")}</button><div class="sheet-body">${html}</div></div>`;
  document.body.appendChild(ov);
  document.body.classList.add("noscroll");
  requestAnimationFrame(() => ov.classList.add("open"));
  const close = () => { closeSheet(); onClose && onClose(); };
  ov.addEventListener("click", e => { if (e.target === ov) close(); });
  $(".sheet-x", ov).onclick = close;
  return $(".sheet-body", ov);
}
export function closeSheet() {
  $$(".sheet-overlay").forEach(o => { o.classList.remove("open"); o.classList.add("closing"); setTimeout(() => o.remove(), 220); });
  document.body.classList.remove("noscroll");
}

export function viewImage(src) {
  const body = openSheet(`<img src="${esc(src)}" class="full-img" alt="">`);
  return body;
}

export function waLink(phone, text) {
  const p = String(phone || "").replace(/\D/g, "");
  const num = p.length === 10 ? "91" + p : p;
  return `https://wa.me/${num}?text=${encodeURIComponent(text || "")}`;
}

export function isInAppBrowser() {
  const ua = navigator.userAgent || "";
  return /FBAN|FBAV|Instagram|WhatsApp|Line\/|Snapchat|; wv\)/i.test(ua);
}

export function busy(btn, on, label) {
  if (!btn) return;
  if (on) { btn.dataset.label = btn.innerHTML; btn.disabled = true; btn.innerHTML = `<span class="spin"></span>${label || "Please wait…"}`; }
  else { btn.disabled = false; if (btn.dataset.label) btn.innerHTML = btn.dataset.label; }
}

export const STATUS = {
  payment_submitted: { label: "Payment under review", admin: "Verify payment", cls: "amber" },
  confirmed: { label: "Confirmed", admin: "Confirmed · upcoming", cls: "blue" },
  active: { label: "With you", admin: "With customer", cls: "purple" },
  returned: { label: "Completed", admin: "Returned", cls: "green" },
  rejected: { label: "Payment not received", admin: "Payment rejected", cls: "red" },
  cancelled: { label: "Cancelled", admin: "Cancelled", cls: "grey" }
};

// Booking states worth highlighting
export function bookingFlags(b) {
  const t = today();
  const f = { overdue: false, lateDays: 0, dueToday: false, pickupToday: false, pickupMissed: false };
  if (b.status === "active") {
    if (t > b.end) { f.overdue = true; f.lateDays = diffDays(b.end, t); }
    else if (t === b.end) f.dueToday = true;
  }
  if (b.status === "confirmed") {
    if (t === b.start) f.pickupToday = true;
    else if (t > b.start) f.pickupMissed = true;
    if (t > b.end) { f.overdue = true; f.lateDays = diffDays(b.end, t); }
  }
  return f;
}

// In-app yes/no dialog (works everywhere, unlike window.confirm)
export function ask(msg, yes = "Yes", danger = true) {
  return new Promise(res => {
    const b = openSheet(`<h2>${esc(msg)}</h2><button class="btn ${danger ? "red" : ""} mt16" id="ask-y">${esc(yes)}</button><button class="btn ghost mt8" id="ask-n">Cancel</button>`, { onClose: () => res(false) });
    $("#ask-y", b).onclick = () => { closeSheet(); res(true); };
    $("#ask-n", b).onclick = () => { closeSheet(); res(false); };
  });
}

// ---- Icons (simple line icons, inherit text colour) ----
const P = {
  gamepad: '<path d="M6 12h4M8 10v4M15 13h.01M18 11h.01"/><path d="M17.3 5H6.7a4 4 0 0 0-4 3.6l-.7 6.3A2.6 2.6 0 0 0 6.5 17l1.8-2h7.4l1.8 2a2.6 2.6 0 0 0 4.5-2.1l-.7-6.3A4 4 0 0 0 17.3 5z"/>',
  calendar: '<rect x="3" y="4.5" width="18" height="16" rx="2.5"/><path d="M8 2.5v4M16 2.5v4M3 10h18"/>',
  pin: '<path d="M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21z"/><circle cx="12" cy="9.5" r="2.5"/>',
  spark: '<path d="M12 3v4M12 17v4M3 12h4M17 12h4M6.3 6.3l2.5 2.5M15.2 15.2l2.5 2.5M6.3 17.7l2.5-2.5M15.2 8.8l2.5-2.5"/>',
  star: '<path d="m12 3 2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
  check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
  x: '<path d="M6 6l12 12M18 6 6 18"/>',
  camera: '<path d="M4 8h3l2-3h6l2 3h3a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z"/><circle cx="12" cy="13.5" r="3.5"/>',
  receipt: '<path d="M6 3h12v18l-3-2-3 2-3-2-3 2z"/><path d="M9 8h6M9 12h6M9 16h3"/>',
  phone: '<path d="M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z"/>',
  chat: '<path d="M21 11.5a8.5 8.5 0 0 1-12.6 7.4L3 20.5l1.6-5A8.5 8.5 0 1 1 21 11.5z"/>',
  box: '<path d="M21 8 12 3 3 8v8l9 5 9-5z"/><path d="m3 8 9 5 9-5M12 13v8"/>',
  undo: '<path d="M9 14 4 9l5-5"/><path d="M4 9h11a5 5 0 0 1 0 10h-4"/>',
  bell: '<path d="M6 16V11a6 6 0 0 1 12 0v5l2 2H4z"/><path d="M10 21h4"/>',
  arrowR: '<path d="M5 12h14M13 6l6 6-6 6"/>',
  arrowL: '<path d="M19 12H5M11 6l-6 6 6 6"/>',
  ext: '<path d="M14 4h6v6M20 4l-9 9"/><path d="M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/><path d="m13.5 6.5 4 4"/>',
  up: '<path d="m6 15 6-6 6 6"/>',
  down: '<path d="m6 9 6 6 6-6"/>',
  trash: '<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>',
  shield: '<path d="M12 3 4 6v6c0 4.5 3.4 8 8 9 4.6-1 8-4.5 8-9V6z"/><path d="m9 12 2 2 4-4"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  tag: '<path d="M3 12V4h8l10 10-8 8z"/><circle cx="7.5" cy="8.5" r="1.5"/>',
  upload: '<path d="M12 16V4M7 9l5-5 5 5"/><path d="M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3"/>',
  copy: '<rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3"/>',
  alert: '<path d="M12 3 2 20h20z"/><path d="M12 10v4M12 17h.01"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  card: '<rect x="3" y="5" width="18" height="14" rx="2.5"/><path d="M3 10h18M7 15h3"/>',
  id: '<rect x="3" y="5" width="18" height="14" rx="2.5"/><circle cx="9" cy="11" r="2"/><path d="M6 16a3 3 0 0 1 6 0M14 10h4M14 14h4"/>',
  whatsapp: '<path fill="currentColor" stroke="none" d="M12.04 2a9.9 9.9 0 0 0-8.5 14.96L2 22l5.2-1.5A9.9 9.9 0 1 0 12.04 2zm0 18.1a8.2 8.2 0 0 1-4.2-1.15l-.3-.18-3.08.89.9-3-.2-.31a8.2 8.2 0 1 1 6.88 3.75zm4.5-6.14c-.25-.12-1.46-.72-1.69-.8-.22-.08-.39-.12-.55.13-.16.24-.63.8-.78.96-.14.17-.29.19-.53.06a6.7 6.7 0 0 1-3.34-2.92c-.25-.43.25-.4.72-1.33.08-.16.04-.3-.02-.42-.06-.12-.55-1.33-.76-1.82-.2-.48-.4-.41-.55-.42h-.47a.9.9 0 0 0-.65.3 2.74 2.74 0 0 0-.86 2.04 4.76 4.76 0 0 0 1 2.53 10.9 10.9 0 0 0 4.18 3.69c1.55.67 2.16.73 2.94.61.47-.07 1.46-.6 1.66-1.17.21-.58.21-1.07.15-1.17-.06-.1-.22-.17-.47-.29z"/>',
  logout: '<path d="M15 4h4a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-4M10 17l5-5-5-5M15 12H3"/>'
};
export const ic = (n, cls = "") => `<svg class="ic ${cls}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${P[n] || ""}</svg>`;

// ---- Light-weight motion helpers ----
const reduce = () => window.matchMedia && matchMedia("(prefers-reduced-motion: reduce)").matches;
// Play the page-enter animation on a freshly rendered page
export function enter(root) {
  const w = root && root.querySelector(":scope > .wrap");
  if (!w) return;
  [...w.children].forEach((c, i) => c.style.setProperty("--i", Math.min(i, 8)));
  w.classList.add("anim");
  reveal(root);
}
// Fade cards in as they scroll into view
let io;
export function reveal(root = document) {
  const els = root.querySelectorAll(".reveal:not(.in)");
  if (!els.length) return;
  if (!("IntersectionObserver" in window) || reduce()) { els.forEach(e => e.classList.add("in")); return; }
  io = io || new IntersectionObserver(es => es.forEach(e => { if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); } }), { rootMargin: "0px 0px -8% 0px" });
  els.forEach(e => io.observe(e));
}
// Count a number up/down inside an element (prices, totals)
export function tween(el, from, to, fmt = inr, ms = 420) {
  if (!el) return;
  if (reduce() || from === to || from == null) { el.textContent = fmt(to); return; }
  const t0 = performance.now();
  const step = t => { const k = Math.min(1, (t - t0) / ms); const e = 1 - Math.pow(1 - k, 3); el.textContent = fmt(from + (to - from) * e); if (k < 1) requestAnimationFrame(step); };
  requestAnimationFrame(step);
}
