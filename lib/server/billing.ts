import { randomInt } from "node:crypto";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { DEFAULT_BILLING_CONFIG, LIFETIME_END, PLANS, planInfo, rank, sanitizeBillingConfig, type BillingConfig, type PlanId, type Subscription } from "../billingShared";
import { getAdminDb } from "./firebaseAdmin";
import { fetchOrder, type RazorpayOrder } from "./razorpay";
import { grantPlan, revenueCatConfigured } from "./revenuecat";

export const isPlan = (v: unknown): v is PlanId => PLANS.some((p) => p.id === v);

/** The admin's on/off switch, read with the Admin SDK. Missing document: the defaults. */
export async function readBillingConfig(): Promise<BillingConfig> {
  const db = getAdminDb();
  if (!db) return DEFAULT_BILLING_CONFIG;
  const snap = await db.doc("config/billing").get();
  return snap.exists ? sanitizeBillingConfig(snap.data()) : DEFAULT_BILLING_CONFIG;
}

export const amountFor = (plan: PlanId) => planInfo(plan).paise;

type Ends = Partial<Record<PlanId, Date>>;

/** When each plan ends for `uid`, from subscriptions/<uid>. Older docs only hold the single plan + expiresAt. */
async function planEnds(uid: string): Promise<Ends> {
  const db = getAdminDb();
  if (!db) throw new Error("admin_sdk_missing");
  const d = (await db.doc(`subscriptions/${uid}`).get()).data();
  if (!d) return {};
  const ends: Ends = {};
  const raw = (d.ends ?? {}) as Record<string, Timestamp | undefined>;
  for (const p of PLANS) if (raw[p.id]) ends[p.id] = raw[p.id]!.toDate();
  if (isPlan(d.plan) && d.expiresAt && !ends[d.plan]) ends[d.plan] = (d.expiresAt as Timestamp).toDate();
  return ends;
}

/** The best plan still running among `ends`, or null. */
function bestRunning(ends: Ends): { plan: PlanId; expiresAt: Date } | null {
  const now = Date.now();
  let best: { plan: PlanId; expiresAt: Date } | null = null;
  for (const p of PLANS) {
    const end = ends[p.id];
    if (end && end.getTime() > now && (!best || rank(p.id) > rank(best.plan))) best = { plan: p.id, expiresAt: end };
  }
  return best;
}

/**
 * The person's plan right now. Firestore (subscriptions/<uid>, written only by this server) is the source of
 * truth; RevenueCat only gets a copy for analytics.
 */
export async function readSubscription(uid: string): Promise<Subscription | null> {
  const best = bestRunning(await planEnds(uid));
  return best ? { ...best, store: "web" } : null;
}

/** Copies a grant to RevenueCat for analytics. Never fails the payment: errors are only logged. */
async function mirrorToRevenueCat(uid: string, plan: PlanId, expiresAt: Date): Promise<void> {
  if (!revenueCatConfigured()) return;
  try {
    // RevenueCat takes ordinary dates: a lifetime plan is copied as "until 2100".
    await grantPlan(uid, plan, new Date(Math.min(expiresAt.getTime(), Date.UTC(2100, 0, 1))));
  } catch (e) {
    console.warn("RevenueCat mirror skipped:", e instanceof Error ? e.message : e);
  }
}

/**
 * Adds `days` of `plan` (null: for life): from its current end if still running, else from now (renewals stack, never
 * overlap). Writes subscriptions/<uid> (the source of truth), then mirrors to RevenueCat.
 */
async function extendPlan(uid: string, plan: PlanId, days: number | null, extra: Record<string, unknown>): Promise<Date> {
  const db = getAdminDb();
  if (!db) throw new Error("admin_sdk_missing");
  const ends = await planEnds(uid);
  const current = ends[plan];
  const from = current && current.getTime() > Date.now() ? current : new Date();
  const expiresAt = days === null ? LIFETIME_END : new Date(Math.min(from.getTime() + days * 86_400_000, LIFETIME_END.getTime()));
  ends[plan] = expiresAt;
  const best = bestRunning(ends) ?? { plan, expiresAt };
  const endsTs: Record<string, Timestamp> = {};
  for (const [k, v] of Object.entries(ends)) if (v) endsTs[k] = Timestamp.fromDate(v);
  await db.doc(`subscriptions/${uid}`).set(
    { ...extra, plan: best.plan, expiresAt: Timestamp.fromDate(best.expiresAt), ends: endsTs, updatedAt: FieldValue.serverTimestamp() },
    { merge: true }
  );
  await mirrorToRevenueCat(uid, plan, expiresAt);
  return expiresAt;
}

/** Waits for another request that is already crediting this payment, then returns its result. */
async function awaitClaim(ref: FirebaseFirestore.DocumentReference): Promise<{ plan: PlanId; expiresAt: Date } | null> {
  for (let i = 0; i < 8; i++) {
    const d = (await ref.get()).data();
    if (!d) return null;
    if (d.status === "done") return { plan: d.plan as PlanId, expiresAt: (d.expiresAt as Timestamp).toDate() };
    await new Promise((r) => setTimeout(r, 750));
  }
  return null;
}

/**
 * Turns a paid Razorpay order into plan time. Safe to call twice for the same payment (the browser
 * confirming and the webhook arriving both do): the first caller claims payments/<id> in a transaction and does
 * the grant; a second caller waits for that result instead of granting again. If the grant fails the claim is
 * released, so the webhook's retry can finish the job.
 */
export async function activateOrder(orderId: string, paymentId: string): Promise<{ uid: string; plan: PlanId; expiresAt: Date; fresh: boolean }> {
  const db = getAdminDb();
  if (!db) throw new Error("admin_sdk_missing");

  const order: RazorpayOrder = await fetchOrder(orderId);
  const notes = (Array.isArray(order.notes) ? {} : order.notes) as Record<string, string>;
  const uid = notes.uid;
  const plan = notes.plan;
  if (order.status !== "paid" || !uid || !isPlan(plan)) throw new Error("order_not_paid");

  const payRef = db.doc(`payments/${paymentId}`);
  const claimed = await db.runTransaction(async (tx) => {
    if ((await tx.get(payRef)).exists) return false;
    tx.create(payRef, { uid, plan, orderId, amount: order.amount_paid, status: "pending", paidAt: FieldValue.serverTimestamp() });
    return true;
  });
  if (!claimed) {
    const done = await awaitClaim(payRef);
    if (!done) throw new Error("processing");
    return { uid, ...done, fresh: false };
  }

  try {
    const expiresAt = await extendPlan(uid, plan, planInfo(plan).days, { source: "razorpay", lastPaymentId: paymentId });
    await payRef.update({ status: "done", expiresAt: Timestamp.fromDate(expiresAt) });
    return { uid, plan, expiresAt, fresh: true };
  } catch (e) {
    await payRef.delete().catch(() => {});
    throw e;
  }
}

/* ---------------------------------------------------------- promo codes */

const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I

/** A code as people type it ("rl k7qd m2xp", "RLK7QDM2XP") becomes the stored form "RL-K7QD-M2XP". */
export function normalizeCode(raw: string): string {
  const c = raw.toUpperCase().replace(/[^A-Z0-9]/g, "");
  const body = c.startsWith("RL") ? c.slice(2) : c;
  return body.length === 8 ? `RL-${body.slice(0, 4)}-${body.slice(4)}` : "";
}

export function newCode(): string {
  const pick = () => CODE_ALPHABET[randomInt(CODE_ALPHABET.length)];
  const part = () => Array.from({ length: 4 }, pick).join("");
  return `RL-${part()}-${part()}`;
}

/**
 * Redeems an admin-issued promo code: it must exist, be unused, still inside its redeem-by date, and have been
 * issued to the caller's own email address. Marks it used in a transaction (so it works once), then adds the
 * code's days of Pro. If that grant fails, the code is released again.
 */
export async function redeemPromo(code: string, uid: string, email: string | null): Promise<{ plan: PlanId; expiresAt: Date }> {
  const db = getAdminDb();
  if (!db) throw new Error("admin_sdk_missing");
  const codeRef = db.doc(`promoCodes/${code}`);
  const days = await db.runTransaction(async (tx) => {
    const d = (await tx.get(codeRef)).data();
    if (!d) throw new Error("not_found");
    if (d.redeemedAt) throw new Error("used");
    if ((d.codeExpiresAt as Timestamp).toDate().getTime() < Date.now()) throw new Error("expired");
    if (!email || String(d.email).toLowerCase() !== email.toLowerCase()) throw new Error("wrong_email");
    tx.update(codeRef, { redeemedAt: FieldValue.serverTimestamp(), redeemedBy: uid });
    return d.lifetime === true ? null : Number(d.days);
  });
  try {
    const expiresAt = await extendPlan(uid, "pro", days, { source: "promo", lastPromoCode: code });
    return { plan: "pro", expiresAt };
  } catch (e) {
    await codeRef.update({ redeemedAt: FieldValue.delete(), redeemedBy: FieldValue.delete() }).catch(() => {});
    throw e;
  }
}
