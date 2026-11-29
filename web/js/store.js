// Data layer. Same functions in two flavours:
//  - Firebase (live)      when config.js has your Firebase keys
//  - Demo (this browser)  otherwise, so the whole flow can be tried out
import { FIREBASE_CONFIG, DEMO_MODE, PHONE_EMAIL_DOMAIN, DEFAULT_SETTINGS } from "./config.js";
import { rangeDays, today, normPhone } from "./util.js";

const clone = o => JSON.parse(JSON.stringify(o));
export function mergeSettings(s) {
  const d = clone(DEFAULT_SETTINGS);
  if (!s) return d;
  return { ...d, ...s, bundles: s.bundles || d.bundles, formFields: s.formFields || d.formFields, terms: s.terms || d.terms, faqs: s.faqs || d.faqs, damageCharges: s.damageCharges || d.damageCharges };
}
const phoneToEmail = p => `${normPhone(p)}@${PHONE_EMAIL_DOMAIN}`;
const emailToPhone = e => (e && e.endsWith("@" + PHONE_EMAIL_DOMAIN)) ? e.split("@")[0] : "";

let _store;
export async function getStore() {
  if (_store) return _store;
  _store = DEMO_MODE ? demoStore() : await firebaseStore();
  return _store;
}

// =============================================================
//  DEMO STORE (localStorage)
// =============================================================
function demoStore() {
  const mem = {};
  const ls = {
    get(k, def) { try { const v = localStorage.getItem("cg_" + k); return v ? JSON.parse(v) : def; } catch { return mem[k] ?? def; } },
    set(k, v) { try { localStorage.setItem("cg_" + k, JSON.stringify(v)); } catch { mem[k] = v; } }
  };
  const subs = new Set();
  const notify = () => subs.forEach(fn => fn());
  window.addEventListener("storage", notify);
  const authSubs = new Set();
  const session = () => ls.get("session", null);
  const setSession = u => { ls.set("session", u); authSubs.forEach(fn => fn(u)); };
  const tbl = n => ls.get(n, {});
  const put = (n, id, v) => { const t = tbl(n); t[id] = v; ls.set(n, t); };
  let uidN = 0;
  const newId = () => Date.now().toString(36) + (uidN++) + Math.random().toString(36).slice(2, 6);

  return {
    demo: true,
    onAuth(cb) { authSubs.add(cb); setTimeout(() => cb(session()), 0); },
    currentUser: () => session(),
    async signInGoogle() {
      const u = { uid: "demo-google", name: "Demo Google User", email: "demo.user@gmail.com", phone: "" };
      setSession(u); return u;
    },
    async signUpPhone(phone, password, name) {
      const acc = ls.get("accounts", {});
      const p = normPhone(phone);
      if (acc[p]) throw new Error("This mobile number already has an account. Please sign in.");
      if ((password || "").length < 6) throw new Error("Password must be at least 6 characters");
      acc[p] = { password, uid: "demo-" + p, name }; ls.set("accounts", acc);
      const u = { uid: acc[p].uid, name, email: "", phone: p }; setSession(u); return u;
    },
    async signInPhone(phone, password) {
      const acc = ls.get("accounts", {})[normPhone(phone)];
      if (!acc || acc.password !== password) throw new Error("Wrong mobile number or password");
      const u = { uid: acc.uid, name: acc.name, email: "", phone: normPhone(phone) }; setSession(u); return u;
    },
    async signOut() { setSession(null); },
    async isAdmin() { return true; },

    async getSettings() { return mergeSettings(ls.get("settings", null)); },
    async saveSettings(s) { ls.set("settings", s); notify(); },
    async getLocks() { const l = tbl("locks"); const t = today(); return Object.values(l).filter(x => x.date >= t); },
    async getCoupon(code) { return tbl("coupons")[String(code).toUpperCase()] || null; },
    async getProfile(uid) { return tbl("users")[uid] || null; },
    async myBookings(uid) { return Object.values(tbl("bookings")).filter(b => b.uid === uid).sort((a, b) => b.createdAt - a.createdAt); },
    async getUpload(id) { return tbl("uploads")[id]?.data || ""; },
    async getPublicImage(id) { return tbl("pubimg")[id] || ""; },

    async createBooking({ booking, files, paymentImage, couponCode, profile }) {
      const locks = tbl("locks");
      const days = rangeDays(booking.start, booking.end);
      if (days.some(d => locks[d])) throw new Error("DATES_TAKEN");
      const fileIds = {};
      for (const [k, data] of Object.entries(files || {})) {
        if (String(data).startsWith("upload:")) { fileIds[k] = data.slice(7); continue; }
        const id = newId(); put("uploads", id, { uid: booking.uid, data }); fileIds[k] = id;
      }
      const payId = newId(); put("uploads", payId, { uid: booking.uid, data: paymentImage });
      const b = { ...booking, files: fileIds, paymentUpload: payId };
      put("bookings", b.id, b);
      days.forEach(d => { locks[d] = { date: d, bookingId: b.id, uid: b.uid }; });
      ls.set("locks", locks);
      if (couponCode) { const c = tbl("coupons"); if (c[couponCode]) { c[couponCode].usedCount = (c[couponCode].usedCount || 0) + 1; ls.set("coupons", c); } }
      const users = tbl("users"); users[b.uid] = { ...(users[b.uid] || { createdAt: Date.now() }), ...profile, files: fileIds, uid: b.uid, lastBookingAt: Date.now() }; ls.set("users", users);
      notify();
      return b;
    },

    // ---- admin ----
    watchBookings(cb) { const fn = () => cb(Object.values(tbl("bookings"))); subs.add(fn); fn(); return () => subs.delete(fn); },
    async updateBooking(id, patch) { const t = tbl("bookings"); t[id] = { ...t[id], ...patch, updatedAt: Date.now() }; ls.set("bookings", t); notify(); },
    async adminCreateBooking(b) {
      const locks = tbl("locks"); const days = rangeDays(b.start, b.end);
      if (days.some(d => locks[d])) throw new Error("DATES_TAKEN");
      put("bookings", b.id, b); days.forEach(d => { locks[d] = { date: d, bookingId: b.id, uid: b.uid || "" }; }); ls.set("locks", locks); notify();
    },
    async addLocks(bookingId, dates) {
      const locks = tbl("locks"); if (dates.some(d => locks[d] && locks[d].bookingId !== bookingId)) throw new Error("DATES_TAKEN");
      dates.forEach(d => { locks[d] = { date: d, bookingId, uid: "" }; }); ls.set("locks", locks); notify();
    },
    async releaseLocks(bookingId, dates) {
      const locks = tbl("locks"); dates.forEach(d => { if (locks[d]?.bookingId === bookingId) delete locks[d]; }); ls.set("locks", locks); notify();
    },
    async listUsers() { return Object.values(tbl("users")); },
    async listCoupons() { return Object.values(tbl("coupons")); },
    async saveCoupon(c) { put("coupons", c.code, c); notify(); },
    async deleteCoupon(code) { const t = tbl("coupons"); delete t[code]; ls.set("coupons", t); notify(); },
    async savePublicImage(data) { const id = newId(); put("pubimg", id, data); return "img:" + id; },
    async resetDemo() { ["settings", "bookings", "locks", "users", "coupons", "uploads", "pubimg", "accounts", "session"].forEach(k => { try { localStorage.removeItem("cg_" + k); } catch { } delete mem[k]; }); }
  };
}

// =============================================================
//  FIREBASE STORE
// =============================================================
async function firebaseStore() {
  const V = "10.12.2";
  const [{ initializeApp }, A, F] = await Promise.all([
    import(`https://www.gstatic.com/firebasejs/${V}/firebase-app.js`),
    import(`https://www.gstatic.com/firebasejs/${V}/firebase-auth.js`),
    import(`https://www.gstatic.com/firebasejs/${V}/firebase-firestore.js`)
  ]);
  const app = initializeApp(FIREBASE_CONFIG);
  const auth = A.getAuth(app);
  const db = F.getFirestore(app);
  const { doc, getDoc, setDoc, getDocs, collection, query, where, writeBatch, updateDoc, deleteDoc, onSnapshot, increment, addDoc } = F;
  A.getRedirectResult(auth).catch(() => { });

  const mapUser = u => u ? { uid: u.uid, name: u.displayName || "", email: emailToPhone(u.email) ? "" : (u.email || ""), phone: emailToPhone(u.email) || (u.phoneNumber || "") } : null;
  const friendly = e => {
    const c = e?.code || "";
    if (c.includes("email-already-in-use")) return new Error("This mobile number already has an account. Please sign in.");
    if (c.includes("invalid-credential") || c.includes("wrong-password") || c.includes("user-not-found")) return new Error("Wrong mobile number or password");
    if (c.includes("weak-password")) return new Error("Password must be at least 6 characters");
    if (c.includes("too-many-requests")) return new Error("Too many attempts. Try again in a few minutes.");
    if (c.includes("popup-closed")) return new Error("Sign-in was cancelled");
    return e instanceof Error ? e : new Error(String(e));
  };

  return {
    demo: false,
    onAuth(cb) { A.onAuthStateChanged(auth, u => cb(mapUser(u))); },
    currentUser: () => mapUser(auth.currentUser),
    async signInGoogle() {
      const p = new A.GoogleAuthProvider();
      try { return mapUser((await A.signInWithPopup(auth, p)).user); }
      catch (e) {
        if (String(e.code).match(/popup-blocked|operation-not-supported|web-storage/)) { await A.signInWithRedirect(auth, p); return null; }
        throw friendly(e);
      }
    },
    async signUpPhone(phone, password, name) {
      try {
        const cred = await A.createUserWithEmailAndPassword(auth, phoneToEmail(phone), password);
        await A.updateProfile(cred.user, { displayName: name });
        return { ...mapUser(cred.user), name };
      } catch (e) { throw friendly(e); }
    },
    async signInPhone(phone, password) {
      try { return mapUser((await A.signInWithEmailAndPassword(auth, phoneToEmail(phone), password)).user); }
      catch (e) { throw friendly(e); }
    },
    async signOut() { await A.signOut(auth); },
    async isAdmin(uid) { try { return (await getDoc(doc(db, "admins", uid))).exists(); } catch { return false; } },

    async getSettings() { const s = await getDoc(doc(db, "settings", "main")); return mergeSettings(s.exists() ? s.data() : null); },
    async saveSettings(s) { await setDoc(doc(db, "settings", "main"), s); },
    async getLocks() { const q = query(collection(db, "locks"), where("date", ">=", today())); return (await getDocs(q)).docs.map(d => d.data()); },
    async getCoupon(code) { try { const s = await getDoc(doc(db, "coupons", String(code).toUpperCase())); return s.exists() ? s.data() : null; } catch { return null; } },
    async getProfile(uid) { const s = await getDoc(doc(db, "users", uid)); return s.exists() ? s.data() : null; },
    async myBookings(uid) { const q = query(collection(db, "bookings"), where("uid", "==", uid)); return (await getDocs(q)).docs.map(d => d.data()).sort((a, b) => b.createdAt - a.createdAt); },
    async getUpload(id) { const s = await getDoc(doc(db, "uploads", id)); return s.exists() ? s.data().data : ""; },
    async getPublicImage(id) { const s = await getDoc(doc(db, "publicImages", id)); return s.exists() ? s.data().data : ""; },

    async createBooking({ booking, files, paymentImage, couponCode, profile }) {
      const uid = booking.uid;
      const fileIds = {};
      for (const [k, data] of Object.entries(files || {})) {
        if (String(data).startsWith("upload:")) { fileIds[k] = data.slice(7); continue; }
        const r = await addDoc(collection(db, "uploads"), { uid, kind: k, data, createdAt: Date.now() }); fileIds[k] = r.id;
      }
      const pay = await addDoc(collection(db, "uploads"), { uid, kind: "payment", data: paymentImage, createdAt: Date.now() });
      const b = { ...booking, files: fileIds, paymentUpload: pay.id };
      const batch = writeBatch(db);
      batch.set(doc(db, "bookings", b.id), b);
      rangeDays(b.start, b.end).forEach(d => batch.set(doc(db, "locks", d), { date: d, bookingId: b.id, uid }));
      if (couponCode) batch.update(doc(db, "coupons", couponCode), { usedCount: increment(1) });
      batch.set(doc(db, "users", uid), { ...profile, files: fileIds, uid, lastBookingAt: Date.now() }, { merge: true });
      try { await batch.commit(); }
      catch (e) { if (String(e.code).includes("permission")) throw new Error("DATES_TAKEN"); throw e; }
      return b;
    },

    // ---- admin ----
    watchBookings(cb) { return onSnapshot(collection(db, "bookings"), s => cb(s.docs.map(d => d.data()))); },
    async updateBooking(id, patch) { await updateDoc(doc(db, "bookings", id), { ...patch, updatedAt: Date.now() }); },
    async adminCreateBooking(b) {
      const days = rangeDays(b.start, b.end);
      for (const d of days) { const s = await getDoc(doc(db, "locks", d)); if (s.exists()) throw new Error("DATES_TAKEN"); }
      const batch = writeBatch(db);
      batch.set(doc(db, "bookings", b.id), b);
      days.forEach(d => batch.set(doc(db, "locks", d), { date: d, bookingId: b.id, uid: b.uid || "" }));
      await batch.commit();
    },
    async addLocks(bookingId, dates) {
      for (const d of dates) { const s = await getDoc(doc(db, "locks", d)); if (s.exists() && s.data().bookingId !== bookingId) throw new Error("DATES_TAKEN"); }
      const batch = writeBatch(db); dates.forEach(d => batch.set(doc(db, "locks", d), { date: d, bookingId, uid: "" })); await batch.commit();
    },
    async releaseLocks(bookingId, dates) {
      for (const d of dates) { const ref = doc(db, "locks", d); const s = await getDoc(ref); if (s.exists() && s.data().bookingId === bookingId) await deleteDoc(ref); }
    },
    async listUsers() { return (await getDocs(collection(db, "users"))).docs.map(d => d.data()); },
    async listCoupons() { return (await getDocs(collection(db, "coupons"))).docs.map(d => d.data()); },
    async saveCoupon(c) { await setDoc(doc(db, "coupons", c.code), c); },
    async deleteCoupon(code) { await deleteDoc(doc(db, "coupons", code)); },
    async savePublicImage(data) { const r = await addDoc(collection(db, "publicImages"), { data, createdAt: Date.now() }); return "img:" + r.id; },
    async resetDemo() { }
  };
}

// Images can be a normal URL or "img:<id>" (uploaded from the admin app)
const imgCache = {};
export async function resolveImg(ref) {
  if (!ref) return "";
  if (!ref.startsWith("img:")) return ref;
  if (imgCache[ref]) return imgCache[ref];
  const s = await getStore();
  imgCache[ref] = await s.getPublicImage(ref.slice(4));
  return imgCache[ref];
}
// Fill every <img data-ref="..."> on the page
export async function hydrateImages(root = document) {
  const els = [...root.querySelectorAll("img[data-ref]")];
  await Promise.all(els.map(async el => { const r = el.dataset.ref; if (!r) return; const src = await resolveImg(r); if (src) { el.src = src; el.classList.add("loaded"); } }));
}
