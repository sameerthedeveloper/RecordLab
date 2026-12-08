"use client";

import { useEffect, useState } from "react";
import { collection, doc, getCountFromServer, getDoc, onSnapshot, query, serverTimestamp, setDoc, where } from "firebase/firestore";
import { useAuthUser } from "./authService";
import { DEFAULT_BILLING_CONFIG, FREE_LIMIT, limitOf, planInfo, sanitizeBillingConfig, type BillingConfig, type PlanId, type PlanLevel, type Subscription } from "./billingShared";
import { getDb, getFirebaseAuth } from "./firebaseConfig";
import { readWebPlan, revenueCatWebEnabled } from "./revenuecatWeb";

const configRef = () => doc(getDb(), "config", "billing");

/** Thrown when an account is full. The editor catches this one to open the upgrade sheet. */
export class RecordLimitError extends Error {
  constructor(
    public limit: number,
    public level: PlanLevel
  ) {
    super(level === "free" ? `The free plan keeps ${limit} records. Pick a plan to save more.` : `Basic keeps ${limit} records. Move to Pro to save more.`);
  }
}

/** The admin's on/off switch (null until the first read). Unreadable: the default. */
export function useBillingConfig(): BillingConfig | null {
  const [cfg, setCfg] = useState<BillingConfig | null>(null);
  useEffect(
    () =>
      onSnapshot(
        configRef(),
        (snap) => setCfg(snap.exists() ? sanitizeBillingConfig(snap.data()) : DEFAULT_BILLING_CONFIG),
        () => setCfg(DEFAULT_BILLING_CONFIG)
      ),
    []
  );
  return cfg;
}

/** Admins only (the rules refuse anyone else). */
export async function saveBillingConfig(next: BillingConfig, adminUid: string): Promise<void> {
  await setDoc(configRef(), { ...sanitizeBillingConfig({ ...next }), updatedBy: adminUid, updatedAt: serverTimestamp() });
}

/* ----------------------------------------------------------- plan status */

export interface PlanStatus {
  /** Plans switched on (server has RevenueCat and the admin switch is on). */
  enabled: boolean;
  sub: Subscription | null;
  /** RevenueCat couldn't be reached: treat as unknown, never block on it. */
  unknown?: boolean;
}

/** With the Web SDK: the plan straight from RevenueCat, the on/off switch from Firestore. */
async function fetchPlanFromRevenueCat(uid: string): Promise<PlanStatus> {
  const [cfg, sub] = await Promise.all([
    getDoc(configRef())
      .then((s) => (s.exists() ? sanitizeBillingConfig(s.data()) : DEFAULT_BILLING_CONFIG))
      .catch(() => DEFAULT_BILLING_CONFIG),
    readWebPlan(uid),
  ]);
  return { enabled: cfg.enabled, sub };
}

async function fetchPlan(): Promise<PlanStatus> {
  const user = getFirebaseAuth().currentUser;
  if (!user) return { enabled: false, sub: null };
  if (revenueCatWebEnabled) {
    try {
      return await fetchPlanFromRevenueCat(user.uid);
    } catch {
      // RevenueCat unreachable from the browser: ask the server instead.
    }
  }
  const res = await fetch("/api/billing/plan", { headers: { Authorization: `Bearer ${await user.getIdToken()}` }, cache: "no-store" });
  if (!res.ok) return { enabled: false, sub: null, unknown: true };
  const b = (await res.json()) as { enabled?: boolean; unknown?: boolean; plan?: { plan: PlanId; expiresAt: string | null; store: Subscription["store"] } | null };
  return {
    enabled: !!b.enabled,
    unknown: b.unknown,
    sub: b.plan ? { plan: b.plan.plan, expiresAt: b.plan.expiresAt ? new Date(b.plan.expiresAt) : null, store: b.plan.store } : null,
  };
}

// One shared copy per page, so every badge and panel agrees and the server is asked once.
let cache: { uid: string; at: number; value: PlanStatus } | null = null;
let inflight: Promise<PlanStatus> | null = null;
const listeners = new Set<() => void>();

/** The current plan. `fresh` skips the 60-second cache (after a purchase, or before blocking a save). */
export async function loadPlan(fresh = false): Promise<PlanStatus> {
  const uid = getFirebaseAuth().currentUser?.uid ?? "";
  if (!fresh && cache && cache.uid === uid && Date.now() - cache.at < 60_000) return cache.value;
  inflight ??= fetchPlan()
    .then((value) => {
      cache = { uid, at: Date.now(), value };
      listeners.forEach((l) => l());
      return value;
    })
    .finally(() => {
      inflight = null;
    });
  return inflight;
}

/** The signed-in person's plan status: undefined while loading. Re-reads when sign-in changes or after a purchase. */
export function usePlan(): PlanStatus | undefined {
  const user = useAuthUser();
  const [status, setStatus] = useState<PlanStatus | undefined>(undefined);
  useEffect(() => {
    let live = true;
    if (!user) {
      setStatus({ enabled: false, sub: null });
      return;
    }
    const read = () => loadPlan().then((s) => live && setStatus(s)).catch(() => live && setStatus({ enabled: false, sub: null, unknown: true }));
    listeners.add(read);
    void read();
    return () => {
      live = false;
      listeners.delete(read);
    };
  }, [user]);
  return status;
}

/** The signed-in person's paid plan: undefined while loading, null when they have none. */
export function useSubscription(): Subscription | null | undefined {
  const status = usePlan();
  return status === undefined ? undefined : status.sub;
}

/** Whether to show ads: not until the plan is known, and never for anyone on a paid plan. */
export function useShowAds(): boolean {
  return useSubscription() === null;
}

/** How many records the person has saved in the cloud. */
export async function countRecords(uid: string): Promise<number> {
  return (await getCountFromServer(query(collection(getDb(), "documents"), where("userId", "==", uid)))).data().count;
}

/**
 * Called before a NEW cloud record is created. Plans off, plan unknown, or unlimited: always fine. Otherwise
 * the record count must be under the plan's limit (Free 15, Basic 100). Browser-side check: it keeps honest
 * accounts honest, it is not a security boundary, because Firestore rules cannot count documents.
 */
export async function assertCanCreateRecord(uid: string): Promise<void> {
  let status: PlanStatus;
  try {
    status = await loadPlan(true);
  } catch {
    return; // can't tell: never block someone's work on a failed read
  }
  if (!status.enabled || status.unknown) return;
  const level: PlanLevel = status.sub?.plan ?? "free";
  const limit = limitOf(level);
  if (limit === null) return;
  try {
    if ((await countRecords(uid)) >= limit) throw new RecordLimitError(limit, level);
  } catch (e) {
    if (e instanceof RecordLimitError) throw e;
  }
}

export { FREE_LIMIT };

/* ------------------------------------------------------------- checkout */

interface RazorpayResponse {
  razorpay_order_id: string;
  razorpay_payment_id: string;
  razorpay_signature: string;
}
interface RazorpayCtor {
  new (options: Record<string, unknown>): { open: () => void; on: (event: string, cb: (r: { error?: { description?: string } }) => void) => void };
}

let scriptPromise: Promise<RazorpayCtor> | null = null;

function loadCheckout(): Promise<RazorpayCtor> {
  const w = window as unknown as { Razorpay?: RazorpayCtor };
  if (w.Razorpay) return Promise.resolve(w.Razorpay);
  scriptPromise ??= new Promise((resolve, reject) => {
    const s = document.createElement("script");
    s.src = "https://checkout.razorpay.com/v1/checkout.js";
    s.async = true;
    s.onload = () => (w.Razorpay ? resolve(w.Razorpay) : reject(new Error("checkout_missing")));
    s.onerror = () => {
      scriptPromise = null;
      reject(new Error("checkout_blocked"));
    };
    document.head.appendChild(s);
  });
  return scriptPromise;
}

export const CHECKOUT_MESSAGES: Record<string, string> = {
  sign_in: "Sign in first, then upgrade.",
  not_configured: "Payments aren't switched on yet. Please try again later.",
  processing: "Your payment went through and your plan is switching on. It shows up in a moment; don't pay again.",
  plans_off: "Paid plans aren't open right now.",
  checkout_blocked: "The payment window couldn't load. Check your connection or ad blocker and try again.",
  not_paid: "Razorpay hasn't confirmed this payment yet. If money left your account it will show up here within a few minutes.",
  provider_failed: "Razorpay didn't answer. Try again in a moment.",
  verify_failed: "Your payment went through but we couldn't confirm it yet. Don't pay again: your plan switches on within a few minutes.",
};

/** Resolves with the new end date once the payment is confirmed; rejects with a code from CHECKOUT_MESSAGES, or "dismissed" when the person closed the window. */
export async function startCheckout(plan: PlanId): Promise<Date> {
  const user = getFirebaseAuth().currentUser;
  if (!user) throw new Error("sign_in");
  const token = await user.getIdToken();
  const headers = { "Content-Type": "application/json", Authorization: `Bearer ${token}` };

  const orderRes = await fetch("/api/billing/order", { method: "POST", headers, body: JSON.stringify({ plan }) });
  const order = (await orderRes.json().catch(() => ({}))) as { keyId?: string; orderId?: string; amount?: number; currency?: string; error?: string };
  if (!orderRes.ok || !order.orderId) throw new Error(order.error ?? "provider_failed");

  const Razorpay = await loadCheckout();
  return new Promise<Date>((resolve, reject) => {
    const rzp = new Razorpay({
      key: order.keyId,
      order_id: order.orderId,
      amount: order.amount,
      currency: order.currency,
      name: "Record Lab",
      description: `${planInfo(plan).name}, ${planInfo(plan).days} days`,
      prefill: { email: user.email ?? "", name: user.displayName ?? "" },
      theme: { color: "#c2410c" },
      modal: { ondismiss: () => reject(new Error("dismissed")) },
      handler: async (r: RazorpayResponse) => {
        try {
          const res = await fetch("/api/billing/verify", {
            method: "POST",
            headers: { ...headers, Authorization: `Bearer ${await user.getIdToken()}` },
            body: JSON.stringify({ orderId: r.razorpay_order_id, paymentId: r.razorpay_payment_id, signature: r.razorpay_signature }),
          });
          const data = (await res.json().catch(() => ({}))) as { expiresAt?: string; error?: string };
          if (data.error === "processing") throw new Error("processing");
          if (!res.ok || !data.expiresAt) throw new Error(data.error === "not_paid" ? "not_paid" : "verify_failed");
          void loadPlan(true);
          resolve(new Date(data.expiresAt));
        } catch (e) {
          reject(e);
        }
      },
    });
    rzp.open();
  });
}
