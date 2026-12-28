import { getStore, hydrateImages, resolveImg } from "./store.js";
import { calcPrice, priceNote, tierList } from "./pricing.js";
import {
  $, $$, esc, inr, today, addDays, diffDays, rangeDays, fmtDate, fmtDateLong, fmtTs, parseYmd, ymd, genCode,
  compressImage, toast, openSheet, closeSheet, waLink, busy, normPhone, validPhone, STATUS, bookingFlags, viewImage, ask, ic, enter, tween
} from "./util.js";

const A = { store: null, settings: null, user: null, bookings: [], users: [], coupons: [], tab: "home", filter: "action", q: "", seen: null, calMonth: null, edit: null, dirty: false };
const view = $("#view");
const ICONS = {
  home: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/></svg>`,
  bookings: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="17" rx="2"/><path d="M16 2v4M8 2v4M3 10h18M8 14h3M8 17h6"/></svg>`,
  customers: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="9" cy="8" r="4"/><path d="M2 21a7 7 0 0 1 14 0M16 3.5a4 4 0 0 1 0 9M22 21a7 7 0 0 0-4-6.3"/></svg>`,
  coupons: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 8a2 2 0 0 0 2-2h14a2 2 0 0 0 2 2v2a2 2 0 0 0 0 4v2a2 2 0 0 0-2 2H5a2 2 0 0 0-2-2v-2a2 2 0 0 0 0-4z"/><path d="M9 9h.01M15 15h.01M15 9l-6 6"/></svg>`,
  settings: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/></svg>`
};
const TABS = [["home", "Home"], ["bookings", "Bookings"], ["customers", "Customers"], ["coupons", "Coupons"], ["settings", "Settings"]];
const bundleById = id => A.settings.bundles.find(b => b.id === id) || { name: id, tiers: {}, lateFeePerDay: 0 };
const LIVE = ["confirmed", "active", "returned"];
const revenueOf = b => LIVE.includes(b.status) ? (b.total || 0) + (b.returnInfo?.collected ? (b.returnInfo.charges || 0) : 0) : 0;

if ("serviceWorker" in navigator) navigator.serviceWorker.register("sw.js").catch(() => { });

// ================= boot / auth =================
(async function init() {
  A.store = await getStore();
  if (A.store.demo) $("#demo-ribbon").innerHTML = `<div class="demo-ribbon">DEMO MODE · data is saved only on this device · <a href="index.html" style="color:#fff;text-decoration:underline">open customer site</a></div>`;
  A.store.onAuth(async u => {
    A.user = u;
    if (!u) return loginScreen();
    view.innerHTML = `<div class="wrap"><div class="skeleton" style="height:260px;margin-top:20px"></div></div>`;
    if (!(await A.store.isAdmin(u.uid))) return notAdmin(u);
    A.settings = await A.store.getSettings();
    A.store.watchBookings(list => {
      const fresh = A.seen && list.filter(b => !A.seen.has(b.id) && b.status === "payment_submitted");
      A.seen = new Set(list.map(b => b.id));
      A.bookings = list.sort((a, b) => b.createdAt - a.createdAt);
      if (fresh && fresh.length) newBookingAlert(fresh);
      if (!$(".sheet-overlay") && !(A.tab === "settings" && A.dirty)) render();
      else tabbar();
    });
    loadSide();
  });
})();

async function loadSide() {
  [A.users, A.coupons] = await Promise.all([A.store.listUsers().catch(() => []), A.store.listCoupons().catch(() => [])]);
  if (["customers", "coupons"].includes(A.tab) && !$(".sheet-overlay")) render();
}

function loginScreen() {
  $("#tabbar").classList.add("hidden"); $("#hdr-right").innerHTML = "";
  view.innerHTML = `<div class="login-wrap">
    <h2 style="font-size:24px;font-weight:850">Admin sign in</h2>
    <p class="muted small mt8">Only accounts added as admin can open this app.</p>
    ${A.store.demo ? `<div class="notice blue mt12">Demo mode: tap any button to sign in.</div>` : ""}
    <button class="gbtn mt16" id="g">Continue with Google</button>
    <div class="or">or mobile + password</div>
    <div class="field"><label>Mobile number</label><input class="input" id="ph" type="tel" inputmode="numeric"></div>
    <div class="field"><label>Password</label><input class="input" id="pw" type="password"></div>
    <button class="btn mt16" id="s">Sign in</button></div>`;
  $("#g").onclick = async e => { busy(e.currentTarget, true); try { await A.store.signInGoogle(); } catch (err) { toast(err.message, "err"); busy($("#g"), false); } };
  $("#s").onclick = async e => {
    busy(e.currentTarget, true);
    try { A.store.demo ? await A.store.signInGoogle() : await A.store.signInPhone($("#ph").value, $("#pw").value); }
    catch (err) { toast(err.message, "err"); busy($("#s"), false); }
  };
}

function notAdmin(u) {
  view.innerHTML = `<div class="login-wrap">
    <h2 style="font-size:22px;font-weight:850">Not an admin yet</h2>
    <p class="muted small mt8">You're signed in as <b>${esc(u.email || u.phone)}</b>, but this account isn't an admin.</p>
    <div class="card mt16"><p class="small">To make it an admin, open Firebase console → Firestore → create collection <b>admins</b> → add a document with this ID:</p>
    <div class="row mt12"><code class="grow" style="background:var(--bg2);padding:10px;border-radius:8px;font-size:13px;word-break:break-all">${esc(u.uid)}</code><button class="btn sm ghost" id="cp">Copy</button></div>
    <p class="tiny dim mt8">Add any field, e.g. name = "Owner". Then reload this page.</p></div>
    <button class="btn ghost mt16" id="out">Sign out</button></div>`;
  $("#cp").onclick = () => { navigator.clipboard?.writeText(u.uid); toast("Copied", "ok"); };
  $("#out").onclick = () => A.store.signOut();
}

function newBookingAlert(list) {
  const b = list[0];
  toast(`New booking: ${b.customerName} · ${inr(b.total)}`, "ok");
  try { navigator.vibrate && navigator.vibrate([200, 100, 200]); } catch { }
  try {
    const ctx = new (window.AudioContext || window.webkitAudioContext)();
    [0, .18].forEach(t => { const o = ctx.createOscillator(), g = ctx.createGain(); o.frequency.value = 880; o.connect(g); g.connect(ctx.destination); g.gain.setValueAtTime(.15, ctx.currentTime + t); g.gain.exponentialRampToValueAtTime(.001, ctx.currentTime + t + .15); o.start(ctx.currentTime + t); o.stop(ctx.currentTime + t + .16); });
  } catch { }
  try { if (window.Notification && Notification.permission === "granted") navigator.serviceWorker?.ready.then(r => r.showNotification("New booking · " + inr(b.total), { body: `${b.customerName} · ${b.bundleName} · ${fmtDate(b.start)}`, icon: "img/icon-192.png" })); } catch { }
}

// ================= layout =================
function counts() {
  const c = { verify: 0, overdue: 0, pickupToday: 0, dueToday: 0, upcoming: 0, active: 0 };
  A.bookings.forEach(b => {
    const f = bookingFlags(b);
    if (b.status === "payment_submitted") c.verify++;
    if (f.overdue) c.overdue++;
    if (f.pickupToday || f.pickupMissed) c.pickupToday++;
    if (f.dueToday) c.dueToday++;
    if (b.status === "confirmed") c.upcoming++;
    if (b.status === "active") c.active++;
  });
  return c;
}
function tabbar() {
  const tb = $("#tabbar"); tb.classList.remove("hidden");
  const c = counts(); const n = c.verify + c.overdue;
  $(".wrap", tb).innerHTML = TABS.map(([k, l]) => `<button data-t="${k}" class="${A.tab === k ? "on" : ""}">${ICONS[k]}${l}${k === "bookings" && n ? `<span class="dot">${n}</span>` : ""}</button>`).join("");
  $$("[data-t]", tb).forEach(b => b.onclick = async () => {
    if (A.tab === "settings" && A.dirty && !(await ask("Leave without saving your settings?", "Leave"))) return;
    A.tab = b.dataset.t; A.dirty = false; A.edit = null; window.scrollTo(0, 0); render();
  });
  $("#hdr-right").innerHTML = `<a class="pill-btn" href="index.html" target="_blank">View site ${ic("ext")}</a>`;
}
let enteredTab = null;
function render() {
  tabbar();
  ({ home: pageHome, bookings: pageBookings, customers: pageCustomers, coupons: pageCoupons, settings: pageSettings })[A.tab]();
  if (enteredTab !== A.tab) { enteredTab = A.tab; enter(view); }
}

// ================= HOME =================
function pageHome() {
  const c = counts(), t = today();
  const live = A.bookings.filter(b => LIVE.includes(b.status));
  const rev = live.reduce((s, b) => s + revenueOf(b), 0);
  const mon = t.slice(0, 7);
  const revM = live.filter(b => b.start.slice(0, 7) === mon).reduce((s, b) => s + revenueOf(b), 0);
  const days = live.reduce((s, b) => s + (b.days || 0), 0);
  const custs = new Set(A.bookings.map(b => b.uid || b.phone)).size;
  const next = A.bookings.filter(b => ["confirmed", "active", "payment_submitted"].includes(b.status) && (b.start >= t || b.end >= t))
    .map(b => ({ b, date: b.status === "active" ? b.end : b.start, kind: b.status === "active" ? "Return" : "Pickup" }))
    .filter(x => x.date <= addDays(t, 14)).sort((a, b) => a.date.localeCompare(b.date)).slice(0, 8);
  const alert = (n, cls, icon, txt, f) => n ? `<button class="alert ${cls}" data-go="${f}"><i>${ic(icon)}</i>${txt}<b>${n}${ic("arrowR")}</b></button>` : "";
  view.innerHTML = `<div class="wrap">
    <div class="page-head"><h2>Dashboard</h2><p class="sub">${new Date().toLocaleDateString("en-IN", { weekday: "long", day: "numeric", month: "long" })}</p></div>
    ${alert(c.overdue, "red", "clock", "Overdue returns", "overdue")}
    ${alert(c.verify, "amber", "receipt", "Payments to verify", "verify")}
    ${alert(c.pickupToday, "blue", "box", "Pickups today / pending", "upcoming")}
    ${alert(c.dueToday, "purple", "undo", "Returns due today", "active")}
    ${!c.overdue && !c.verify && !c.pickupToday && !c.dueToday ? `<div class="notice green mt12">${ic("check")} All clear. Nothing needs your attention right now.</div>` : ""}
    <div class="kpis mt16">
      <div class="kpi hero-kpi"><small>Total revenue</small><b data-count="${rev}" data-money="1">${inr(rev)}</b><span>${inr(revM)} this month · confirmed bookings + extra charges</span></div>
      <div class="kpi"><small>${ic("calendar")}Bookings</small><b data-count="${live.length}">${live.length}</b><span>${A.bookings.length - live.length} pending or cancelled</span></div>
      <div class="kpi"><small>${ic("clock")}Days rented</small><b data-count="${days}">${days}</b><span>avg ${live.length ? (days / live.length).toFixed(1) : 0} days per booking</span></div>
      <div class="kpi"><small>${ic("gamepad")}With customer</small><b>${c.active}</b><span>${c.upcoming} upcoming</span></div>
      <div class="kpi"><small>${ic("user")}Customers</small><b data-count="${custs}">${custs}</b><span>avg ${inr(live.length ? rev / live.length : 0)} per booking</span></div>
    </div>
    <div class="card mt16 adm-cal"><div id="cal"></div></div>
    <div class="section"><h2 style="font-size:18px">Next 14 days</h2>
      ${next.length ? next.map(x => `<a class="bk" href="javascript:void 0" data-id="${x.b.id}"><div class="row between"><span class="t">${x.kind} · ${fmtDate(x.date)}</span><span class="st ${STATUS[x.b.status].cls}">${STATUS[x.b.status].admin}</span></div><div class="m">${esc(x.b.customerName)} · ${esc(x.b.bundleName)} · ${x.b.days}d</div></a>`).join("") : `<div class="list-empty">${ic("calendar")}No pickups or returns in the next 14 days.</div>`}
    </div>
    <div class="acts mt16">
      <button class="btn ghost" id="offline">${ic("plus")} Offline booking</button>
      <button class="btn ghost" id="csv">${ic("upload")} Export CSV</button>
      ${window.Notification && Notification.permission !== "granted" ? `<button class="btn soft full" id="notif">${ic("bell")} Turn on booking alerts</button>` : ""}
    </div>
    <div style="height:30px"></div></div>`;
  $$("[data-go]").forEach(b => b.onclick = () => { A.filter = b.dataset.go; A.tab = "bookings"; render(); });
  $$(".bk[data-id]").forEach(a => a.onclick = () => bookingSheet(a.dataset.id));
  $("#offline").onclick = offlineSheet;
  $("#csv").onclick = exportCsv;
  $("#notif") && ($("#notif").onclick = async () => { const p = await Notification.requestPermission(); toast(p === "granted" ? "Alerts on (while the app is open)" : "Alerts blocked in browser settings", p === "granted" ? "ok" : "err"); pageHome(); });
  adminCalendar();
  if (!A.homeAnimated) { A.homeAnimated = true; $$("[data-count]").forEach(el => tween(el, 0, Number(el.dataset.count), el.dataset.money ? inr : n => Math.round(n).toLocaleString("en-IN"), 700)); }
}

function adminCalendar() {
  if (!A.calMonth) { A.calMonth = new Date(); A.calMonth.setDate(1); }
  const m = A.calMonth, y = m.getFullYear(), mo = m.getMonth();
  const map = {};
  A.bookings.filter(b => ["payment_submitted", "confirmed", "active", "returned"].includes(b.status)).forEach(b => {
    const end = b.status === "active" && bookingFlags(b).overdue ? addDays(today(), 1) : b.end;
    rangeDays(b.start, end).forEach(d => { map[d] = { b, over: d >= b.end }; });
  });
  let cells = ["S", "M", "T", "W", "T", "F", "S"].map(d => `<div class="cal-dow">${d}</div>`).join("");
  for (let i = 0; i < new Date(y, mo, 1).getDay(); i++) cells += "<div></div>";
  for (let i = 1; i <= new Date(y, mo + 1, 0).getDate(); i++) {
    const d = ymd(new Date(y, mo, i)), x = map[d];
    cells += `<button class="cal-day ${d === today() ? "today" : ""} ${x ? (x.over ? "b-over" : "b-" + x.b.status) : ""}" ${x ? `data-id="${x.b.id}"` : ""}>${i}</button>`;
  }
  $("#cal").innerHTML = `<div class="cal-head"><button class="cal-nav" id="cp" aria-label="Previous month">${ic("arrowL")}</button><b>Availability · ${m.toLocaleDateString("en-IN", { month: "long", year: "numeric" })}</b><button class="cal-nav" id="cn" aria-label="Next month">${ic("arrowR")}</button></div>
    <div class="cal-grid">${cells}</div>
    <div class="legend"><span><i style="background:var(--amber-soft);border:1px solid #f1d9a8"></i>Verify</span><span><i style="background:var(--blue-soft);border:1px solid var(--blue-line)"></i>Confirmed</span><span><i style="background:var(--purple-soft);border:1px solid #d9ccf7"></i>With customer</span><span><i style="background:var(--red)"></i>Overdue</span></div>`;
  $("#cp").onclick = () => { m.setMonth(m.getMonth() - 1); adminCalendar(); };
  $("#cn").onclick = () => { m.setMonth(m.getMonth() + 1); adminCalendar(); };
  $$("#cal [data-id]").forEach(el => el.onclick = () => bookingSheet(el.dataset.id));
}

// ================= BOOKINGS =================
const FILTERS = [
  ["action", "Needs action", b => { const f = bookingFlags(b); return b.status === "payment_submitted" || f.overdue || f.pickupToday || f.pickupMissed || f.dueToday; }],
  ["verify", "Verify payment", b => b.status === "payment_submitted"],
  ["overdue", "Overdue", b => bookingFlags(b).overdue],
  ["upcoming", "Upcoming", b => b.status === "confirmed"],
  ["active", "With customer", b => b.status === "active"],
  ["returned", "Returned", b => b.status === "returned"],
  ["closed", "Cancelled / rejected", b => ["cancelled", "rejected"].includes(b.status)],
  ["all", "All", () => true]
];
function bookingCard(b) {
  const f = bookingFlags(b), s = STATUS[b.status] || {};
  return `<a class="bk ${f.overdue ? "overdue" : ""} ${b.status === "payment_submitted" ? "verify" : ""}" href="javascript:void 0" data-id="${b.id}">
    <div class="row between"><span class="t">${esc(b.customerName || "—")}</span><span class="st ${s.cls}">${s.admin}</span></div>
    <div class="m">${esc(b.bundleName)} · ${fmtDate(b.start)} – ${fmtDate(b.end)} · ${b.days}d · <b style="color:var(--ink)">${inr(b.total)}</b></div>
    <div>${f.overdue ? `<span class="flag red">OVERDUE ${f.lateDays} DAY${f.lateDays > 1 ? "S" : ""}</span>` : ""}${f.dueToday ? `<span class="flag amber">RETURN TODAY</span>` : ""}${f.pickupToday ? `<span class="flag blue">PICKUP TODAY</span>` : ""}${f.pickupMissed && !f.overdue ? `<span class="flag amber">PICKUP PENDING</span>` : ""}<span class="tiny dim">${b.id} · ${esc(b.phone || "")}${b.source === "manual" ? " · offline" : ""}</span></div></a>`;
}
function pageBookings() {
  const q = A.q.toLowerCase();
  const fdef = FILTERS.find(f => f[0] === A.filter) || FILTERS[0];
  const list = A.bookings.filter(fdef[2]).filter(b => !q || [b.customerName, b.phone, b.id, b.email].join(" ").toLowerCase().includes(q));
  if (A.filter === "upcoming") list.sort((a, b) => a.start.localeCompare(b.start));
  view.innerHTML = `<div class="wrap">
    <div class="page-head"><div class="row between"><h2>Bookings</h2><button class="btn sm" id="offline">${ic("plus")} Offline</button></div></div>
    <input class="input mt12" id="q" placeholder="Search name, mobile or booking ID" value="${esc(A.q)}">
    <div class="fchips mt12">${FILTERS.map(([k, l, fn]) => `<button data-f="${k}" class="${A.filter === k ? "on" : ""}">${l}<em>${A.bookings.filter(fn).length}</em></button>`).join("")}</div>
    <div id="list">${list.length ? list.map(bookingCard).join("") : `<div class="list-empty">${ic("calendar")}No bookings here.</div>`}</div>
    <div style="height:30px"></div></div>`;
  $("#q").oninput = e => { A.q = e.target.value; const pos = e.target.selectionStart; pageBookings(); const n = $("#q"); n.focus(); n.setSelectionRange(pos, pos); };
  $$("[data-f]").forEach(b => b.onclick = () => { A.filter = b.dataset.f; pageBookings(); });
  $$(".bk[data-id]").forEach(a => a.onclick = () => bookingSheet(a.dataset.id));
  $("#offline").onclick = offlineSheet;
}

async function setStatus(b, status, extra = {}, note = "") {
  const hist = [...(b.history || []), { at: Date.now(), status, by: "admin", note }];
  await A.store.updateBooking(b.id, { status, history: hist, ...extra });
}

function bookingSheet(id) {
  const b = A.bookings.find(x => x.id === id); if (!b) return;
  const bun = bundleById(b.bundleId), f = bookingFlags(b), s = STATUS[b.status] || {};
  const expected = calcPrice(bun.tiers, b.days, A.settings.capAtNextTier).total;
  const mismatch = b.source !== "manual" && expected && expected !== b.baseAmount;
  const labels = { ...Object.fromEntries(A.settings.formFields.map(x => [x.id, x.label])), ...(b.fieldLabels || {}) };
  const fieldRows = Object.entries(b.fields || {}).filter(([k, v]) => v && !["fullName", "phone"].includes(k)).map(([k, v]) => `<dt>${esc(labels[k] || k)}</dt><dd>${esc(v)}</dd>`).join("");
  const r = b.returnInfo;
  const firstName = (b.customerName || "").split(" ")[0];
  const confirmMsg = `Hi ${firstName}, your Console Gaming booking ${b.id} is CONFIRMED ✅\n${b.bundleName}\nPickup: ${fmtDateLong(b.start)}${b.fields?.pickupTime ? " (" + b.fields.pickupTime + ")" : ""}\nReturn by: ${fmtDateLong(b.end)}\nPickup address: ${A.settings.pickupAddress}\nPlease bring your original Aadhaar card.`;
  const remindMsg = f.overdue
    ? `Hi ${firstName}, your PS5 rental (${b.id}) was due back on ${fmtDateLong(b.end)}. It is now ${f.lateDays} day(s) late. Late fee is ${inr(bun.lateFeePerDay)}/day. Please return it today.`
    : `Hi ${firstName}, reminder: your PS5 rental (${b.id}) is due back on ${fmtDateLong(b.end)}. Thank you!`;

  const body = openSheet(`
    <h2>${esc(b.customerName || "—")}</h2>
    <div class="row wrap-row"><span class="st ${s.cls}">${s.admin}</span>${f.overdue ? `<span class="flag red" style="margin-top:0">OVERDUE ${f.lateDays}D · ${inr(f.lateDays * bun.lateFeePerDay)} late fee</span>` : ""}</div>
    <div class="acts">
      <a class="btn ghost sm" href="tel:+91${esc(b.phone)}">${ic("phone")} Call</a>
      <a class="btn ghost sm" target="_blank" rel="noopener" href="${waLink(b.phone, b.status === "active" ? remindMsg : b.status === "confirmed" ? confirmMsg : `Hi ${firstName}, about your Console Gaming booking ${b.id}`)}">${ic("chat")} WhatsApp${b.status === "active" ? " reminder" : ""}</a>
    </div>
    <div class="card mt12"><dl class="kv">
      <dt>Booking ID</dt><dd><b>${b.id}</b></dd>
      <dt>Bundle</dt><dd>${esc(b.bundleName)}</dd>
      <dt>Pickup</dt><dd>${fmtDateLong(b.start)}</dd>
      <dt>Return by</dt><dd>${fmtDateLong(b.end)}</dd>
      <dt>Days</dt><dd>${b.days}</dd>
      <dt>Rent</dt><dd>${inr(b.baseAmount)}</dd>
      ${b.discount ? `<dt>Coupon ${esc(b.couponCode)}</dt><dd style="color:var(--green)">− ${inr(b.discount)}</dd>` : ""}
      <dt><b>Paid</b></dt><dd><b>${inr(b.total)}</b></dd>
      ${b.utr ? `<dt>UTR</dt><dd>${esc(b.utr)}</dd>` : ""}
      <dt>Mobile</dt><dd>${esc(b.phone)}</dd>
      ${b.email ? `<dt>Email</dt><dd>${esc(b.email)}</dd>` : ""}
      ${fieldRows}
      <dt>Booked</dt><dd>${fmtTs(b.createdAt)} · ${b.source === "manual" ? "offline" : "website"}</dd>
      ${b.termsAccepted ? `<dt>Terms</dt><dd>Agreed ${fmtTs(b.termsAcceptedAt)}</dd>` : ""}
    </dl>
    ${mismatch ? `<div class="notice red mt12">Price check: current pricing gives ${inr(expected)} for ${b.days} days, but this booking shows ${inr(b.baseAmount)}. Check the payment carefully (or you may have changed prices since).</div>` : ""}
    </div>
    ${b.paymentUpload || Object.keys(b.files || {}).length ? `<div class="card"><h3>${ic("id")} Documents</h3><div class="thumbs" id="thumbs">
      ${b.paymentUpload ? `<button data-up="${b.paymentUpload}"><span>Payment</span></button>` : ""}
      ${Object.entries(b.files || {}).map(([k, v]) => `<button data-up="${v}"><span>${esc(labels[k] || k)}</span></button>`).join("")}
    </div></div>` : ""}
    ${r ? `<div class="card"><h3>${ic("undo")} Return</h3><dl class="kv">
      <dt>Returned on</dt><dd>${fmtDateLong(r.date)}</dd>
      <dt>Late days</dt><dd>${r.lateDays} (${inr(r.lateFee)})</dd>
      ${(r.damages || []).map(d => `<dt>${esc(d.item)}</dt><dd>${inr(d.amount)}</dd>`).join("")}
      ${r.extra ? `<dt>${esc(r.extraNote || "Other")}</dt><dd>${inr(r.extra)}</dd>` : ""}
      <dt><b>Extra charges</b></dt><dd><b>${inr(r.charges)}</b> ${r.collected ? "· collected" : "· <span style='color:var(--amber)'>not collected</span>"}</dd>
      ${r.notes ? `<dt>Notes</dt><dd>${esc(r.notes)}</dd>` : ""}
    </dl>${!r.collected && r.charges ? `<button class="btn sm green mt12" id="collected">Mark charges collected</button>` : ""}</div>` : ""}
    <div class="acts" id="acts"></div>
    <div class="field mt16"><label>Note to customer (shows in their booking)</label><div class="row"><input class="input grow" id="note" value="${esc(b.adminNote || "")}" placeholder="e.g. Pickup after 5 PM"><button class="btn sm ghost" id="saveNote">Save</button></div></div>
    <div class="hist mt16">${(b.history || []).map(h => `<div>${fmtTs(h.at)} · ${STATUS[h.status]?.admin || h.status}${h.note ? " · " + esc(h.note) : ""}</div>`).join("")}</div>
  `);

  // documents load lazily (can be large)
  $$("[data-up]", body).forEach(async btn => {
    const src = await A.store.getUpload(btn.dataset.up).catch(() => "");
    if (src) { btn.insertAdjacentHTML("afterbegin", `<img src="${src}" alt="">`); btn.onclick = () => { const sh = viewImage(src); sh.insertAdjacentHTML("beforeend", `<button class="btn ghost mt12" id="back">${ic("arrowL")} Back to booking</button>`); $("#back", sh).onclick = () => bookingSheet(id); }; }
  });

  const acts = $("#acts", body);
  const btn = (txt, cls, fn, full) => { const x = document.createElement("button"); x.className = `btn ${cls} ${full ? "full" : ""}`; x.innerHTML = txt; x.onclick = fn; acts.appendChild(x); };
  const done = msg => { closeSheet(); toast(msg, "ok"); render(); };
  if (b.status === "payment_submitted") {
    btn(ic("check") + " Confirm payment", "green", async e => { busy(e.currentTarget, true); await setStatus(b, "confirmed"); closeSheet(); toast("Confirmed", "ok"); bookingSheet(id); }, false);
    btn(ic("x") + " Reject", "ghost", () => reasonSheet(b, "rejected", "Reject payment"), false);
  }
  if (b.status === "confirmed") {
    btn(ic("box") + " Mark handed over", "", async e => { busy(e.currentTarget, true); await setStatus(b, "active", { handedOverAt: Date.now() }); done("Marked as with customer"); }, true);
    btn("Extend / change dates", "ghost", () => extendSheet(b));
    btn("Cancel booking", "ghost", () => reasonSheet(b, "cancelled", "Cancel booking"));
  }
  if (b.status === "active") {
    btn(ic("undo") + " Mark return done", "green", () => returnSheet(b), true);
    btn("Extend rental", "ghost", () => extendSheet(b), true);
  }
  if (["rejected", "cancelled"].includes(b.status)) {
    btn("Restore booking", "ghost", async e => {
      busy(e.currentTarget, true);
      try { await A.store.addLocks(b.id, rangeDays(b.start, b.end)); await setStatus(b, "payment_submitted", {}, "restored"); done("Restored"); }
      catch { busy(e.currentTarget, false); toast("Those dates are now booked by someone else", "err"); }
    }, true);
  }
  $("#saveNote", body).onclick = async () => { await A.store.updateBooking(b.id, { adminNote: $("#note", body).value.trim() }); toast("Note saved", "ok"); };
  $("#collected", body) && ($("#collected", body).onclick = async () => { await A.store.updateBooking(b.id, { returnInfo: { ...r, collected: true } }); done("Marked collected"); });
}

function reasonSheet(b, status, title) {
  const body = openSheet(`<h2>${title}</h2><p class="muted small">The dates will be freed up for other customers.</p>
    <div class="field mt12"><label>Reason (customer will see this)</label><input class="input" id="rs" placeholder="${status === "rejected" ? "Payment not received" : "Cancelled on request"}"></div>
    <button class="btn red mt16" id="ok">${title}</button><button class="btn ghost mt8" id="bk">Back</button>`);
  $("#bk", body).onclick = () => bookingSheet(b.id);
  $("#ok", body).onclick = async e => {
    busy(e.currentTarget, true);
    const reason = $("#rs", body).value.trim() || (status === "rejected" ? "Payment not received" : "Cancelled");
    await A.store.releaseLocks(b.id, rangeDays(b.start, addDays(b.end, 30)));
    await setStatus(b, status, { adminNote: reason }, reason);
    closeSheet(); toast("Done", "ok"); render();
  };
}

function returnSheet(b) {
  const bun = bundleById(b.bundleId);
  const dmg = A.settings.damageCharges;
  const body = openSheet(`<h2>Return · ${esc(b.customerName)}</h2><p class="muted small">Due ${fmtDateLong(b.end)}</p>
    <div class="field mt12"><label>Returned on</label><input class="input" type="date" id="rd" value="${today()}"></div>
    <div class="card mt12"><div class="line"><span>Late days</span><b id="ld">0</b></div>
      <div class="mini-row"><span class="small grow">Late fee per day</span><input class="input" style="width:120px" type="number" id="lf" value="${bun.lateFeePerDay || 0}"></div>
      <div class="line"><span>Late fee</span><b id="lt">₹0</b></div></div>
    <div class="card"><h3>Damage (tick if any)</h3>
      ${dmg.map((d, i) => `<div class="mini-row"><label class="check grow"><input type="checkbox" data-dm="${i}"><span class="small">${esc(d.item)}</span></label><input class="input" style="width:110px" type="number" data-da="${i}" value="${/^\d+$/.test(d.price) ? d.price : ""}" placeholder="₹"></div>`).join("")}
      <div class="mini-row"><input class="input grow" id="xn" placeholder="Other charge (what)"><input class="input" style="width:110px" type="number" id="xa" placeholder="₹"></div>
    </div>
    <div class="field"><label>Condition notes</label><textarea class="input" id="nt" placeholder="e.g. All OK, box and cables returned"></textarea></div>
    <div class="card"><div class="line total"><span>Extra to collect</span><span id="tot">₹0</span></div>
    <label class="check mt8"><input type="checkbox" id="col"><span>Customer has paid these charges</span></label></div>
    <button class="btn green mt16" id="ok">Mark return done</button><button class="btn ghost mt8" id="bk">Back</button>`);
  const calc = () => {
    const rd = $("#rd", body).value || today();
    const ld = Math.max(0, diffDays(b.end, rd));
    const lf = ld * (Number($("#lf", body).value) || 0);
    const damages = dmg.map((d, i) => ({ item: d.item, amount: Number($(`[data-da="${i}"]`, body).value) || 0, on: $(`[data-dm="${i}"]`, body).checked })).filter(x => x.on);
    const extra = Number($("#xa", body).value) || 0;
    const charges = lf + damages.reduce((s, x) => s + x.amount, 0) + extra;
    $("#ld", body).textContent = ld; $("#lt", body).textContent = inr(lf); $("#tot", body).textContent = inr(charges);
    return { date: rd, lateDays: ld, lateFee: lf, damages: damages.map(({ item, amount }) => ({ item, amount })), extra, extraNote: $("#xn", body).value.trim(), charges, notes: $("#nt", body).value.trim(), collected: $("#col", body).checked || charges === 0 };
  };
  body.addEventListener("input", calc); body.addEventListener("change", calc); calc();
  $("#bk", body).onclick = () => bookingSheet(b.id);
  $("#ok", body).onclick = async e => {
    busy(e.currentTarget, true);
    const info = calc();
    // free any remaining days if returned early
    await A.store.releaseLocks(b.id, rangeDays(info.date, addDays(b.end, 30)));
    await setStatus(b, "returned", { returnInfo: info, returnedAt: Date.now() }, info.charges ? `extra ${inr(info.charges)}` : "");
    closeSheet(); toast("Return recorded", "ok"); render();
  };
}

function extendSheet(b) {
  const bun = bundleById(b.bundleId), st = A.settings;
  const body = openSheet(`<h2>Change dates · ${esc(b.customerName)}</h2>
    <div class="field mt12"><label>Pickup date</label><input class="input" type="date" id="sd" value="${b.start}" ${b.status === "active" ? "disabled" : ""}></div>
    <div class="field"><label>Return date</label><input class="input" type="date" id="ed" value="${b.end}"></div>
    <div class="card mt12"><div class="line"><span>Days</span><b id="dd">${b.days}</b></div><div class="line"><span>New rent (pricing rules)</span><b id="np">—</b></div><div class="line"><span>Already paid</span><b>${inr(b.total)}</b></div><div class="line total"><span>Collect extra</span><span id="ex">—</span></div>
    <div class="mini-row"><span class="small grow">Rent to record (edit if you agreed a different price)</span><input class="input" style="width:120px" type="number" id="amt"></div></div>
    <button class="btn mt16" id="ok">Save new dates</button><button class="btn ghost mt8" id="bk">Back</button>`);
  let auto = 0;
  const calc = () => {
    const s = $("#sd", body).value, e = $("#ed", body).value; const n = s && e ? diffDays(s, e) : 0;
    $("#dd", body).textContent = n;
    auto = n > 0 ? calcPrice(bun.tiers, n, st.capAtNextTier).total : 0;
    $("#np", body).textContent = inr(auto);
    if (document.activeElement !== $("#amt", body)) $("#amt", body).value = auto;
    $("#ex", body).textContent = inr(Math.max(0, (Number($("#amt", body).value) || 0) - (b.discount || 0) - b.total));
  };
  body.addEventListener("input", calc); calc();
  $("#bk", body).onclick = () => bookingSheet(b.id);
  $("#ok", body).onclick = async e => {
    const s = $("#sd", body).value, en = $("#ed", body).value, n = diffDays(s, en);
    if (n < 1) return toast("Return must be after pickup", "err");
    busy(e.currentTarget, true);
    const oldDays = rangeDays(b.start, b.end), newDays = rangeDays(s, en);
    try {
      await A.store.addLocks(b.id, newDays.filter(d => !oldDays.includes(d)));
      await A.store.releaseLocks(b.id, oldDays.filter(d => !newDays.includes(d)));
      const base = Number($("#amt", body).value) || auto;
      await A.store.updateBooking(b.id, {
        start: s, end: en, days: n, baseAmount: base, total: Math.max(0, base - (b.discount || 0)),
        history: [...(b.history || []), { at: Date.now(), status: b.status, by: "admin", note: `dates changed ${fmtDate(b.start)}–${fmtDate(b.end)} → ${fmtDate(s)}–${fmtDate(en)}` }]
      });
      closeSheet(); toast("Dates updated", "ok"); render();
    } catch { busy($("#ok", body), false); toast("Some of those dates are booked by another customer", "err"); }
  };
}

function offlineSheet() {
  const st = A.settings;
  const body = openSheet(`<h2>Offline booking</h2><p class="muted small">For walk-in or phone bookings. Blocks the dates on the website too.</p>
    <div class="field mt12"><label>Customer name</label><input class="input" id="nm"></div>
    <div class="field"><label>Mobile</label><input class="input" id="ph" type="tel" inputmode="numeric"></div>
    <div class="field"><label>Bundle</label><select class="input" id="bu">${st.bundles.map(b => `<option value="${b.id}">${esc(b.name)}</option>`).join("")}</select></div>
    <div class="row"><div class="field grow"><label>Pickup</label><input class="input" type="date" id="sd" value="${today()}"></div><div class="field grow"><label>Return</label><input class="input" type="date" id="ed" value="${addDays(today(), 1)}"></div></div>
    <div class="field"><label>Amount received (₹)</label><input class="input" type="number" id="amt"></div>
    <div class="field"><label>Status</label><select class="input" id="ss"><option value="confirmed">Confirmed (not picked up yet)</option><option value="active">Already with customer</option></select></div>
    <div class="field"><label>Address / notes</label><textarea class="input" id="ad"></textarea></div>
    <button class="btn mt16" id="ok">Save booking</button>`);
  const calc = () => { const b = bundleById($("#bu", body).value); const n = diffDays($("#sd", body).value, $("#ed", body).value); if (n > 0 && document.activeElement !== $("#amt", body)) $("#amt", body).value = calcPrice(b.tiers, n, st.capAtNextTier).total; };
  body.addEventListener("input", calc); calc();
  $("#ok", body).onclick = async e => {
    const nm = $("#nm", body).value.trim(), ph = normPhone($("#ph", body).value), s = $("#sd", body).value, en = $("#ed", body).value, n = diffDays(s, en);
    if (!nm) return toast("Enter name", "err"); if (!validPhone(ph)) return toast("Enter valid mobile", "err"); if (n < 1) return toast("Return must be after pickup", "err");
    const bun = bundleById($("#bu", body).value), amt = Number($("#amt", body).value) || 0, now = Date.now(), status = $("#ss", body).value;
    busy(e.currentTarget, true);
    try {
      await A.store.adminCreateBooking({
        id: genCode(), uid: "", source: "manual", customerName: nm, phone: ph, email: "", bundleId: bun.id, bundleName: bun.name,
        start: s, end: en, days: n, baseAmount: amt, priceRule: "offline", couponCode: "", discount: 0, total: amt,
        fields: { address: $("#ad", body).value.trim() }, status, createdAt: now, updatedAt: now, history: [{ at: now, status, by: "admin", note: "offline booking" }]
      });
      closeSheet(); toast("Booking saved", "ok"); render();
    } catch { busy($("#ok", body), false); toast("Those dates are already booked", "err"); }
  };
}

function exportCsv() {
  const labels = Object.fromEntries(A.settings.formFields.map(x => [x.id, x.label]));
  const fieldIds = [...new Set(A.bookings.flatMap(b => Object.keys(b.fields || {})))];
  const head = ["Booking ID", "Status", "Name", "Mobile", "Email", "Bundle", "Pickup", "Return", "Days", "Rent", "Coupon", "Discount", "Paid", "UTR", "Late days", "Extra charges", "Source", "Created", ...fieldIds.map(k => labels[k] || k)];
  const rows = A.bookings.map(b => [b.id, STATUS[b.status]?.admin, b.customerName, b.phone, b.email, b.bundleName, b.start, b.end, b.days, b.baseAmount, b.couponCode, b.discount, b.total, b.utr, b.returnInfo?.lateDays ?? "", b.returnInfo?.charges ?? "", b.source, new Date(b.createdAt).toISOString(), ...fieldIds.map(k => b.fields?.[k] ?? "")]);
  const csv = [head, ...rows].map(r => r.map(v => `"${String(v ?? "").replace(/"/g, '""')}"`).join(",")).join("\n");
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob(["﻿" + csv], { type: "text/csv" }));
  a.download = `console-gaming-bookings-${today()}.csv`; a.click();
}

// ================= CUSTOMERS =================
function customers() {
  const map = {};
  A.users.forEach(u => { map[u.uid] = { key: u.uid, name: u.name, phone: u.phone, email: u.email, profile: u, bookings: [] }; });
  A.bookings.forEach(b => {
    const k = b.uid || "ph:" + b.phone;
    map[k] = map[k] || { key: k, name: b.customerName, phone: b.phone, email: b.email, profile: null, bookings: [] };
    map[k].bookings.push(b);
    if (!map[k].name) map[k].name = b.customerName;
  });
  return Object.values(map).map(c => {
    const live = c.bookings.filter(b => LIVE.includes(b.status));
    return { ...c, count: live.length, days: live.reduce((s, b) => s + b.days, 0), spent: live.reduce((s, b) => s + revenueOf(b), 0), last: Math.max(0, ...c.bookings.map(b => b.createdAt)), overdue: c.bookings.some(b => bookingFlags(b).overdue) };
  }).sort((a, b) => b.last - a.last);
}
function pageCustomers() {
  const q = A.q.toLowerCase();
  const list = customers().filter(c => !q || [c.name, c.phone, c.email].join(" ").toLowerCase().includes(q));
  view.innerHTML = `<div class="wrap">
    <div class="page-head"><h2>Customers</h2><p class="sub">${list.length} customers</p></div>
    <input class="input mt12" id="q" placeholder="Search name or mobile" value="${esc(A.q)}">
    ${list.map(c => `<a class="bk ${c.overdue ? "overdue" : ""}" href="javascript:void 0" data-k="${esc(c.key)}">
      <div class="row between"><span class="t">${esc(c.name || "—")}</span><b>${inr(c.spent)}</b></div>
      <div class="m">${esc(c.phone || c.email || "")} · ${c.count} booking${c.count === 1 ? "" : "s"} · ${c.days} days</div>
      ${c.overdue ? `<span class="flag red">HAS OVERDUE RENTAL</span>` : ""}</a>`).join("") || `<div class="list-empty">${ic("user")}No customers yet.</div>`}
    <div style="height:30px"></div></div>`;
  $("#q").oninput = e => { A.q = e.target.value; const p = e.target.selectionStart; pageCustomers(); const n = $("#q"); n.focus(); n.setSelectionRange(p, p); };
  $$("[data-k]").forEach(a => a.onclick = () => customerSheet(customers().find(c => c.key === a.dataset.k)));
}
function customerSheet(c) {
  const fields = c.profile?.fields || c.bookings[0]?.fields || {};
  const labels = Object.fromEntries(A.settings.formFields.map(x => [x.id, x.label]));
  const body = openSheet(`<h2>${esc(c.name || "—")}</h2><p class="muted small">${esc(c.phone || "")} ${c.email ? "· " + esc(c.email) : ""}</p>
    <div class="acts">${c.phone ? `<a class="btn ghost sm" href="tel:+91${esc(c.phone)}">${ic("phone")} Call</a><a class="btn ghost sm" target="_blank" rel="noopener" href="${waLink(c.phone, "Hi " + (c.name || "").split(" ")[0] + ", ")}">${ic("chat")} WhatsApp</a>` : ""}</div>
    <div class="stats mt12"><div class="stat"><small>Bookings</small><b>${c.count}</b></div><div class="stat"><small>Days</small><b>${c.days}</b></div><div class="stat"><small>Spent</small><b>${inr(c.spent)}</b></div></div>
    <div class="card mt12"><dl class="kv">${Object.entries(fields).filter(([, v]) => v).map(([k, v]) => `<dt>${esc(labels[k] || k)}</dt><dd>${esc(v)}</dd>`).join("") || "<dt>No details yet</dt><dd></dd>"}</dl></div>
    ${c.profile?.files ? `<div class="card"><h3>Saved ID photos</h3><div class="thumbs">${Object.entries(c.profile.files).map(([k, v]) => `<button data-up="${v}"><span>${esc(labels[k] || k)}</span></button>`).join("")}</div></div>` : ""}
    <h3 class="mt16" style="font-size:15px">Bookings</h3>${c.bookings.sort((a, b) => b.createdAt - a.createdAt).map(bookingCard).join("")}`);
  $$("[data-up]", body).forEach(async btn => { const src = await A.store.getUpload(btn.dataset.up).catch(() => ""); if (src) { btn.insertAdjacentHTML("afterbegin", `<img src="${src}">`); btn.onclick = () => viewImage(src); } });
  $$(".bk[data-id]", body).forEach(a => a.onclick = () => bookingSheet(a.dataset.id));
}

// ================= COUPONS =================
function pageCoupons() {
  const used = code => A.bookings.filter(b => b.couponCode === code && LIVE.includes(b.status));
  view.innerHTML = `<div class="wrap">
    <div class="page-head"><div class="row between"><h2>Coupons</h2><button class="btn sm" id="new">${ic("plus")} New coupon</button></div><p class="sub">Customers enter these on the payment step.</p></div>
    ${A.coupons.sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)).map(c => {
      const u = used(c.code), expired = c.validTo && c.validTo < today();
      return `<div class="bk"><div class="row between"><span class="t" style="letter-spacing:.06em">${esc(c.code)}</span>
        <label class="switch"><input type="checkbox" data-tog="${esc(c.code)}" ${c.active ? "checked" : ""}><span></span></label></div>
        <div class="m">${c.type === "percent" ? `${c.value}% off${c.maxDiscount ? ` (max ${inr(c.maxDiscount)})` : ""}` : `${inr(c.value)} off`}${c.minAmount ? ` · min ${inr(c.minAmount)}` : ""}${c.minDays ? ` · ${c.minDays}+ days` : ""}${c.bundles?.length ? ` · ${c.bundles.map(x => bundleById(x).name).join(", ")}` : ""}</div>
        <div class="m">Used ${c.usedCount || 0}${c.usageLimit ? "/" + c.usageLimit : ""} · ${inr(u.reduce((s, b) => s + (b.discount || 0), 0))} given${c.validTo ? ` · ${expired ? "<span style='color:var(--red)'>expired</span>" : "till " + fmtDate(c.validTo)}` : ""}</div>
        <div class="row mt8"><button class="link-btn small" data-ed="${esc(c.code)}">Edit</button><button class="link-btn small" data-sh="${esc(c.code)}">Copy share text</button><button class="link-btn small" style="color:var(--red);margin-left:auto" data-del="${esc(c.code)}">Delete</button></div></div>`;
    }).join("") || `<div class="list-empty">${ic("tag")}No coupons yet. Create one to share with customers.</div>`}
    <div style="height:30px"></div></div>`;
  $("#new").onclick = () => couponSheet();
  $$("[data-ed]").forEach(b => b.onclick = () => couponSheet(A.coupons.find(c => c.code === b.dataset.ed)));
  $$("[data-tog]").forEach(t => t.onchange = async () => { const c = A.coupons.find(x => x.code === t.dataset.tog); c.active = t.checked; await A.store.saveCoupon(c); toast(c.active ? "Coupon on" : "Coupon off", "ok"); });
  $$("[data-del]").forEach(b => b.onclick = async () => { if (!(await ask("Delete coupon " + b.dataset.del + "?", "Delete"))) return; await A.store.deleteCoupon(b.dataset.del); A.coupons = A.coupons.filter(c => c.code !== b.dataset.del); pageCoupons(); });
  $$("[data-sh]").forEach(b => b.onclick = () => { const c = A.coupons.find(x => x.code === b.dataset.sh); const t = `Use code ${c.code} to get ${c.type === "percent" ? c.value + "%" : inr(c.value)} off your PS5 rental at ${A.settings.businessName}! Book: ${location.origin}${location.pathname.replace(/admin\.html$/, "")}`; navigator.clipboard?.writeText(t); toast("Share text copied", "ok"); });
}
function couponSheet(c) {
  const isNew = !c;
  c = c || { code: "", type: "percent", value: 10, maxDiscount: 0, minAmount: 0, minDays: 0, validFrom: "", validTo: "", usageLimit: 0, perUserLimit: 1, bundles: [], active: true, usedCount: 0 };
  const body = openSheet(`<h2>${isNew ? "New coupon" : "Edit " + esc(c.code)}</h2>
    <div class="field mt12"><label>Code</label><input class="input" id="cd" value="${esc(c.code)}" ${isNew ? "" : "disabled"} placeholder="e.g. GTA200" style="text-transform:uppercase"></div>
    <div class="row"><div class="field grow"><label>Type</label><select class="input" id="ty"><option value="percent" ${c.type === "percent" ? "selected" : ""}>% off</option><option value="flat" ${c.type === "flat" ? "selected" : ""}>₹ off</option></select></div>
    <div class="field grow"><label>Value</label><input class="input" type="number" id="vl" value="${c.value}"></div></div>
    <div class="row"><div class="field grow"><label>Max discount ₹ (for %)</label><input class="input" type="number" id="mx" value="${c.maxDiscount || ""}" placeholder="no limit"></div>
    <div class="field grow"><label>Min booking ₹</label><input class="input" type="number" id="mn" value="${c.minAmount || ""}" placeholder="none"></div></div>
    <div class="row"><div class="field grow"><label>Min days</label><input class="input" type="number" id="md" value="${c.minDays || ""}" placeholder="any"></div>
    <div class="field grow"><label>Uses per customer</label><input class="input" type="number" id="pu" value="${c.perUserLimit || ""}" placeholder="unlimited"></div></div>
    <div class="row"><div class="field grow"><label>Valid from</label><input class="input" type="date" id="vf" value="${c.validFrom || ""}"></div>
    <div class="field grow"><label>Valid till</label><input class="input" type="date" id="vt" value="${c.validTo || ""}"></div></div>
    <div class="field"><label>Total uses allowed</label><input class="input" type="number" id="ul" value="${c.usageLimit || ""}" placeholder="unlimited"></div>
    <div class="field"><label>Works on</label>${A.settings.bundles.map(b => `<label class="check mt8"><input type="checkbox" data-bu="${b.id}" ${!c.bundles?.length || c.bundles.includes(b.id) ? "checked" : ""}><span>${esc(b.name)}</span></label>`).join("")}</div>
    <label class="check mt16"><input type="checkbox" id="ac" ${c.active ? "checked" : ""}><span>Active</span></label>
    <button class="btn mt16" id="ok">Save coupon</button>`);
  $("#ok", body).onclick = async e => {
    const code = $("#cd", body).value.trim().toUpperCase().replace(/\s+/g, "");
    if (!/^[A-Z0-9_-]{3,20}$/.test(code)) return toast("Code: 3–20 letters/numbers", "err");
    if (isNew && A.coupons.some(x => x.code === code)) return toast("That code already exists", "err");
    const n = id => Number($(id, body).value) || 0;
    const bundles = $$("[data-bu]", body).filter(x => x.checked).map(x => x.dataset.bu);
    if (!bundles.length) return toast("Pick at least one bundle", "err");
    const out = { ...c, code, type: $("#ty", body).value, value: n("#vl"), maxDiscount: n("#mx"), minAmount: n("#mn"), minDays: n("#md"), perUserLimit: n("#pu"), usageLimit: n("#ul"), validFrom: $("#vf", body).value, validTo: $("#vt", body).value, bundles: bundles.length === A.settings.bundles.length ? [] : bundles, active: $("#ac", body).checked, createdAt: c.createdAt || Date.now() };
    if (out.value <= 0) return toast("Enter a discount value", "err");
    if (out.type === "percent" && out.value > 100) return toast("Max 100%", "err");
    busy(e.currentTarget, true);
    await A.store.saveCoupon(out);
    A.coupons = [...A.coupons.filter(x => x.code !== code), out];
    closeSheet(); toast("Coupon saved", "ok"); pageCoupons();
  };
}

// ================= SETTINGS =================
function pageSettings() {
  if (!A.edit) A.edit = JSON.parse(JSON.stringify(A.settings));
  const s = A.edit;
  const imgPick = (key, ref, fallback, label) => `<div class="img-pick"><div class="pv">${ref ? `<img data-ref="${esc(ref)}" alt="">` : fallback ? `<img src="${fallback}" alt="">` : ""}</div>
    <div><label class="btn sm ghost">${label}<input type="file" accept="image/*" data-img="${key}"></label>${ref ? ` <button class="link-btn small" data-imgx="${key}">Remove</button>` : ""}</div></div>`;
  view.innerHTML = `<div class="wrap">
    <div class="page-head"><h2>Settings</h2><p class="sub">Changes go live on the website when you tap Save.</p></div>

    <details class="acc" open><summary>Business & payment</summary><div class="in">
      <div class="field"><label>Business name</label><input class="input" data-k="businessName" value="${esc(s.businessName)}"></div>
      <div class="field"><label>Headline on website</label><input class="input" data-k="tagline" value="${esc(s.tagline)}"></div>
      <div class="field"><label>Your WhatsApp number (with 91)</label><input class="input" data-k="whatsapp" inputmode="numeric" value="${esc(s.whatsapp)}" placeholder="919876543210"></div>
      <div class="field"><label>Pickup address</label><textarea class="input" data-k="pickupAddress">${esc(s.pickupAddress)}</textarea></div>
      <div class="field"><label>Google Maps link (optional)</label><input class="input" data-k="pickupMapLink" value="${esc(s.pickupMapLink)}"></div>
      <div class="field"><label>UPI ID</label><input class="input" data-k="upiId" value="${esc(s.upiId)}" placeholder="name@okhdfcbank"></div>
      <div class="field"><label>UPI name</label><input class="input" data-k="upiName" value="${esc(s.upiName)}"></div>
      <div class="field"><label>Payment QR code</label>${imgPick("qrImage", s.qrImage, "", "Upload QR")}</div>
      <div class="field"><label>Website banner image</label>${imgPick("heroImage", s.heroImage, "img/hero.svg", "Upload photo")}</div>
    </div></details>

    <details class="acc"><summary>Bundles & pricing</summary><div class="in">
      <div class="field"><label>Max days per booking</label><input class="input" type="number" data-k="maxDays" value="${s.maxDays}"></div>
      <label class="check mt12"><input type="checkbox" data-k="capAtNextTier" ${s.capAtNextTier ? "checked" : ""}><span>Never charge more than the next package (e.g. 6 days ≤ 7-day price)</span></label>
      ${s.bundles.map((b, bi) => `<div class="subcard">
        <div class="row between"><b>${esc(b.name)}</b><label class="switch"><input type="checkbox" data-bk="${bi}.active" ${b.active !== false ? "checked" : ""}><span></span></label></div>
        <div class="field"><label>Name</label><input class="input" data-bk="${bi}.name" value="${esc(b.name)}"></div>
        <div class="field"><label>Short description</label><input class="input" data-bk="${bi}.tagline" value="${esc(b.tagline)}"></div>
        <div class="field"><label>Badge (optional)</label><input class="input" data-bk="${bi}.badge" value="${esc(b.badge)}"></div>
        <label class="check mt12"><input type="checkbox" data-bk="${bi}.highlight" ${b.highlight ? "checked" : ""}><span>Highlight this bundle (neon style)</span></label>
        <div class="field"><label>Bundle photo</label>${imgPick("b" + bi, b.image, b.id === "gta6" ? "img/bundle-gta.svg" : "img/bundle-deluxe.svg", "Upload photo")}</div>
        <div class="field"><label>Package prices</label>
          ${tierList(b.tiers).map(k => `<div class="mini-row"><input class="input" style="width:80px" type="number" value="${k}" data-td="${bi}.${k}"><span class="small muted">days</span><input class="input grow" type="number" value="${b.tiers[k]}" data-tp="${bi}.${k}"><button class="icon-btn" data-tx="${bi}.${k}" aria-label="Remove">${ic("x")}</button></div>`).join("")}
          <button class="link-btn small mt8" data-tadd="${bi}">${ic("plus")} Add package</button>
          <div class="tiny dim mt8">${[2, 5, 6, 9].map(d => `${d}d = ${inr(calcPrice(b.tiers, d, s.capAtNextTier).total)}`).join(" · ")}</div>
        </div>
        <div class="field"><label>Late fee per day (₹)</label><input class="input" type="number" data-bk="${bi}.lateFeePerDay" value="${b.lateFeePerDay}"></div>
        <div class="field"><label>What's included (one per line)</label><textarea class="input" data-bfeat="${bi}">${esc((b.features || []).join("\n"))}</textarea></div>
        <div class="field"><label>Featured games</label>
          ${(b.games || []).map((g, gi) => `<div class="mini-row"><div class="pv" style="width:42px;height:42px;border-radius:8px;overflow:hidden;background:var(--card2);flex:none">${g.image ? `<img data-ref="${esc(g.image)}" style="width:100%;height:100%;object-fit:cover">` : ""}</div><input class="input grow" value="${esc(g.name)}" data-gn="${bi}.${gi}"><label class="icon-btn" style="position:relative;overflow:hidden">${ic("camera")}<input type="file" accept="image/*" data-gimg="${bi}.${gi}" style="position:absolute;inset:0;opacity:0"></label><button class="icon-btn" data-gx="${bi}.${gi}" aria-label="Remove">${ic("x")}</button></div>`).join("")}
          <button class="link-btn small mt8" data-gadd="${bi}">${ic("plus")} Add game</button>
        </div>
      </div>`).join("")}
    </div></details>

    <details class="acc"><summary>Booking form fields</summary><div class="in">
      <p class="small muted">These are the details customers fill before paying. Add, edit, reorder or remove fields.</p>
      ${s.formFields.map((f, i) => `<div class="ff"><div class="grow"><b>${esc(f.label)}${f.required ? " *" : ""}</b><span>${f.type}${f.enabled === false ? " · hidden" : ""}${f.locked ? " · always on" : ""}</span></div>
        <button class="icon-btn" data-fu="${i}" aria-label="Move up" ${i === 0 ? "disabled" : ""}>${ic("up")}</button><button class="icon-btn" data-fd="${i}" aria-label="Move down" ${i === s.formFields.length - 1 ? "disabled" : ""}>${ic("down")}</button><button class="icon-btn" data-fe="${i}" aria-label="Edit">${ic("edit")}</button></div>`).join("")}
      <button class="btn sm ghost mt12" id="fadd">${ic("plus")} Add field</button>
    </div></details>

    <details class="acc"><summary>Terms & conditions</summary><div class="in">
      <p class="small muted">One rule per line. Customers must agree before payment.</p>
      <textarea class="input mt8" style="min-height:260px" id="terms">${esc(s.terms.join("\n"))}</textarea>
    </div></details>

    <details class="acc"><summary>Damage price list</summary><div class="in">
      ${s.damageCharges.map((d, i) => `<div class="mini-row"><input class="input grow" value="${esc(d.item)}" data-di="${i}"><input class="input" style="width:110px" value="${esc(d.price)}" data-dp="${i}" placeholder="₹ or text"><button class="icon-btn" data-dx="${i}" aria-label="Remove">${ic("x")}</button></div>`).join("")}
      <button class="link-btn small mt8" id="dadd">${ic("plus")} Add item</button>
      <p class="tiny dim mt8">Use a number (e.g. 2000) or text (e.g. Actual repair cost).</p>
    </div></details>

    <details class="acc"><summary>App & account</summary><div class="in">
      <p class="small muted">To install: open this page in Chrome, tap the ⋮ menu, then <b>Add to Home screen</b>.</p>
      <button class="btn ghost mt12" id="csv2">Export all bookings (CSV)</button>
      ${A.store.demo ? `<button class="btn ghost mt8" id="reset">Reset demo data</button>` : ""}
      <button class="btn ghost mt8" id="out">${ic("logout")} Sign out</button>
    </div></details>
    <div style="height:110px"></div></div>
    <div class="savebar"><div class="wrap"><button class="btn green" id="save" ${A.dirty ? "" : "disabled"}>Save settings</button></div></div>`;
  hydrateImages(view);
  const dirty = () => { A.dirty = true; $("#save").disabled = false; };
  const keep = fn => { const y = window.scrollY; const open = $$("details.acc").map(d => d.open); fn(); pageSettings(); $$("details.acc").forEach((d, i) => d.open = open[i]); window.scrollTo(0, y); dirty(); };

  $$("[data-k]").forEach(el => el.addEventListener(el.type === "checkbox" ? "change" : "input", () => { const k = el.dataset.k; s[k] = el.type === "checkbox" ? el.checked : el.type === "number" ? Number(el.value) : el.value; dirty(); }));
  $$("[data-bk]").forEach(el => el.addEventListener(el.type === "checkbox" ? "change" : "input", () => { const [i, k] = el.dataset.bk.split("."); s.bundles[i][k] = el.type === "checkbox" ? el.checked : el.type === "number" ? Number(el.value) : el.value; dirty(); }));
  $$("[data-bfeat]").forEach(el => el.oninput = () => { s.bundles[el.dataset.bfeat].features = el.value.split("\n").map(x => x.trim()).filter(Boolean); dirty(); });
  $$("[data-tp]").forEach(el => el.onchange = () => { const [i, k] = el.dataset.tp.split("."); s.bundles[i].tiers[k] = Number(el.value) || 0; keep(() => { }); });
  $$("[data-td]").forEach(el => el.onchange = () => { const [i, k] = el.dataset.td.split("."); const t = s.bundles[i].tiers; const v = t[k]; delete t[k]; const nk = Math.max(1, Number(el.value) || 1); t[nk] = v; keep(() => { }); });
  $$("[data-tx]").forEach(el => el.onclick = () => keep(() => { const [i, k] = el.dataset.tx.split("."); delete s.bundles[i].tiers[k]; }));
  $$("[data-tadd]").forEach(el => el.onclick = () => keep(() => { const t = s.bundles[el.dataset.tadd].tiers; let k = 1; while (t[k]) k++; t[k] = 0; }));
  $$("[data-gn]").forEach(el => el.oninput = () => { const [i, g] = el.dataset.gn.split("."); s.bundles[i].games[g].name = el.value; dirty(); });
  $$("[data-gx]").forEach(el => el.onclick = () => keep(() => { const [i, g] = el.dataset.gx.split("."); s.bundles[i].games.splice(g, 1); }));
  $$("[data-gadd]").forEach(el => el.onclick = () => keep(() => { const b = s.bundles[el.dataset.gadd]; (b.games = b.games || []).push({ name: "New game", image: "" }); }));
  const upload = async (file, dim) => { toast("Uploading…"); const d = await compressImage(file, dim, .82); return A.store.savePublicImage(d); };
  $$("[data-gimg]").forEach(el => el.onchange = async () => { const [i, g] = el.dataset.gimg.split("."); try { const ref = await upload(el.files[0], 700); keep(() => { s.bundles[i].games[g].image = ref; }); } catch (e) { toast(e.message, "err"); } });
  $$("[data-img]").forEach(el => el.onchange = async () => {
    const k = el.dataset.img;
    try { const ref = await upload(el.files[0], k === "qrImage" ? 1000 : 1400); keep(() => { if (k.startsWith("b")) s.bundles[k.slice(1)].image = ref; else s[k] = ref; }); } catch (e) { toast(e.message, "err"); }
  });
  $$("[data-imgx]").forEach(el => el.onclick = () => keep(() => { const k = el.dataset.imgx; if (k.startsWith("b")) s.bundles[k.slice(1)].image = ""; else s[k] = ""; }));
  $$("[data-fu]").forEach(el => el.onclick = () => keep(() => { const i = +el.dataset.fu; [s.formFields[i - 1], s.formFields[i]] = [s.formFields[i], s.formFields[i - 1]]; }));
  $$("[data-fd]").forEach(el => el.onclick = () => keep(() => { const i = +el.dataset.fd; [s.formFields[i + 1], s.formFields[i]] = [s.formFields[i], s.formFields[i + 1]]; }));
  $$("[data-fe]").forEach(el => el.onclick = () => fieldSheet(+el.dataset.fe, keep));
  $("#fadd").onclick = () => fieldSheet(-1, keep);
  $("#terms").oninput = e => { s.terms = e.target.value.split("\n").map(x => x.trim()).filter(Boolean); dirty(); };
  $$("[data-di]").forEach(el => el.oninput = () => { s.damageCharges[el.dataset.di].item = el.value; dirty(); });
  $$("[data-dp]").forEach(el => el.oninput = () => { s.damageCharges[el.dataset.dp].price = el.value.trim(); dirty(); });
  $$("[data-dx]").forEach(el => el.onclick = () => keep(() => s.damageCharges.splice(+el.dataset.dx, 1)));
  $("#dadd").onclick = () => keep(() => s.damageCharges.push({ item: "", price: "" }));
  $("#csv2").onclick = exportCsv;
  $("#out").onclick = () => A.store.signOut();
  $("#reset") && ($("#reset").onclick = async () => { if (!(await ask("Delete all demo data?", "Delete"))) return; await A.store.resetDemo(); location.reload(); });
  $("#save").onclick = async e => {
    for (const b of s.bundles) if (!tierList(b.tiers).length) return toast(`${b.name}: add at least one package price`, "err");
    if (!s.bundles.some(b => b.active !== false)) return toast("At least one bundle must be on", "err");
    s.maxDays = Math.max(1, Number(s.maxDays) || 10);
    busy(e.currentTarget, true, "Saving…");
    try { await A.store.saveSettings(s); A.settings = JSON.parse(JSON.stringify(s)); A.dirty = false; toast("Saved. Website updated.", "ok"); busy($("#save"), false); $("#save").disabled = true; }
    catch (err) { busy($("#save"), false); toast("Couldn't save: " + err.message, "err"); }
  };
}

function fieldSheet(i, keep) {
  const s = A.edit, isNew = i < 0;
  const f = isNew ? { id: "", label: "", type: "text", required: false, enabled: true, placeholder: "", options: [] } : { ...s.formFields[i] };
  const types = [["text", "Short text"], ["textarea", "Long text"], ["tel", "Mobile number"], ["email", "Email"], ["number", "Number"], ["date", "Date"], ["select", "Dropdown"], ["checkbox", "Tick box"], ["file", "Photo upload"]];
  const body = openSheet(`<h2>${isNew ? "Add field" : "Edit field"}</h2>
    <div class="field mt12"><label>Question / label</label><input class="input" id="lb" value="${esc(f.label)}" placeholder="e.g. Instagram ID"></div>
    <div class="field"><label>Type</label><select class="input" id="tp" ${f.locked ? "disabled" : ""}>${types.map(([v, l]) => `<option value="${v}" ${f.type === v ? "selected" : ""}>${l}</option>`).join("")}</select></div>
    <div class="field" id="opw"><label>Dropdown options (one per line)</label><textarea class="input" id="op">${esc((f.options || []).join("\n"))}</textarea></div>
    <div class="field"><label>Hint text (optional)</label><input class="input" id="ph" value="${esc(f.placeholder || "")}"></div>
    <label class="check mt12"><input type="checkbox" id="rq" ${f.required ? "checked" : ""} ${f.locked ? "disabled" : ""}><span>Required</span></label>
    <label class="check mt12"><input type="checkbox" id="en" ${f.enabled !== false ? "checked" : ""} ${f.locked ? "disabled" : ""}><span>Show on booking form</span></label>
    <button class="btn mt16" id="ok">${isNew ? "Add field" : "Done"}</button>
    ${!isNew && !f.locked ? `<button class="btn red mt8" id="del">Remove field</button>` : ""}
    ${f.locked ? `<p class="tiny dim mt8">Name and mobile are needed for every booking, so they can't be removed.</p>` : ""}
    <p class="tiny dim mt8">Remember to tap <b>Save settings</b> afterwards.</p>`);
  const tog = () => $("#opw", body).classList.toggle("hidden", $("#tp", body).value !== "select"); tog();
  $("#tp", body).onchange = tog;
  $("#ok", body).onclick = () => {
    const label = $("#lb", body).value.trim(); if (!label) return toast("Enter a label", "err");
    const out = { ...f, label, type: f.locked ? f.type : $("#tp", body).value, placeholder: $("#ph", body).value.trim(), required: f.locked ? true : $("#rq", body).checked, enabled: f.locked ? true : $("#en", body).checked, options: $("#op", body).value.split("\n").map(x => x.trim()).filter(Boolean) };
    if (out.type === "select" && !out.options.length) return toast("Add at least one option", "err");
    if (isNew) out.id = label.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "").slice(0, 24) + "_" + Math.random().toString(36).slice(2, 5);
    closeSheet();
    keep(() => { if (isNew) s.formFields.push(out); else s.formFields[i] = out; });
  };
  $("#del", body) && ($("#del", body).onclick = () => { closeSheet(); keep(() => s.formFields.splice(i, 1)); });
}
