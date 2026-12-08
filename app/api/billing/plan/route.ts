import { NextResponse } from "next/server";
import { readBillingConfig } from "@/lib/server/billing";
import { readPlan, revenueCatConfigured } from "@/lib/server/revenuecat";
import { verifyUser } from "@/lib/server/userAuth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/**
 * The signed-in person's plan, from RevenueCat (so a plan bought in the iOS app counts here too), plus whether
 * plans are switched on at all. `plan: null` means Free. If RevenueCat can't be reached, `unknown: true`: the
 * browser then never blocks a save on it.
 */
export async function GET(request: Request) {
  const user = await verifyUser(request);
  if (!user) return NextResponse.json({ error: "sign_in" }, { status: 401 });
  const cfg = await readBillingConfig().catch(() => ({ enabled: false }));
  if (!revenueCatConfigured()) return NextResponse.json({ enabled: false, plan: null });
  try {
    const sub = await readPlan(user.uid);
    return NextResponse.json({
      enabled: cfg.enabled,
      plan: sub ? { plan: sub.plan, expiresAt: sub.expiresAt?.toISOString() ?? null, store: sub.store } : null,
    });
  } catch (e) {
    // e.g. "revenuecat_401" (bad key), "revenuecat_403" (key lacks Customer information read), "revenuecat_404" (wrong project id).
    const reason = e instanceof Error ? e.message : "revenuecat_failed";
    console.error("RevenueCat plan read failed:", reason);
    return NextResponse.json({ enabled: cfg.enabled, plan: null, unknown: true, reason });
  }
}
