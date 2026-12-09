"use client";

import { useEffect, useState } from "react";
import { Check, Infinity as InfinityIcon, Loader2, Smartphone, Ticket } from "lucide-react";
import { useAuthUser } from "@/lib/authService";
import { CHECKOUT_MESSAGES, countRecords, loadPlan, startCheckout, usePlan } from "@/lib/billing";
import { FREE_LIMIT, formatInr, isLifetime, levelName, limitOf, PLANS, rank, type PlanId, type PlanLevel } from "@/lib/billingShared";
import { PROMO_ERRORS, redeemPromoCode } from "@/lib/promo";

export const fmtDay = (d: Date) => d.toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" });

/** The free allowance drawn as ruled lines on a record sheet: one line per record, inked in as they are used. */
function Tally({ used, limit }: { used: number; limit: number }) {
  return (
    <div role="img" aria-label={`${used} of ${limit} free records used`}>
      <div className="flex gap-[3px]">
        {Array.from({ length: limit }, (_, i) => (
          <span key={i} className={`h-7 flex-1 rounded-[3px] border-b-2 ${i < used ? "border-accent bg-accent/15" : "border-line bg-transparent"}`} />
        ))}
      </div>
      <p className="mt-2 font-mono text-xs text-ink-soft">
        {used} of {limit} free records used
      </p>
    </div>
  );
}

/** A bigger allowance (Basic's 100) as one ruled bar. */
function Meter({ used, limit }: { used: number; limit: number }) {
  const full = used >= limit;
  return (
    <div>
      <div className="h-2 overflow-hidden rounded-full bg-line/70" role="img" aria-label={`${used} of ${limit} records used`}>
        <div className={`h-full rounded-full ${full ? "bg-red-600" : "bg-accent"}`} style={{ width: `${Math.min(100, (used / limit) * 100)}%` }} />
      </div>
      <p className="mt-2 font-mono text-xs text-ink-soft">
        {used} of {limit} records used
      </p>
    </div>
  );
}

/**
 * Everything about the plan in one block: what the person is on and how full it is, Basic and Pro with Razorpay
 * Checkout, and the promo code field. The plan comes from /api/billing/plan (Firestore). Lives in Settings > Billing, and in the sheet that opens when an account runs out of room. `onDone`
 * runs after a payment or code goes through.
 */
export function SubscriptionPanel({ onToast, onDone, initialPlan }: { onToast: (message: string) => void; onDone?: () => void; initialPlan?: PlanId }) {
  const user = useAuthUser();
  const status = usePlan();
  const sub = status?.sub ?? null;
  const level: PlanLevel = sub?.plan ?? "free";
  const [plan, setPlan] = useState<PlanId>(initialPlan ?? "pro");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [used, setUsed] = useState<number | null>(null);
  const [code, setCode] = useState("");
  const [redeeming, setRedeeming] = useState(false);
  const [codeError, setCodeError] = useState("");

  useEffect(() => {
    if (!user) return;
    let live = true;
    countRecords(user.uid)
      .then((n) => live && setUsed(n))
      .catch(() => {});
    return () => {
      live = false;
    };
  }, [user]);

  async function redeem(e: React.FormEvent) {
    e.preventDefault();
    setRedeeming(true);
    setCodeError("");
    try {
      const until = await redeemPromoCode(code);
      void loadPlan(true);
      onToast(isLifetime(until) ? "Code accepted. Pro is yours for life." : `Code accepted. Pro is on until ${fmtDay(until)}.`);
      setCode("");
      onDone?.();
    } catch (err) {
      setCodeError(PROMO_ERRORS[err instanceof Error ? err.message : ""] ?? "Couldn't use that code. Try again.");
    } finally {
      setRedeeming(false);
    }
  }

  async function pay() {
    setBusy(true);
    setError("");
    try {
      const until = await startCheckout(plan);
      onToast(`${levelName(plan)} is on until ${fmtDay(until)}.`);
      onDone?.();
    } catch (e) {
      const msg = e instanceof Error ? e.message : "";
      if (msg === "processing") {
        void loadPlan(true);
        onToast(CHECKOUT_MESSAGES.processing);
        onDone?.();
      } else if (msg !== "dismissed") {
        setError(CHECKOUT_MESSAGES[msg] ?? "The payment didn't go through. You haven't been charged, or Razorpay will refund it. Try again.");
      }
    } finally {
      setBusy(false);
    }
  }

  if (!user) return <p className="py-6 text-center text-sm text-ink-soft">Sign in to see your plan.</p>;
  if (!status)
    return (
      <div className="flex justify-center py-10" role="status">
        <Loader2 className="h-5 w-5 animate-spin text-accent" />
        <span className="sr-only">Loading your plan</span>
      </div>
    );

  // Web plans run 30 days per payment: the buy button comes back in the last week so people can renew early.
  // An App Store plan renews itself, so only an upgrade is offered on top of it.
  const endingSoon = !!sub?.expiresAt && sub.store !== "app_store" && sub.expiresAt.getTime() - Date.now() < 7 * 86_400_000;
  const choices = PLANS.filter((p) => rank(p.id) > rank(level) || (endingSoon && p.id === level));
  const chosen = choices.find((p) => p.id === plan) ?? choices[choices.length - 1];
  const limit = limitOf(level);

  return (
      <div className="space-y-5">
        {sub ? (
          <div className="rounded-2xl border border-line bg-white p-4">
            <div className="flex items-center gap-4">
              <span className="verified-stamp text-xl" role="img" aria-label={levelName(level)}>
                {levelName(level).toUpperCase()}
                <small>{limit === null ? "UNLIMITED" : `${limit} RECORDS`}</small>
              </span>
              <p className="text-sm text-ink">
                {isLifetime(sub.expiresAt) ? (
                  <strong className="font-semibold">Lifetime</strong>
                ) : sub.expiresAt ? (
                  <>
                    {sub.store === "app_store" ? "Renews" : "Active until"} <strong className="font-semibold">{fmtDay(sub.expiresAt)}</strong>
                  </>
                ) : (
                  "Active"
                )}
              </p>
            </div>
            {sub.store === "app_store" && (
              <p className="mt-3 flex items-start gap-2 text-xs leading-relaxed text-ink-soft">
                <Smartphone className="mt-0.5 h-3.5 w-3.5 shrink-0" strokeWidth={2} />
                Bought in the iPhone app. Change or cancel it in Settings › Apple ID › Subscriptions on your iPhone.
              </p>
            )}
            {limit !== null && used !== null && (
              <div className="mt-4">
                <Meter used={used} limit={limit} />
              </div>
            )}
          </div>
        ) : (
          status.enabled && used !== null && <Tally used={Math.min(used, FREE_LIMIT)} limit={FREE_LIMIT} />
        )}

        {!status.enabled && !sub && <p className="text-center text-sm text-ink-soft">Everything is free right now. Nothing to buy.</p>}

        {status.enabled && chosen && (
          <>
            <fieldset>
              <legend className="mb-2 text-xs font-semibold text-ink-soft">{sub ? (chosen.id === level ? "Renew early" : "Upgrade") : "Choose a plan"}</legend>
              <div className={`grid gap-2 ${choices.length > 1 ? "sm:grid-cols-2" : ""}`} role="radiogroup" aria-label="Plan">
                {choices.map((p) => {
                  const active = chosen.id === p.id;
                  return (
                    <button
                      key={p.id}
                      type="button"
                      role="radio"
                      aria-checked={active}
                      onClick={() => setPlan(p.id)}
                      className={`rounded-2xl border p-4 text-left transition-all focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent ${
                        active ? "border-accent bg-accent-soft/40 ring-2 ring-accent/30" : "border-line bg-white hover:border-accent/40"
                      }`}
                    >
                      <span className="flex items-center justify-between text-[13px] font-semibold text-ink">
                        <span className="flex items-center gap-1.5">
                          {p.name}
                          {p.limit === null && <InfinityIcon className="h-3.5 w-3.5 text-accent" strokeWidth={2.5} aria-hidden />}
                        </span>
                        {active && <Check className="h-4 w-4 text-accent" strokeWidth={2.75} />}
                      </span>
                      <span className="mt-1 block font-serif text-3xl font-bold leading-none tracking-tight text-ink">
                        {formatInr(p.paise)}
                        <span className="ml-1 font-sans text-xs font-medium tracking-normal text-ink-soft">/ {p.days} days</span>
                      </span>
                      <span className="mt-2 block text-xs leading-snug text-ink-soft">{p.blurb}</span>
                    </button>
                  );
                })}
              </div>
            </fieldset>

            {error && (
              <p role="alert" className="rounded-xl bg-red-50 px-3 py-2 text-xs font-medium text-red-700">
                {error}
              </p>
            )}

            <div>
              <button type="button" onClick={() => void pay()} disabled={busy} className="ui-primary flex min-h-11 w-full items-center justify-center gap-2 px-4 text-sm font-semibold disabled:opacity-60">
                {busy && <Loader2 className="h-4 w-4 animate-spin" />}
                Pay {formatInr(chosen.paise)} with Razorpay
              </button>
              <p className="mt-2 text-center text-xs text-ink-soft">UPI, cards and netbanking. One payment for {chosen.days} days, no auto-renewal. Works in the iPhone app too.</p>
            </div>
          </>
        )}

        <form onSubmit={(e) => void redeem(e)} className="border-t border-line pt-4">
          <label htmlFor="promo-code" className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-ink-soft">
            <Ticket className="h-3.5 w-3.5" strokeWidth={2} /> Have a promo code?
          </label>
          <div className="flex gap-2">
            <input
              id="promo-code"
              value={code}
              onChange={(e) => setCode(e.target.value.toUpperCase())}
              placeholder="RL-XXXX-XXXX"
              autoComplete="off"
              spellCheck={false}
              className="min-w-0 flex-1 rounded-xl border border-line bg-white p-2.5 font-mono text-sm tracking-wider text-ink outline-none transition-all focus:border-accent focus:ring-2 focus:ring-accent/15"
            />
            <button type="submit" disabled={redeeming || code.trim().length < 8} className="ui-btn ui-btn-secondary flex min-h-10 items-center gap-1.5 px-4 text-[13px] font-semibold disabled:opacity-50">
              {redeeming && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              Apply
            </button>
          </div>
          {codeError && (
            <p role="alert" className="mt-2 rounded-xl bg-red-50 px-3 py-2 text-xs font-medium text-red-700">
              {codeError}
            </p>
          )}
        </form>
      </div>
  );
}
