import { PLANS, type PlanId, type Subscription } from "../billingShared";

/**
 * RevenueCat REST API v2: the one place a plan is stored. The iOS app buys through Apple and RevenueCat records
 * it; the web buys through Razorpay and this grants the same entitlement. The customer id is the Firebase uid.
 *
 * Server env:
 *   REVENUECAT_SECRET_KEY  a v2 secret key with Customer information read & write (never sent to the browser)
 *   REVENUECAT_PROJECT_ID  e.g. proj084c4425
 */
const BASE = "https://api.revenuecat.com/v2";

export function revenueCatConfigured(): boolean {
  return !!process.env.REVENUECAT_SECRET_KEY && !!process.env.REVENUECAT_PROJECT_ID;
}

async function rc(path: string, init: RequestInit = {}): Promise<Response> {
  const key = process.env.REVENUECAT_SECRET_KEY;
  const project = process.env.REVENUECAT_PROJECT_ID;
  if (!key || !project) throw new Error("revenuecat_missing");
  return fetch(`${BASE}/projects/${project}${path}`, {
    ...init,
    headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json", ...init.headers },
    cache: "no-store",
  });
}

const customerPath = (uid: string) => `/customers/${encodeURIComponent(uid)}`;

interface ActiveEntitlement {
  entitlement_id: string;
  expires_at: number | null;
}

/** The entitlements running right now for this person (empty when RevenueCat has never seen them). */
async function activeEntitlements(uid: string): Promise<ActiveEntitlement[]> {
  const res = await rc(`${customerPath(uid)}/active_entitlements`);
  if (res.status === 404) return [];
  if (!res.ok) {
    const detail = (await res.json().catch(() => null)) as { type?: string; message?: string } | null;
    throw new Error(`revenuecat_${res.status}${detail?.type ? `: ${detail.type}` : ""}${detail?.message ? ` (${detail.message.slice(0, 160)})` : ""}`);
  }
  const body = (await res.json()) as { items?: ActiveEntitlement[] };
  return body.items ?? [];
}

/** Whether any running subscription came from the App Store (then it is managed in the Apple ID settings). */
async function hasAppStoreSubscription(uid: string): Promise<boolean> {
  try {
    const res = await rc(`${customerPath(uid)}/subscriptions`);
    if (!res.ok) return false;
    const body = (await res.json()) as { items?: { store?: string; gives_access?: boolean }[] };
    return (body.items ?? []).some((s) => s.store === "app_store" && s.gives_access !== false);
  } catch {
    return false;
  }
}

/** The best plan the person has right now, from any store; null when they have none. */
export async function readPlan(uid: string): Promise<Subscription | null> {
  const active = await activeEntitlements(uid);
  const now = Date.now();
  const running = (id: string) => active.find((e) => e.entitlement_id === id && (e.expires_at === null || e.expires_at > now));
  for (const plan of [...PLANS].reverse()) {
    const e = running(plan.entitlement.id);
    if (e) {
      const appStore = await hasAppStoreSubscription(uid);
      return { plan: plan.id, expiresAt: e.expires_at === null ? null : new Date(e.expires_at), store: appStore ? "app_store" : "web" };
    }
  }
  return null;
}

/** When the person's `plan` entitlement currently ends (null: not running). */
export async function entitlementEnd(uid: string, plan: PlanId): Promise<Date | null> {
  const id = PLANS.find((p) => p.id === plan)!.entitlement.id;
  const e = (await activeEntitlements(uid)).find((x) => x.entitlement_id === id);
  if (!e) return null;
  return e.expires_at === null ? new Date(8.64e15) : new Date(e.expires_at);
}

/** Gives the person `plan` until `expiresAt`, creating their RevenueCat customer the first time. */
export async function grantPlan(uid: string, plan: PlanId, expiresAt: Date): Promise<void> {
  const created = await rc("/customers", { method: "POST", body: JSON.stringify({ id: uid }) });
  if (!created.ok && created.status !== 409) throw new Error(`revenuecat_${created.status}`);
  const id = PLANS.find((p) => p.id === plan)!.entitlement.id;
  const res = await rc(`${customerPath(uid)}/actions/grant_entitlement`, {
    method: "POST",
    body: JSON.stringify({ entitlement_id: id, expires_at: expiresAt.getTime() }),
  });
  if (!res.ok) throw new Error(`revenuecat_${res.status}`);
}
