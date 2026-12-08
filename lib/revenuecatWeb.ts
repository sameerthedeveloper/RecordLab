"use client";

import type { CustomerInfo, Purchases } from "@revenuecat/purchases-js";
import { PLANS, type Subscription } from "./billingShared";

/**
 * RevenueCat Web SDK: reads the signed-in person's plan straight from RevenueCat in the browser, the same
 * customer (Firebase uid) the iOS app and the Razorpay server grants use. Payments still go through Razorpay;
 * this only reads.
 *
 * NEXT_PUBLIC_REVENUECAT_WEB_KEY is a public key (Test Store `test_…` today, a Web Billing `rcb_…` once one
 * exists). Never a secret `sk_…` key. Unset: the page falls back to the server's /api/billing/plan.
 */
const WEB_KEY = process.env.NEXT_PUBLIC_REVENUECAT_WEB_KEY ?? "";

export const revenueCatWebEnabled = /^(test_|rcb_)/.test(WEB_KEY);

let instance: Promise<Purchases> | null = null;

/** The SDK, configured for `uid`; loaded on first use so pages without plans don't pay for it. */
async function purchasesFor(uid: string): Promise<Purchases> {
  instance ??= import("@revenuecat/purchases-js").then(({ Purchases }) => Purchases.configure({ apiKey: WEB_KEY, appUserId: uid }));
  const p = await instance;
  if (p.getAppUserId() !== uid) await p.changeUser(uid);
  return p;
}

function toSubscription(info: CustomerInfo): Subscription | null {
  for (const plan of [...PLANS].reverse()) {
    const e = info.entitlements.active[plan.entitlement.key];
    if (e?.isActive) {
      return { plan: plan.id, expiresAt: e.expirationDate, store: e.store === "app_store" ? "app_store" : "web" };
    }
  }
  return null;
}

/** The best plan `uid` has right now, from any store; null when none. Throws when RevenueCat can't be reached. */
export async function readWebPlan(uid: string): Promise<Subscription | null> {
  const p = await purchasesFor(uid);
  return toSubscription(await p.getCustomerInfo());
}
