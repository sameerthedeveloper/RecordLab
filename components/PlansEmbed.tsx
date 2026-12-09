"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { signInWithCustomToken } from "firebase/auth";
import { Loader2 } from "lucide-react";
import { useAuthUser } from "@/lib/authService";
import { getFirebaseAuth } from "@/lib/firebaseConfig";
import { levelName, type PlanId } from "@/lib/billingShared";
import { SubscriptionPanel } from "./SubscriptionPanel";

type Msg = { type: "paid" | "close" };

/** Tells the iPhone app's web sheet something happened. A no-op in an ordinary browser. */
function tellApp(msg: Msg) {
  (window as unknown as { webkit?: { messageHandlers?: { recordlab?: { postMessage: (m: Msg) => void } } } }).webkit?.messageHandlers?.recordlab?.postMessage(msg);
}

/**
 * Plans and payment on one screen: the app's own sign-in handed over by a custom token in the URL fragment,
 * then the same plan block as Settings > Billing. After a payment it shows a stamped receipt and a way back.
 */
export function PlansEmbed() {
  const user = useAuthUser();
  const router = useRouter();
  const [ready, setReady] = useState(false);
  const [embedded, setEmbedded] = useState(false);
  const [initialPlan, setInitialPlan] = useState<PlanId | undefined>();
  const [paid, setPaid] = useState<{ plan: PlanId; until: string } | null>(null);
  const [note, setNote] = useState("");

  useEffect(() => {
    let live = true;
    const q = new URLSearchParams(window.location.search);
    setEmbedded(q.get("app") === "1");
    const wanted = q.get("plan");
    if (wanted === "basic" || wanted === "pro") setInitialPlan(wanted);
    const token = new URLSearchParams(window.location.hash.slice(1)).get("token");
    if (token) window.history.replaceState(null, "", window.location.pathname + window.location.search);
    (async () => {
      const auth = getFirebaseAuth();
      if (token) await signInWithCustomToken(auth, token).catch(() => {});
      await auth.authStateReady().catch(() => {});
      if (live) setReady(true);
    })();
    return () => {
      live = false;
    };
  }, []);

  // The panel reports a payment through a toast line like "Pro is on until 8 Jan 2027."; keep it for the receipt.
  function onToast(message: string) {
    setNote(message);
    const m = /^(Basic|Pro) is on until (.+)\.$/.exec(message);
    if (m) setPaid({ plan: m[1] === "Pro" ? "pro" : "basic", until: m[2] });
  }

  if (!ready) {
    return (
      <main className="app-canvas fixed inset-0 grid place-items-center text-ink" role="status">
        <Loader2 className="h-5 w-5 animate-spin text-accent" />
        <span className="sr-only">Loading</span>
      </main>
    );
  }

  return (
    <main className="app-canvas fixed inset-0 overflow-y-auto text-ink">
      <div className="mx-auto max-w-md px-5 pb-[max(2rem,env(safe-area-inset-bottom))] pt-6">
        {!user ? (
          <div className="py-16 text-center">
            <h1 className="font-serif text-2xl font-bold tracking-tight">Sign in to pick a plan</h1>
            <p className="mt-2 text-sm text-ink-soft">
              {embedded ? "We couldn't sign you in here. Close this sheet and open Plans again." : "Plans belong to your Record Lab account."}
            </p>
            {embedded ? (
              <button type="button" onClick={() => tellApp({ type: "close" })} className="ui-primary mt-6 inline-flex min-h-11 items-center px-6 text-sm font-semibold">
                Close
              </button>
            ) : (
              <a href="/editor?plans=1" className="ui-primary mt-6 inline-flex min-h-11 items-center px-6 text-sm font-semibold">
                Sign in
              </a>
            )}
          </div>
        ) : paid ? (
          <div className="py-12 text-center" role="status">
            <span className="verified-stamp is-fresh text-3xl" role="img" aria-label={levelName(paid.plan)}>
              {levelName(paid.plan).toUpperCase()}
              <small>PAID</small>
            </span>
            <h1 className="mt-8 font-serif text-3xl font-bold tracking-tight">{levelName(paid.plan)} is on</h1>
            <p className="mt-2 text-sm text-ink-soft">Active until {paid.until}. It shows up in the app in a moment.</p>
            <button
              type="button"
              onClick={() => (embedded ? tellApp({ type: "close" }) : router.push("/dashboard"))}
              className="ui-primary mt-8 inline-flex min-h-11 items-center px-6 text-sm font-semibold"
            >
              {embedded ? "Back to Record Lab" : "Open Record Lab"}
            </button>
          </div>
        ) : (
          <>
            <h1 className="font-serif text-3xl font-bold tracking-tight">More room for your records</h1>
            <p className="mb-5 mt-1.5 text-sm text-ink-soft">Every feature is in every plan. A plan only changes how many records you can save.</p>
            <SubscriptionPanel
              initialPlan={initialPlan}
              onToast={onToast}
              onDone={() => {
                tellApp({ type: "paid" });
              }}
            />
            {note && !paid && (
              <p role="status" className="mt-4 rounded-xl bg-accent-soft/50 px-3 py-2 text-center text-xs font-medium text-accent-ink">
                {note}
              </p>
            )}
          </>
        )}
      </div>
    </main>
  );
}
