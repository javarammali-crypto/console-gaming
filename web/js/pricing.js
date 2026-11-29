// Price rules
//  - Exact package days (1, 3, 7, 10) use the package price.
//  - Days in between use the per-day rate of the package just below,
//    e.g. 5 days = (3-day price ÷ 3) × 5.
//  - If "cap at next tier" is on, the price never goes above the next
//    package (so 6 days is never dearer than 7 days).

export function tierList(tiers) {
  return Object.keys(tiers || {}).map(Number).filter(k => k > 0 && Number(tiers[k]) > 0).sort((a, b) => a - b);
}

export function calcPrice(tiers, days, cap = true) {
  days = Number(days);
  const ks = tierList(tiers);
  if (!ks.length || !days || days < 1) return { total: 0, days, perDay: 0, rule: "none" };
  if (tiers[days] && Number(tiers[days]) > 0) {
    const total = Number(tiers[days]);
    return { total, days, perDay: total / days, rule: "package", base: days };
  }
  const below = ks.filter(k => k < days);
  const base = below.length ? below[below.length - 1] : ks[0];
  const perDay = Number(tiers[base]) / base;
  let total = Math.round(perDay * days);
  const next = ks.find(k => k > days);
  let capped = false;
  if (cap && next && Number(tiers[next]) < total) { total = Number(tiers[next]); capped = true; }
  return { total, days, perDay, rule: capped ? "capped" : "perday", base, next, capped };
}

export function priceNote(p) {
  if (p.rule === "package") return `${p.days}-day package`;
  if (p.rule === "capped") return `Capped at the ${p.next}-day package price`;
  if (p.rule === "perday") return `${p.days} × ₹${Math.round(p.perDay)}/day (${p.base}-day rate)`;
  return "";
}

// Returns { ok, discount, error }
export function applyCoupon(c, amount, { bundleId, days, today, userUses = 0 } = {}) {
  if (!c) return { ok: false, error: "Coupon not found" };
  if (!c.active) return { ok: false, error: "This coupon is not active" };
  if (c.validFrom && today < c.validFrom) return { ok: false, error: "This coupon is not valid yet" };
  if (c.validTo && today > c.validTo) return { ok: false, error: "This coupon has expired" };
  if (Number(c.usageLimit) > 0 && Number(c.usedCount || 0) >= Number(c.usageLimit)) return { ok: false, error: "This coupon has been fully used" };
  if (Number(c.perUserLimit) > 0 && userUses >= Number(c.perUserLimit)) return { ok: false, error: "You've already used this coupon" };
  if (Number(c.minAmount) > 0 && amount < Number(c.minAmount)) return { ok: false, error: `Valid on bookings above ₹${c.minAmount}` };
  if (Number(c.minDays) > 0 && days < Number(c.minDays)) return { ok: false, error: `Valid on bookings of ${c.minDays}+ days` };
  if (Array.isArray(c.bundles) && c.bundles.length && !c.bundles.includes(bundleId)) return { ok: false, error: "Not valid on this bundle" };
  let d = c.type === "percent" ? amount * Number(c.value) / 100 : Number(c.value);
  if (c.type === "percent" && Number(c.maxDiscount) > 0) d = Math.min(d, Number(c.maxDiscount));
  d = Math.round(Math.max(0, Math.min(d, amount)));
  return { ok: true, discount: d };
}
