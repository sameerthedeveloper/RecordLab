import { NextResponse } from "next/server";
import { readBillingConfig, readSubscription } from "@/lib/server/billing";
import { adminSdkConfigured } from "@/lib/server/firebaseAdmin";
import { verifyUser } from "@/lib/server/userAuth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/**
 * The signed-in person's plan, from subscriptions/<uid> in Firestore (the source of truth; RevenueCat only gets
 * an analytics copy), plus whether plans are switched on. `plan: null` means Free. If Firestore can't be read,
 * `unknown: true`: the browser then never blocks a save on it.
 */
export async function GET(request: Request) {
  const user = await verifyUser(request);
  if (!user) return NextResponse.json({ error: "sign_in" }, { status: 401 });
  if (!adminSdkConfigured()) return NextResponse.json({ enabled: false, plan: null });
  const cfg = await readBillingConfig().catch(() => ({ enabled: false }));
  try {
    const sub = await readSubscription(user.uid);
    return NextResponse.json({
      enabled: cfg.enabled,
      plan: sub ? { plan: sub.plan, expiresAt: sub.expiresAt?.toISOString() ?? null, store: sub.store } : null,
    });
  } catch (e) {
    const reason = e instanceof Error ? e.message : "read_failed";
    console.error("Plan read failed:", reason);
    return NextResponse.json({ enabled: cfg.enabled, plan: null, unknown: true, reason });
  }
}
