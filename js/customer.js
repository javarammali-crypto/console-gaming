import { getStore, hydrateImages } from "./store.js";
import { calcPrice, priceNote, applyCoupon, tierList } from "./pricing.js";
import {
  ic, enter, reveal, tween, $, $$, esc, inr, today, addDays, diffDays, rangeDays, fmtDate, fmtDateLong, parseYmd, ymd, genCode,
  compressImage, toast, openSheet, closeSheet, waLink, isInAppBrowser, busy, normPhone, validPhone, STATUS, viewImage
} from "./util.js";

const DEFAULT_IMG = { hero: "img/hero.svg", deluxe: "img/bundle-deluxe.svg", gta6: "img/bundle-gta.svg" };
const G_ICON = `<svg viewBox="0 0 48 48"><path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z"/><path fill="#FF3D00" d="M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z"/><path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z"/><path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z"/></svg>`;

const S = {
  store: null, settings: null, user: null, profile: null,
  locks: new Map(), draft: loadDraft(), files: {}, coupon: null, authWaiters: []
};
const app = $("#app");

function loadDraft() { try { return JSON.parse(sessionStorage.getItem("cg_draft") || "{}"); } catch { return {}; } }
function saveDraft() { try { sessionStorage.setItem("cg_draft", JSON.stringify(S.draft)); } catch { } }
const bundle = id => S.settings.bundles.find(b => b.id === id && b.active !== false);
const activeBundles = () => S.settings.bundles.filter(b => b.active !== false);
const imgTag = (ref, fallback, cls = "") => ref
  ? `<img data-ref="${esc(ref)}" src="${esc(fallback || "")}" class="${cls}" alt="" loading="lazy">`
  : `<img src="${esc(fallback || "")}" class="${cls}" alt="" loading="lazy">`;

// ---------------- boot ----------------
(async function init() {
  try {
    S.store = await getStore();
    S.settings = await S.store.getSettings();
    await refreshLocks();
  } catch (e) {
    console.error(e);
    app.innerHTML = `<div class="wrap"><div class="notice red mt24">Couldn't load. Check your internet and refresh.<br><small>${esc(e.message)}</small></div></div>`;
    return;
  }
  if (S.store.demo) $("#demo-ribbon").innerHTML = `<div class="demo-ribbon">DEMO MODE · bookings are saved only on this device · <a href="admin.html" style="color:#fff;text-decoration:underline">open admin</a></div>`;
  document.title = `${S.settings.businessName} · PS5 on rent`;
  S.store.onAuth(async u => {
    S.user = u;
    S.profile = u ? await S.store.getProfile(u.uid).catch(() => null) : null;
    header();
    const w = S.authWaiters.splice(0); if (u) w.forEach(fn => fn());
    if (!u && ["#/details", "#/pay", "#/bookings"].some(r => location.hash.startsWith(r))) location.hash = "#/";
  });
  window.addEventListener("hashchange", route);
  route();
})();

async function refreshLocks() {
  const l = await S.store.getLocks();
  S.locks = new Map(l.map(x => [x.date, x.bookingId]));
}

function header() {
  const nav = `<nav class="topnav"><button data-nav="bundles">Prices</button><button data-nav="games">Games</button><button data-nav="how">How it works</button><button data-nav="faq">FAQ</button><button data-nav="contact">Contact</button></nav>`;
  $("#hdr-right").innerHTML = nav + (S.user
    ? `<a class="pill-btn" href="#/bookings">${ic("user")} <span>My bookings</span></a>`
    : `<button class="pill-btn" id="hdr-login">Sign in</button>`) + `<a class="btn sm hdr-book" href="#/book">Book now</a>`;
  $$("[data-nav]").forEach(b => b.onclick = () => goSection(b.dataset.nav));
  const b = $("#hdr-login"); if (b) b.onclick = () => loginSheet();
}

let lastEntered = null;
function enterOnce() { if (lastEntered !== location.hash) { lastEntered = location.hash; enter(app); } }

function route() {
  const h = location.hash || "#/";
  lastEntered = null;
  window.scrollTo(0, 0);
  closeSheet();
  if (h.startsWith("#/book")) return pageBook(h.split("/")[2]);
  if (h === "#/details") return needLogin(pageDetails);
  if (h === "#/pay") return needLogin(pagePay);
  if (h.startsWith("#/done/")) return needLogin(() => pageDone(h.split("/")[2]));
  if (h === "#/bookings") return needLogin(pageMyBookings);
  if (h === "#/terms") return pageTerms();
  return pageHome();
}

function needLogin(fn) {
  if (S.user) return fn();
  // auth may still be loading
  app.innerHTML = `<div class="wrap"><div class="skeleton" style="height:240px;margin-top:20px"></div></div>`;
  let done = false;
  S.authWaiters.push(() => { done = true; fn(); });
  setTimeout(() => { if (!done && !S.user) { loginSheet(); } }, 1200);
}

// ---------------- HOME ----------------
function goSection(id) {
  if ((location.hash || "#/") !== "#/" && location.hash !== "#") { S.pendingScroll = id; location.hash = "#/"; return; }
  document.getElementById(id)?.scrollIntoView({ behavior: "smooth" });
}

function pageHome() {
  const st = S.settings;
  const bs = activeBundles();
  const minPerDay = Math.min(...bs.map(b => { const ks = tierList(b.tiers); const k = ks[ks.length - 1]; return b.tiers[k] / k; }));
  const hasGta = bs.some(b => b.highlight);
  const why = [
    ["gamepad", "Ready to play", "Console set up, games installed and the controller charged before you pick it up."],
    ["tag", "Clear pricing", `Prices for every number of days, from ${inr(minPerDay)} a day. What you see is what you pay.`],
    ["calendar", "1 to " + st.maxDays + " days", "Book a single day for a weekend or up to " + st.maxDays + " days. Longer rentals cost less per day."],
    ["shield", "Simple rules", "Aadhaar at pickup, return on time, take care of the console. That's it."]
  ];
  app.innerHTML = `
  <div class="wrap home">
    <section class="hero">
      <div class="hero-card">
        <div class="hero-art">${imgTag(st.heroImage, DEFAULT_IMG.hero)}</div>
        <div class="hero-text">
          <span class="tagline">${ic("gamepad")} PS5 rental${hasGta ? " · GTA VI available" : ""}</span>
          <h1>${esc(st.tagline || "Rent a PS5. Play at home.")}</h1>
          <p>Pick your dates, pay by UPI and collect the console. Comes with 1 controller and 100+ PS Plus Deluxe games.</p>
          <div class="hero-cta"><a class="btn" href="#/book">Book now</a><button class="btn ghost" data-sec="bundles">See prices</button></div>
          <div class="facts">
            <div><b>${inr(minPerDay)}</b><span>per day, from</span></div>
            <div><b>1–${st.maxDays}</b><span>days</span></div>
            <div><b>100+</b><span>games</span></div>
          </div>
        </div>
      </div>
    </section>

    <section class="section" id="bundles">
      <span class="kicker">Bundles</span>
      <h2>Choose what you want to play</h2>
      <p class="sub">Book any number of days from 1 to ${st.maxDays}. Longer rentals cost less per day.</p>
      <div class="bundles">${bs.map(bundleCard).join("")}</div>
    </section>

    <section class="section reveal" id="games">
      <span class="kicker">Games</span>
      <h2>What you can play</h2>
      ${bs.map(gamesBlock).join("")}
    </section>

    <section class="section reveal">
      <span class="kicker">Why ${esc(st.businessName)}</span>
      <h2>Renting made simple</h2>
      <div class="why">${why.map(([i, t, d]) => `<div class="why-item"><i>${ic(i)}</i><b>${t}</b><span>${d}</span></div>`).join("")}</div>
    </section>

    <section class="section reveal" id="how">
      <span class="kicker">How it works</span>
      <h2>Booked in about two minutes</h2>
      <div class="steps">
        <div class="step"><i>${ic("calendar")}</i><div><b>Pick a bundle and dates</b><span>You see the exact price before you sign in.</span></div></div>
        <div class="step"><i>${ic("id")}</i><div><b>Add your details</b><span>Name, address and Aadhaar photo. Saved for next time.</span></div></div>
        <div class="step"><i>${ic("card")}</i><div><b>Pay by UPI</b><span>Scan the QR, attach the screenshot and submit.</span></div></div>
        <div class="step"><i>${ic("box")}</i><div><b>Collect and play</b><span>Bring your original Aadhaar. Return on time to avoid late fees.</span></div></div>
      </div>
    </section>

    <section class="section reveal" id="faq">
      <span class="kicker">FAQ</span>
      <h2>Questions people ask</h2>
      <div class="faq">${(st.faqs || []).map(f => `<details><summary>${esc(f.q)}</summary><p>${esc(f.a)}</p></details>`).join("")}</div>
      <a class="link-btn mt12" href="#/terms">Full terms, late fees and damage charges ${ic("arrowR")}</a>
    </section>

    <section class="section reveal" id="contact">
      <span class="kicker">Contact</span>
      <h2>Pickup and contact</h2>
      <div class="contact card mt12">
        <div class="c-row"><i>${ic("pin")}</i><div><small>Pickup from</small><b>${esc(st.pickupAddress)}</b>${st.pickupMapLink ? `<a class="link-btn small" href="${esc(st.pickupMapLink)}" target="_blank" rel="noopener">Open in Maps ${ic("arrowR")}</a>` : ""}</div></div>
        ${st.whatsapp ? `<div class="c-row"><i>${ic("chat")}</i><div><small>WhatsApp</small><b>+${esc(st.whatsapp)}</b><a class="link-btn small" href="${waLink(st.whatsapp, "Hi! I have a question about PS5 rental")}" target="_blank" rel="noopener">Message us ${ic("arrowR")}</a></div></div>` : ""}
        <div class="c-row"><i>${ic("clock")}</i><div><small>Pickup times</small><b>${esc(((st.formFields.find(f => f.id === "pickupTime") || {}).options || []).join(" · ") || "Chosen while booking")}</b></div></div>
      </div>
    </section>

    <footer><div class="foot-links"><button data-sec="bundles">Prices</button><button data-sec="faq">FAQ</button><a href="#/terms">Terms</a>${S.user ? `<a href="#/bookings">My bookings</a>` : ""}</div>© ${new Date().getFullYear()} ${esc(st.businessName)}</footer>
    <div class="pad-bottom"></div>
  </div>
  ${st.whatsapp ? `<a class="wa-float" href="${waLink(st.whatsapp, "Hi! I want to rent a PS5")}" target="_blank" rel="noopener" aria-label="WhatsApp us">${ic("whatsapp")}</a>` : ""}
  <div class="bottombar"><div class="wrap"><div class="amt"><small>Starting from</small><b>${inr(minPerDay)}<span class="small muted">/day</span></b></div><a class="btn" href="#/book">Book now</a></div></div>`;
  $$("[data-book]").forEach(b => b.onclick = () => { location.hash = "#/book/" + b.dataset.book; });
  $$("[data-sec]").forEach(a => a.onclick = e => { e.preventDefault(); goSection(a.dataset.sec); });
  hydrateImages(app);
  enterOnce();
  if (S.pendingScroll) { const id = S.pendingScroll; S.pendingScroll = null; setTimeout(() => document.getElementById(id)?.scrollIntoView({ behavior: "smooth" }), 80); }
}

function bundleCard(b) {
  const ks = tierList(b.tiers);
  const last = ks[ks.length - 1];
  return `
  <article class="bundle reveal ${b.highlight ? "hl" : ""}">
    <div class="bundle-img">${b.badge ? `<span class="badge ${b.highlight ? "" : "blue"}">${ic("star")}${esc(b.badge)}</span>` : ""}${imgTag(b.image, DEFAULT_IMG[b.id] || DEFAULT_IMG.deluxe)}</div>
    <div class="bundle-body">
      <h3>${esc(b.name)}</h3>
      <div class="tag">${esc(b.tagline)}</div>
      <div class="feat">${(b.features || []).map(f => `<span>${ic("check")}${esc(f)}</span>`).join("")}</div>
      <div class="tiers">${ks.map(k => `<div class="tier ${k === last ? "best" : ""}"><small>${k} day${k > 1 ? "s" : ""}</small><b>${inr(b.tiers[k])}</b><div class="pd">${inr(b.tiers[k] / k)}/day</div></div>`).join("")}</div>
      <div class="from">Best value: <b>${inr(b.tiers[last] / last)}/day</b> when you book ${last} days</div>
      <button class="btn ${b.highlight ? "gta" : ""}" data-book="${esc(b.id)}">Book this bundle ${ic("arrowR")}</button>
    </div>
  </article>`;
}

function gamesBlock(b) {
  const games = b.games || [];
  if (!games.length && b.id !== "deluxe") return "";
  const tiles = games.map((g, i) => {
    const star = b.highlight && i === 0;
    const bg = g.image ? imgTag(g.image, "") : `<img class="gbg" src="${star ? DEFAULT_IMG.gta6 : DEFAULT_IMG.deluxe}" alt="">`;
    return `<div class="game ${star ? "star" : ""}">${bg}<div class="gname">${esc(g.name)}</div></div>`;
  }).join("");
  return `<div class="games-group">
    <h3>${b.highlight ? ic("star") : ic("gamepad")} ${esc(b.name.replace("PS5 + ", ""))}</h3>
    <div class="games">${tiles}<div class="game more ${games.length ? "" : "wide"}"><div><b>100+</b><span>PS Plus Deluxe games${games.length ? "" : " · new titles added every month"}</span></div></div></div>
  </div>`;
}

// ---------------- BOOK (dates + price) ----------------
function pageBook(bundleId) {
  const st = S.settings;
  if (!bundle(bundleId)) bundleId = (S.draft.bundleId && bundle(S.draft.bundleId)) ? S.draft.bundleId : activeBundles()[0].id;
  if (S.draft.bundleId !== bundleId) { S.draft.bundleId = bundleId; S.coupon = null; }
  if (S.draft.start && S.draft.start < today()) { S.draft.start = null; S.draft.end = null; }
  saveDraft();
  let month = S.draft.start ? parseYmd(S.draft.start) : new Date(); month.setDate(1);
  let picking = S.draft.start && !S.draft.end ? "end" : "start";
  let lastTotal = null;
  const maxMonth = new Date(); maxMonth.setDate(1); maxMonth.setMonth(maxMonth.getMonth() + 3);

  const render = () => {
    const b = bundle(S.draft.bundleId);
    const { start, end } = S.draft;
    const days = start && end ? diffDays(start, end) : 0;
    const p = days ? calcPrice(b.tiers, days, st.capAtNextTier) : null;
    const save = p ? b.tiers[tierList(b.tiers)[0]] / tierList(b.tiers)[0] * days - p.total : 0;
    app.innerHTML = `
    <div class="wrap ${b.highlight ? "gta-on" : ""}">
      <div class="section" style="padding-top:18px">
        <h2>Book your PS5</h2>
        <div class="seg mt12">${activeBundles().map(x => `<button data-b="${x.id}" class="${x.id === b.id ? "on" : ""} ${x.highlight ? "gta" : ""}">${x.highlight ? ic("star") : ic("gamepad")}${esc(x.shortName || (/gta/i.test(x.name) ? "PS5 + GTA VI" : "PS5 + Games"))}</button>`).join("")}</div>
      </div>
      <div class="card mt12">
        <div class="datebox">
          <div class="${picking === "start" ? "act" : ""}"><small>Pickup</small><b>${start ? fmtDate(start) : "Select"}</b></div>
          ${ic("arrowR")}
          <div class="${picking === "end" ? "act" : ""}"><small>Return</small><b>${end ? fmtDate(end) : "Select"}</b></div>
        </div>
        <p class="small muted mb12">${picking === "start" ? "Tap your pickup date" : `Now tap your return date (max ${st.maxDays} days)`}</p>
        <div class="cal-head"><button class="cal-nav" id="prev" aria-label="Previous month" ${month <= new Date(new Date().getFullYear(), new Date().getMonth(), 1) ? "disabled" : ""}>${ic("arrowL")}</button><b>${month.toLocaleDateString("en-IN", { month: "long", year: "numeric" })}</b><button class="cal-nav" id="next" aria-label="Next month" ${month >= maxMonth ? "disabled" : ""}>${ic("arrowR")}</button></div>
        <div class="cal-grid">${["S", "M", "T", "W", "T", "F", "S"].map(d => `<div class="cal-dow">${d}</div>`).join("")}${calendarCells(month, picking)}</div>
        <div class="legend"><span><i style="background:${b.highlight ? "var(--sun1)" : "var(--blue)"}"></i>Selected</span><span><i style="background:repeating-linear-gradient(135deg,#f3d5d2 0 3px,#fff 3px 5px);border:1px solid #f0c8c4"></i>Already booked</span></div>
      </div>
      ${p ? `
      <div class="card">
        <h3>Price</h3>
        <div class="line"><span>${esc(b.name)}</span><span>${days} day${days > 1 ? "s" : ""}</span></div>
        <div class="line"><span class="muted small">${esc(priceNote(p))}</span><span></span></div>
        <div class="line total"><span>Rent</span><span>${inr(p.total)}</span></div>
        ${save > 0 ? `<span class="save">${ic("tag")}You save ${inr(save)} vs the 1-day rate</span>` : ""}
        <p class="tiny dim mt8">Coupon codes can be applied on the payment step.</p>
      </div>` : ""}
      <div class="pad-bottom"></div>
    </div>
    <div class="bottombar"><div class="wrap">
      <div class="amt"><small>${p ? `${days} day${days > 1 ? "s" : ""} total` : "Select dates"}</small><b id="amt">${p ? inr(p.total) : "—"}</b></div>
      <button class="btn ${b.highlight ? "gta" : ""}" id="go" ${p ? "" : "disabled"}>Continue</button>
    </div></div>`;

    if (p) tween($("#amt"), lastTotal, p.total);
    lastTotal = p ? p.total : null;
    enterOnce();
    $$("[data-b]").forEach(x => x.onclick = () => { S.draft.bundleId = x.dataset.b; S.coupon = null; saveDraft(); history.replaceState(null, "", "#/book/" + x.dataset.b); lastEntered = location.hash; render(); });
    $("#prev").onclick = () => { month.setMonth(month.getMonth() - 1); render(); };
    $("#next").onclick = () => { month.setMonth(month.getMonth() + 1); render(); };
    $$(".cal-day[data-d]").forEach(el => el.onclick = () => tap(el.dataset.d));
    $("#go").onclick = () => {
      S.draft.days = days; S.draft.baseAmount = p.total; saveDraft();
      if (S.user) location.hash = "#/details";
      else loginSheet(() => { location.hash = "#/details"; });
    };
  };

  const tap = d => {
    const { start } = S.draft;
    if (picking === "start" || !start || d <= start) {
      if (S.locks.has(d)) return toast("That date is already booked", "err");
      S.draft.start = d; S.draft.end = null; picking = "end";
    } else {
      const n = diffDays(start, d);
      if (n > st.maxDays) return toast(`Maximum ${st.maxDays} days per booking`, "err");
      if (rangeDays(start, d).some(x => S.locks.has(x))) return toast("Some dates in between are already booked", "err");
      S.draft.end = d; picking = "start";
    }
    saveDraft(); render();
  };
  render();
}

function calendarCells(month, picking) {
  const st = S.settings, t = today();
  const { start, end } = S.draft;
  const y = month.getFullYear(), m = month.getMonth();
  const first = new Date(y, m, 1).getDay();
  const count = new Date(y, m + 1, 0).getDate();
  let html = "";
  for (let i = 0; i < first; i++) html += `<div></div>`;
  for (let i = 1; i <= count; i++) {
    const d = ymd(new Date(y, m, i));
    const cls = ["cal-day"];
    let can = d >= t;
    if (S.locks.has(d)) cls.push("taken");
    if (picking === "end" && start && d > start) {
      if (diffDays(start, d) > st.maxDays || rangeDays(start, d).some(x => S.locks.has(x))) can = false;
      else can = true; // a return date may be a day someone else picks up
    } else if (S.locks.has(d)) can = false;
    if (!can) cls.push("off");
    if (d === t) cls.push("today");
    if (d === start) cls.push("s");
    if (d === end) cls.push("e");
    if (start && end && d > start && d < end) cls.push("in");
    html += `<button class="${cls.join(" ")}" ${can ? `data-d="${d}"` : "disabled"}>${i}</button>`;
  }
  return html;
}

// ---------------- LOGIN ----------------
function loginSheet(after) {
  if (after) S.authWaiters.push(after);
  let mode = "signin";
  const inApp = isInAppBrowser();
  const body = openSheet("");
  const render = () => {
    body.innerHTML = `
      <h2>${mode === "signin" ? "Sign in to book" : "Create your account"}</h2>
      <p class="muted small mb12">You need an account to book and to see your bookings.</p>
      ${inApp ? `<div class="notice mb12">Google sign-in may not work inside WhatsApp or Instagram. Use your mobile number below, or open this page in Chrome.</div>` : ""}
      <button class="gbtn" id="g">${G_ICON} Continue with Google</button>
      <div class="or">or use mobile number</div>
      ${mode === "signup" ? `<div class="field"><label>Full name</label><input class="input" id="nm" autocomplete="name" placeholder="Your name"></div>` : ""}
      <div class="field"><label>Mobile number</label><input class="input" id="ph" type="tel" inputmode="numeric" maxlength="14" autocomplete="tel" placeholder="10-digit mobile"></div>
      <div class="field"><label>Password</label><input class="input" id="pw" type="password" autocomplete="${mode === "signin" ? "current-password" : "new-password"}" placeholder="${mode === "signin" ? "Your password" : "At least 6 characters"}"></div>
      <button class="btn mt16" id="sub">${mode === "signin" ? "Sign in" : "Create account"}</button>
      <p class="center small mt16">${mode === "signin" ? `New here? <button class="link-btn" id="sw">Create an account</button>` : `Already have an account? <button class="link-btn" id="sw">Sign in</button>`}</p>
      ${mode === "signin" ? `<p class="center tiny dim mt8">Forgot password? ${S.settings.whatsapp ? `<a href="${waLink(S.settings.whatsapp, "Hi, I forgot my Console Gaming password")}">Message us on WhatsApp</a>` : "Contact us"} and we'll reset it.</p>` : ""}`;
    $("#sw", body).onclick = () => { mode = mode === "signin" ? "signup" : "signin"; render(); };
    $("#g", body).onclick = async e => {
      busy(e.currentTarget, true, "Opening Google…");
      try { const u = await S.store.signInGoogle(); if (u) { closeSheet(); toast("Signed in", "ok"); } }
      catch (err) { toast(err.message, "err"); busy($("#g", body), false); }
    };
    $("#sub", body).onclick = async e => {
      const ph = $("#ph", body).value, pw = $("#pw", body).value, nm = $("#nm", body)?.value?.trim();
      if (!validPhone(ph)) return toast("Enter a valid 10-digit mobile number", "err");
      if (mode === "signup" && !nm) return toast("Enter your name", "err");
      if (pw.length < 6) return toast("Password must be at least 6 characters", "err");
      busy(e.currentTarget, true);
      try {
        if (mode === "signup") await S.store.signUpPhone(ph, pw, nm); else await S.store.signInPhone(ph, pw);
        closeSheet(); toast("Signed in", "ok");
      } catch (err) { toast(err.message, "err"); busy($("#sub", body), false); }
    };
  };
  render();
}

// ---------------- DETAILS ----------------
function pageDetails() {
  const st = S.settings, d = S.draft, b = bundle(d.bundleId);
  if (!b || !d.start || !d.end) { location.hash = "#/book"; return; }
  const prof = S.profile || {};
  const saved = prof.fields || {};
  d.values = d.values || {};
  const fields = st.formFields.filter(f => f.enabled !== false);
  fields.forEach(f => {
    if (f.type === "file") { if (!S.files[f.id] && prof.files?.[f.id]) S.files[f.id] = "upload:" + prof.files[f.id]; return; }
    if (d.values[f.id] == null) d.values[f.id] = saved[f.id] ?? (f.id === "fullName" ? (S.user.name || "") : f.id === "phone" ? (S.user.phone || "") : "");
  });

  const fieldHtml = f => {
    const req = f.required ? ` <span class="req">*</span>` : "";
    const v = esc(d.values[f.id] ?? "");
    if (f.type === "file") {
      const has = S.files[f.id];
      const reused = String(has || "").startsWith("upload:");
      return `<div class="field"><label>${esc(f.label)}${req}</label>
        <label class="file-drop ${has ? "done" : ""}" data-file="${f.id}">
          <input type="file" accept="image/*">
          <div class="thumb">${has && !reused ? `<img src="${has}" alt="">` : has ? ic("check") : ic("camera")}</div>
          <div class="grow"><b class="small">${has ? (reused ? "Using your saved photo" : "Photo added") : "Tap to take or upload photo"}</b><div class="tiny muted">${has ? "Tap to change" : "Clear photo, all corners visible"}</div></div>
        </label><div class="ferr hidden" data-err="${f.id}"></div></div>`;
    }
    if (f.type === "textarea") return `<div class="field"><label>${esc(f.label)}${req}</label><textarea class="input" data-f="${f.id}" placeholder="${esc(f.placeholder || "")}">${v}</textarea><div class="ferr hidden" data-err="${f.id}"></div></div>`;
    if (f.type === "select") return `<div class="field"><label>${esc(f.label)}${req}</label><select class="input" data-f="${f.id}"><option value="">Select…</option>${(f.options || []).map(o => `<option ${d.values[f.id] === o ? "selected" : ""}>${esc(o)}</option>`).join("")}</select><div class="ferr hidden" data-err="${f.id}"></div></div>`;
    if (f.type === "checkbox") return `<div class="field"><label class="check"><input type="checkbox" data-f="${f.id}" ${d.values[f.id] === "Yes" ? "checked" : ""}><span>${esc(f.label)}${req}</span></label><div class="ferr hidden" data-err="${f.id}"></div></div>`;
    const type = { tel: "tel", email: "email", number: "number", date: "date" }[f.type] || "text";
    return `<div class="field"><label>${esc(f.label)}${req}</label><input class="input" type="${type}" ${type === "tel" ? `inputmode="numeric" maxlength="14"` : ""} data-f="${f.id}" value="${v}" placeholder="${esc(f.placeholder || "")}"><div class="ferr hidden" data-err="${f.id}"></div></div>`;
  };

  app.innerHTML = `
  <div class="wrap">
    <div class="section" style="padding-top:18px"><h2>Your details</h2><p class="sub">${esc(b.name)} · ${fmtDate(d.start)} → ${fmtDate(d.end)} · ${d.days} day${d.days > 1 ? "s" : ""}</p></div>
    <div class="card mt12">${fields.map(fieldHtml).join("")}</div>
    <div class="card">
      <h3>${ic("shield")} Terms and conditions</h3>
      <ol class="terms">${st.terms.map(t => `<li>${esc(t)}</li>`).join("")}</ol>
      <b class="small" style="display:block;margin-top:14px">Damage price list</b>
      <table class="dmg">${st.damageCharges.map(x => `<tr><td>${esc(x.item)}</td><td>${/^\d+$/.test(x.price) ? inr(x.price) : esc(x.price)}</td></tr>`).join("")}</table>
      <label class="check mt16"><input type="checkbox" id="agree" ${d.agreed ? "checked" : ""}><span>I have read and agree to the terms, late fees and damage charges.</span></label>
    </div>
    <div class="pad-bottom"></div>
  </div>
  <div class="bottombar"><div class="wrap"><div class="amt"><small>Rent</small><b>${inr(d.baseAmount)}</b></div><button class="btn ${b.highlight ? "gta" : ""}" id="go">Continue to payment</button></div></div>`;

  enterOnce();
  $$("[data-f]").forEach(el => el.addEventListener(el.type === "checkbox" ? "change" : "input", () => {
    d.values[el.dataset.f] = el.type === "checkbox" ? (el.checked ? "Yes" : "") : el.value; saveDraft();
  }));
  $$("[data-file]").forEach(lab => $("input", lab).onchange = async e => {
    const file = e.target.files[0]; if (!file) return;
    try { S.files[lab.dataset.file] = await compressImage(file); pageDetails(); }
    catch (err) { toast(err.message, "err"); }
  });
  $("#agree").onchange = e => { d.agreed = e.target.checked; saveDraft(); };
  $("#go").onclick = () => {
    let bad = null;
    $$(".ferr").forEach(x => x.classList.add("hidden")); $$(".input.err").forEach(x => x.classList.remove("err"));
    const fail = (id, msg) => { const e = $(`[data-err="${id}"]`); if (e) { e.textContent = msg; e.classList.remove("hidden"); } $(`[data-f="${id}"]`)?.classList.add("err"); bad = bad || id; };
    fields.forEach(f => {
      const v = f.type === "file" ? S.files[f.id] : String(d.values[f.id] || "").trim();
      if (f.required && !v) return fail(f.id, "Required");
      if (f.type === "tel" && v && !validPhone(v)) return fail(f.id, "Enter a valid 10-digit mobile number");
      if (f.type === "email" && v && !/^\S+@\S+\.\S+$/.test(v)) return fail(f.id, "Enter a valid email");
    });
    if (bad) { ($(`[data-f="${bad}"]`) || $(`[data-file="${bad}"]`))?.scrollIntoView({ behavior: "smooth", block: "center" }); return toast("Please fill the highlighted fields", "err"); }
    if (!d.agreed) { $("#agree").scrollIntoView({ behavior: "smooth", block: "center" }); return toast("Please agree to the terms to continue", "err"); }
    location.hash = "#/pay";
  };
}

// ---------------- PAY ----------------
async function pagePay() {
  const st = S.settings, d = S.draft, b = bundle(d.bundleId);
  if (!b || !d.start || !d.end || !d.agreed) { location.hash = "#/details"; return; }
  const missingFile = st.formFields.some(f => f.enabled !== false && f.type === "file" && f.required && !S.files[f.id]);
  if (missingFile) { toast("Please add your photos again", "err"); location.hash = "#/details"; return; }
  if (!d.code) { d.code = genCode(); saveDraft(); }
  const p = calcPrice(b.tiers, d.days, st.capAtNextTier);
  d.baseAmount = p.total;
  const disc = S.coupon?.discount || 0;
  const total = p.total - disc;
  const upi = st.upiId ? `upi://pay?pa=${encodeURIComponent(st.upiId)}&pn=${encodeURIComponent(st.upiName || st.businessName)}&am=${total}&cu=INR&tn=${encodeURIComponent("Booking " + d.code)}` : "";

  app.innerHTML = `
  <div class="wrap">
    <div class="section" style="padding-top:18px"><h2>Payment</h2><p class="sub">Booking ID <b>${d.code}</b></p></div>
    <div class="card mt12">
      <div class="line"><span>${esc(b.name)}</span><span>${inr(p.total)}</span></div>
      <div class="line small muted"><span>${fmtDate(d.start)} → ${fmtDate(d.end)}</span><span>${d.days} day${d.days > 1 ? "s" : ""}</span></div>
      ${disc ? `<div class="coupon-ok">${ic("tag")}<span class="grow">${esc(S.coupon.code)} applied · you save ${inr(disc)}</span><button class="link-btn small" id="rmc">Remove</button></div><div class="line"><span>Discount</span><span class="green">− ${inr(disc)}</span></div>` : ""}
      <div class="line total"><span>To pay</span><span>${inr(total)}</span></div>
      ${disc ? "" : `<div class="row mt12"><input class="input grow" id="cc" placeholder="Coupon code" style="text-transform:uppercase"><button class="btn sm ghost" id="apply">Apply</button></div>`}
    </div>
    <div class="card">
      <h3><span class="num">1</span> Scan and pay ${inr(total)}</h3>
      <div class="qr-box">${st.qrImage ? imgTag(st.qrImage, "") : `<div class="qr-empty">The owner hasn't added a payment QR yet.<br>Add it in Admin → Settings.</div>`}</div>
      ${st.upiId ? `<div class="upi"><span class="muted">UPI ID</span><code>${esc(st.upiId)}</code><button class="link-btn" id="copy">${ic("copy")} Copy</button></div>` : ""}
      ${st.qrImage ? `<a class="btn soft mt12" id="saveqr" download="ConsoleGaming-QR.png">${ic("upload")} Save QR to gallery</a>` : ""}
      <ol class="pay-steps">
        <li>Tap <b>Save QR to gallery</b> (or take a screenshot).</li>
        <li>Open PhonePe, GPay or Paytm → <b>Scan QR</b> → pick the QR from your <b>gallery</b>.</li>
        <li>Pay <b>${inr(total)}</b>${st.upiId ? `, or send to the UPI ID above` : ""}. Add <b>${d.code}</b> in the note if you can.</li>
      </ol>
      ${upi && st.upiIntent ? `<a class="btn ghost mt8" href="${upi}">Pay with a UPI app ${ic("ext")}</a>` : ""}
    </div>
    <div class="card">
      <h3><span class="num">2</span> Payment done? Attach the screenshot</h3>
      <label class="file-drop ${S.files._pay ? "done" : ""}" id="payfile">
        <input type="file" accept="image/*">
        <div class="thumb">${S.files._pay ? `<img src="${S.files._pay}" alt="">` : ic("receipt")}</div>
        <div class="grow"><b class="small">${S.files._pay ? "Screenshot added" : "Upload payment screenshot"}</b><div class="tiny muted">${S.files._pay ? "Tap to change" : "It should show the amount and transaction ID"}</div></div>
      </label>
      <div class="field"><label>UPI transaction ID / UTR (optional)</label><input class="input" id="utr" inputmode="numeric" value="${esc(d.utr || "")}" placeholder="12-digit number from the payment app"></div>
    </div>
    <div class="pad-bottom"></div>
  </div>
  <div class="bottombar"><div class="wrap"><div class="amt"><small>To pay</small><b>${inr(total)}</b></div><button class="btn green" id="submit" ${S.files._pay ? "" : "disabled"}>Submit booking</button></div></div>`;
  hydrateImages(app).then(() => {
    const img = $(".qr-box img"), a = $("#saveqr");
    if (img && a && img.src) a.href = img.src;
  });
  enterOnce();

  $("#copy") && ($("#copy").onclick = () => { navigator.clipboard?.writeText(st.upiId); toast("UPI ID copied", "ok"); });
  $("#rmc") && ($("#rmc").onclick = () => { S.coupon = null; pagePay(); });
  $("#utr").oninput = e => { d.utr = e.target.value.trim(); saveDraft(); };
  $("#apply") && ($("#apply").onclick = async e => {
    const code = $("#cc").value.trim().toUpperCase(); if (!code) return;
    busy(e.currentTarget, true, "");
    const c = await S.store.getCoupon(code);
    const mine = await S.store.myBookings(S.user.uid).catch(() => []);
    const uses = mine.filter(x => x.couponCode === code && !["rejected", "cancelled"].includes(x.status)).length;
    const r = applyCoupon(c, p.total, { bundleId: b.id, days: d.days, today: today(), userUses: uses });
    if (!r.ok) { busy($("#apply"), false); return toast(r.error, "err"); }
    S.coupon = { code, discount: r.discount }; toast(`Coupon applied: ${inr(r.discount)} off`, "ok"); pagePay();
  });
  $("#payfile input").onchange = async e => {
    const f = e.target.files[0]; if (!f) return;
    try { S.files._pay = await compressImage(f, 1600, .75); pagePay(); } catch (err) { toast(err.message, "err"); }
  };
  $("#submit").onclick = async e => {
    if (!S.files._pay) return toast("Please attach the payment screenshot", "err");
    busy(e.currentTarget, true, "Submitting…");
    const fields = {}; const files = {};
    st.formFields.filter(f => f.enabled !== false).forEach(f => {
      if (f.type === "file") { if (S.files[f.id]) files[f.id] = S.files[f.id]; }
      else fields[f.id] = String(d.values[f.id] ?? "").trim();
    });
    const now = Date.now();
    const booking = {
      id: d.code, uid: S.user.uid, source: "web",
      customerName: fields.fullName || S.user.name || "", phone: normPhone(fields.phone || S.user.phone), email: S.user.email || "",
      bundleId: b.id, bundleName: b.name, start: d.start, end: d.end, days: d.days,
      baseAmount: p.total, priceRule: priceNote(p), couponCode: S.coupon?.code || "", discount: disc, total,
      fields, fieldLabels: Object.fromEntries(st.formFields.map(f => [f.id, f.label])),
      utr: d.utr || "", status: "payment_submitted", termsAccepted: true, termsAcceptedAt: now,
      createdAt: now, updatedAt: now, history: [{ at: now, status: "payment_submitted", by: "customer" }]
    };
    const profile = { name: booking.customerName, phone: booking.phone, email: booking.email, fields };
    try {
      await S.store.createBooking({ booking, files, paymentImage: S.files._pay, couponCode: booking.couponCode, profile });
      S.profile = { ...(S.profile || {}), ...profile };
      S.draft = {}; S.files = {}; S.coupon = null; saveDraft();
      await refreshLocks();
      location.hash = "#/done/" + booking.id;
    } catch (err) {
      busy($("#submit"), false);
      if (err.message === "DATES_TAKEN") {
        await refreshLocks();
        toast("Sorry, someone just booked these dates. Please pick other dates.", "err");
        S.draft.start = S.draft.end = null; delete S.draft.code; saveDraft();
        setTimeout(() => location.hash = "#/book/" + b.id, 1200);
      } else toast("Couldn't submit: " + err.message, "err");
    }
  };
}

// ---------------- DONE ----------------
async function pageDone(id) {
  const st = S.settings;
  const list = await S.store.myBookings(S.user.uid);
  const bk = list.find(x => x.id === id);
  if (!bk) { location.hash = "#/bookings"; return; }
  const msg = `Hi! I just booked ${bk.bundleName} on Console Gaming.\nBooking ID: ${bk.id}\nDates: ${fmtDate(bk.start)} to ${fmtDate(bk.end)} (${bk.days} days)\nAmount paid: ${inr(bk.total)}\nName: ${bk.customerName}`;
  app.innerHTML = `<div class="wrap center">
    <div class="done-tick">${ic("check")}</div>
    <h2 style="font-size:24px;font-weight:850">Booking submitted!</h2>
    <p class="muted mt8">We're checking your payment. You'll see the status change to <b>Confirmed</b> in My bookings.</p>
    <div class="card mt16" style="text-align:left">
      <div class="line"><span class="muted">Booking ID</span><b>${bk.id}</b></div>
      <div class="line"><span class="muted">Bundle</span><span>${esc(bk.bundleName)}</span></div>
      <div class="line"><span class="muted">Pickup</span><span>${fmtDateLong(bk.start)}${bk.fields?.pickupTime ? " · " + esc(bk.fields.pickupTime) : ""}</span></div>
      <div class="line"><span class="muted">Return by</span><span>${fmtDateLong(bk.end)}</span></div>
      <div class="line total"><span>Paid</span><span>${inr(bk.total)}</span></div>
    </div>
    <div class="card" style="text-align:left"><h3>${ic("pin")} Pickup from</h3><p class="small">${esc(st.pickupAddress)}</p>${st.pickupMapLink ? `<a class="link-btn small" href="${esc(st.pickupMapLink)}" target="_blank" rel="noopener">Open in Maps ${ic("arrowR")}</a>` : ""}<p class="tiny dim mt8">Bring your original Aadhaar card.</p></div>
    ${st.whatsapp ? `<a class="btn green mt16" href="${waLink(st.whatsapp, msg)}" target="_blank" rel="noopener">${ic("chat")} Send booking details on WhatsApp</a>` : ""}
    <a class="btn ghost mt12" href="#/bookings">View my bookings</a>
  </div>`;
  enterOnce();
}

// ---------------- MY BOOKINGS ----------------
async function pageMyBookings() {
  app.innerHTML = `<div class="wrap"><div class="skeleton" style="height:120px;margin-top:20px"></div></div>`;
  const list = await S.store.myBookings(S.user.uid);
  const valid = list.filter(b => !["rejected", "cancelled"].includes(b.status));
  const spent = list.reduce((s, b) => s + (["rejected"].includes(b.status) || (b.status === "cancelled" && !b.refund) ? 0 : (b.total || 0) + (b.returnInfo?.charges || 0) - (b.refund?.amount || 0)), 0);
  const days = valid.reduce((s, b) => s + (b.days || 0), 0);
  app.innerHTML = `<div class="wrap">
    <div class="section" style="padding-top:18px">
      <div class="row between"><div><h2>Hi, ${esc((S.user.name || S.profile?.name || "there").split(" ")[0])}</h2><p class="sub">${esc(S.user.phone ? "+91 " + S.user.phone : S.user.email)}</p></div><button class="pill-btn" id="out">Sign out</button></div>
    </div>
    <div class="stats mt12">
      <div class="stat"><small>Bookings</small><b>${valid.length}</b></div>
      <div class="stat"><small>Days played</small><b>${days}</b></div>
      <div class="stat"><small>Total spent</small><b>${inr(spent)}</b></div>
    </div>
    <a class="btn mt16" href="#/book">${ic("plus")} New booking</a>
    <div class="section"><h2 style="font-size:17px">Your bookings</h2>
    ${list.length ? list.map(b => `<a class="bk" href="javascript:void 0" data-id="${b.id}">
        <div class="row between"><span class="t">${esc(b.bundleName)}</span><span class="st ${STATUS[b.status]?.cls}">${STATUS[b.status]?.label || b.status}</span></div>
        <div class="m">${fmtDate(b.start)} → ${fmtDate(b.end)} · ${b.days} day${b.days > 1 ? "s" : ""} · ${inr(b.total)}</div>
        <div class="tiny dim mt8">ID ${b.id}</div></a>`).join("") : `<p class="muted mt12">No bookings yet.</p>`}
    </div><div style="height:40px"></div></div>`;
  enterOnce();
  $("#out").onclick = async () => { await S.store.signOut(); location.hash = "#/"; };
  $$(".bk[data-id]").forEach(a => a.onclick = () => bookingSheet(list.find(x => x.id === a.dataset.id)));
}

function bookingSheet(b) {
  const st = S.settings, s = STATUS[b.status] || {};
  const r = b.returnInfo;
  openSheet(`<h2>${esc(b.bundleName)}</h2><span class="st ${s.cls}">${s.label}</span>
    <div class="card mt12">
      <div class="line"><span class="muted">Booking ID</span><b>${b.id}</b></div>
      <div class="line"><span class="muted">Pickup</span><span>${fmtDateLong(b.start)}</span></div>
      <div class="line"><span class="muted">Return by</span><span>${fmtDateLong(b.end)}</span></div>
      <div class="line"><span class="muted">Days</span><span>${b.days}</span></div>
      ${b.discount ? `<div class="line"><span class="muted">Coupon ${esc(b.couponCode)}</span><span class="green">− ${inr(b.discount)}</span></div>` : ""}
      <div class="line total"><span>Paid</span><span>${inr(b.total)}</span></div>
      ${r && r.charges ? `<div class="line"><span class="muted">Late / damage charges</span><span>${inr(r.charges)}</span></div>` : ""}
      ${b.refund && b.refund.amount ? `<div class="line"><span class="muted">Refunded${b.refund.mode ? " by " + esc(b.refund.mode) : ""}</span><span class="green">${inr(b.refund.amount)}</span></div>` : ""}
    </div>
    ${b.adminNote ? `<div class="notice blue mt12">${esc(b.adminNote)}</div>` : ""}
    ${["confirmed", "payment_submitted"].includes(b.status) ? `<div class="card"><h3>${ic("pin")} Pickup</h3><p class="small">${esc(st.pickupAddress)}</p></div>` : ""}
    ${st.whatsapp ? `<a class="btn ghost mt12" target="_blank" rel="noopener" href="${waLink(st.whatsapp, `Hi, about my booking ${b.id}`)}">Need help? WhatsApp us</a>` : ""}`);
}

// ---------------- TERMS ----------------
function pageTerms() {
  const st = S.settings;
  app.innerHTML = `<div class="wrap"><div class="section" style="padding-top:18px"><h2>Terms and conditions</h2></div>
    <div class="card mt12"><ol style="padding-left:18px;font-size:14.5px">${st.terms.map(t => `<li style="margin-bottom:8px">${esc(t)}</li>`).join("")}</ol></div>
    <div class="card"><h3>Damage price list</h3><table class="dmg">${st.damageCharges.map(x => `<tr><td>${esc(x.item)}</td><td>${/^\d+$/.test(x.price) ? inr(x.price) : esc(x.price)}</td></tr>`).join("")}</table></div>
    <div class="card"><h3>Late return fees</h3>${activeBundles().map(b => `<div class="line"><span>${esc(b.name)}</span><b>${inr(b.lateFeePerDay)}/day</b></div>`).join("")}</div>
    <a class="btn mt16" href="#/book">Book now</a><div style="height:40px"></div></div>`;
  enterOnce();
}
