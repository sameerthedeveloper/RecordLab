import { randomInt } from "node:crypto";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { DEFAULT_BILLING_CONFIG, PLANS, planInfo, sanitizeBillingConfig, type BillingConfig, type PlanId } from "../billingShared";
import { getAdminDb } from "./firebaseAdmin";
import { fetchOrder, type RazorpayOrder } from "./razorpay";
import { entitlementEnd, grantPlan } from "./revenuecat";

export const isPlan = (v: unknown): v is PlanId => PLANS.some((p) => p.id === v);

/** The admin's on/off switch, read with the Admin SDK. Missing document: the defaults. */
export async function readBillingConfig(): Promise<BillingConfig> {
  const db = getAdminDb();
  if (!db) return DEFAULT_BILLING_CONFIG;
  const snap = await db.doc("config/billing").get();
  return snap.exists ? sanitizeBillingConfig(snap.data()) : DEFAULT_BILLING_CONFIG;
}

export const amountFor = (plan: PlanId) => planInfo(plan).paise;

/** Adds `days` of `plan` in RevenueCat: from its current end if still running, else from now (renewals stack, never overlap). */
async function extendPlan(uid: string, plan: PlanId, days: number): Promise<Date> {
  const current = await entitlementEnd(uid, plan);
  const from = current && current.getTime() > Date.now() ? current : new Date();
  const expiresAt = new Date(Math.min(from.getTime() + days * 86_400_000, 8.64e15));
  await grantPlan(uid, plan, expiresAt);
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
 * Turns a paid Razorpay order into plan time in RevenueCat. Safe to call twice for the same payment (the browser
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
    const expiresAt = await extendPlan(uid, plan, planInfo(plan).days);
    await payRef.update({ status: "done", expiresAt: Timestamp.fromDate(expiresAt) });
    await db.doc(`subscriptions/${uid}`).set(
      { plan, expiresAt: Timestamp.fromDate(expiresAt), source: "razorpay", lastPaymentId: paymentId, updatedAt: FieldValue.serverTimestamp() },
      { merge: true }
    );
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
 * code's days of Pro in RevenueCat. If that grant fails, the code is released again.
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
    return Number(d.days);
  });
  try {
    const expiresAt = await extendPlan(uid, "pro", days);
    await db.doc(`subscriptions/${uid}`).set(
      { plan: "pro", expiresAt: Timestamp.fromDate(expiresAt), source: "promo", lastPromoCode: code, updatedAt: FieldValue.serverTimestamp() },
      { merge: true }
    );
    return { plan: "pro", expiresAt };
  } catch (e) {
    await codeRef.update({ redeemedAt: FieldValue.delete(), redeemedBy: FieldValue.delete() }).catch(() => {});
    throw e;
  }
}
