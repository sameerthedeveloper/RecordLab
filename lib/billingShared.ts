/**
 * Paid plans, shared by the browser and the server. The same two plans are sold in the iOS app (Apple, through
 * RevenueCat) and on the web (Razorpay); either way the plan lands as a RevenueCat entitlement on the person's
 * Firebase uid, so it works on every device they sign in on. Keep these numbers in step with
 * ios/RecordLab/Services/SubscriptionStore.swift and the App Store Connect prices.
 *
 * The admin's on/off switch lives at config/billing (readable by every signed-in user, writable by admins).
 */
export type PlanId = "basic" | "pro";
export type PlanLevel = "free" | PlanId;

/** Paid plans are wired into the app. While false, no new order, promo code or redemption is accepted. */
export const BILLING_WIRED: boolean = true;

/** Records a free account can keep in the cloud. */
export const FREE_LIMIT = 15;

export interface PlanInfo {
  id: PlanId;
  name: string;
  /** Records it holds; null is unlimited. */
  limit: number | null;
  /** Web price in paise (₹1 = 100 paise), the unit Razorpay uses. */
  paise: number;
  /** How long one web payment lasts. */
  days: number;
  /** The RevenueCat entitlement it unlocks (lookup key / id). */
  entitlement: { key: string; id: string };
  blurb: string;
}

export const PLANS: PlanInfo[] = [
  {
    id: "basic",
    name: "Basic",
    limit: 100,
    paise: 5000,
    days: 30,
    entitlement: { key: "basic", id: "entl9ff59c3495" },
    blurb: "Up to 100 records. Enough for a few semesters of labs.",
  },
  {
    id: "pro",
    name: "Pro",
    limit: null,
    paise: 10000,
    days: 30,
    entitlement: { key: "pro", id: "entld08b6b0859" },
    blurb: "Unlimited records, for every lab you'll ever write.",
  },
];

export const planInfo = (id: PlanId) => PLANS.find((p) => p.id === id)!;

/** Records the level can keep; null is unlimited. */
export const limitOf = (level: PlanLevel) => (level === "free" ? FREE_LIMIT : planInfo(level).limit);

export const levelName = (level: PlanLevel) => (level === "free" ? "Free" : planInfo(level).name);

export const rank = (level: PlanLevel) => (level === "pro" ? 2 : level === "basic" ? 1 : 0);

export interface BillingConfig {
  /** Master switch. Off: everything is free and nothing is limited. */
  enabled: boolean;
}

export const DEFAULT_BILLING_CONFIG: BillingConfig = { enabled: true };

/** A lifetime plan ends here: the last moment Firestore can store, shown as "Lifetime" everywhere. */
export const LIFETIME_END = new Date(Date.UTC(9999, 11, 31));

/** True for a plan that never ends (its end date is centuries away). */
export const isLifetime = (end: Date | null | undefined): boolean => !!end && end.getUTCFullYear() >= 2100;

export const formatInr = (paise: number) => `₹${(paise / 100).toLocaleString("en-IN", { maximumFractionDigits: 2 })}`;

/** Anything stored (or sent) becomes a safe config: unknown values fall back to the defaults. */
export function sanitizeBillingConfig(raw: Record<string, unknown> | null | undefined): BillingConfig {
  return { enabled: typeof raw?.enabled === "boolean" ? raw.enabled : DEFAULT_BILLING_CONFIG.enabled };
}

/** What a signed-in person is on right now. */
export interface Subscription {
  plan: PlanId;
  expiresAt: Date | null;
  /** Bought through the App Store; managed in the Apple ID settings, not here. */
  store: "app_store" | "web" | "other";
}
