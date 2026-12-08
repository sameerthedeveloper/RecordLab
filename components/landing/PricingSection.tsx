import Link from "next/link";
import { ArrowRight, Check, Infinity as InfinityIcon } from "lucide-react";
import { FREE_LIMIT, formatInr, PLANS } from "@/lib/billingShared";
import { AppStoreBadge } from "./AppStoreBadge";

/** How much room each plan gives, drawn as a shelf of ruled lines: a few for Free, most for Basic, all for Pro. */
function Capacity({ limit }: { limit: number | null }) {
  const shown = limit === null ? 20 : limit <= 20 ? 4 : 13;
  return (
    <span aria-hidden className="flex h-5 items-end gap-[2px]">
      {Array.from({ length: 20 }, (_, i) => (
        <span
          key={i}
          className={`w-[3px] rounded-full ${i < shown ? (limit === null ? "bg-accent" : "bg-ink/70") : "bg-line"}`}
          style={{ height: `${i < shown ? 55 + ((i * 37) % 45) : 35}%` }}
        />
      ))}
    </span>
  );
}

const ROWS = [
  { id: "free", name: "Free", records: `${FREE_LIMIT} records`, limit: FREE_LIMIT, price: "₹0", per: "always", note: "Everything in Record Lab, to start.", href: "/editor", cta: "Start free" },
  ...PLANS.map((p) => ({
    id: p.id,
    name: p.name,
    records: p.limit === null ? "Unlimited" : `${p.limit} records`,
    limit: p.limit,
    price: formatInr(p.paise),
    per: "a month",
    note: p.blurb,
    href: "/editor?plans=1",
    cta: `Choose ${p.name}`,
  })),
];

/**
 * Landing > Plans: the three plans written up like a page from the record register itself. A ruled sheet with
 * the red margin rule, one line per plan. The point it makes: every feature is in every plan, a plan only buys
 * room for more records.
 */
export function PricingSection({ label }: { label: React.ReactNode }) {
  return (
    <section id="plans" aria-labelledby="plans-heading" data-reveal-group className="px-5 py-20 sm:py-28">
      <div className="mx-auto w-full max-w-5xl">
        <div data-reveal className="text-center">
          {label}
          <h2 id="plans-heading" className="mt-3 text-balance font-serif text-4xl font-bold tracking-[-0.02em] sm:text-6xl">
            Pay for room, not features.
          </h2>
          <p className="mx-auto mt-4 max-w-xl text-pretty text-[15px] leading-relaxed text-ink-soft sm:text-base">
            Running code, AI drafting, PDF and Word, share links: all of it is in every plan. A plan only changes how many records you keep in the cloud. Records you
            already have are never removed.
          </p>
        </div>

        <div data-reveal className="relative mt-12 overflow-hidden rounded-[1.75rem] border border-line bg-[#fffdf8] shadow-[0_30px_60px_-34px_rgba(28,43,51,0.45)]">
          {/* The red margin rule of a record sheet. */}
          <span aria-hidden className="absolute inset-y-0 left-10 w-px bg-[#b3261e]/45 sm:left-16" />
          <div className="grid grid-cols-[1fr_auto] items-end gap-4 border-b-2 border-ink/80 py-4 pl-14 pr-5 font-mono text-[10px] font-semibold uppercase tracking-[0.18em] text-ink-soft/70 sm:grid-cols-[1.1fr_1.2fr_0.8fr_auto] sm:pl-24 sm:pr-8">
            <span>Plan</span>
            <span className="hidden sm:block">You can keep</span>
            <span className="hidden sm:block">Price</span>
            <span className="sr-only sm:not-sr-only sm:w-40" />
          </div>
          <ul>
            {ROWS.map((r) => {
              const featured = r.id === "pro";
              return (
                <li
                  key={r.id}
                  className={`grid grid-cols-[1fr_auto] items-center gap-x-4 gap-y-2 border-b border-[#c9d7e6] py-6 pl-14 pr-5 last:border-b-0 sm:grid-cols-[1.1fr_1.2fr_0.8fr_auto] sm:pl-24 sm:pr-8 ${featured ? "bg-accent-soft/35" : ""}`}
                >
                  <div className="min-w-0">
                    <p className="flex items-center gap-2 font-serif text-2xl font-bold tracking-tight text-ink sm:text-[1.7rem]">
                      {r.name}
                      {featured && <InfinityIcon className="h-5 w-5 text-accent" strokeWidth={2.5} aria-hidden />}
                    </p>
                    <p className="mt-1 text-[13px] leading-snug text-ink-soft">{r.note}</p>
                  </div>
                  <div className="col-span-2 row-start-2 flex items-center gap-3 sm:col-span-1 sm:row-start-auto">
                    <Capacity limit={r.limit} />
                    <span className="text-sm font-semibold text-ink">{r.records}</span>
                  </div>
                  <p className="col-start-2 row-start-1 text-right sm:col-start-auto sm:row-start-auto sm:text-left">
                    <span className="font-serif text-3xl font-bold leading-none tracking-tight text-ink">{r.price}</span>
                    <span className="mt-1 block text-xs text-ink-soft">{r.per}</span>
                  </p>
                  <Link
                    href={r.href}
                    className={`col-span-2 flex min-h-11 items-center justify-center gap-1.5 whitespace-nowrap px-5 text-sm font-semibold sm:col-span-1 sm:w-40 ${featured ? "ui-primary" : "ui-btn ui-btn-secondary"}`}
                  >
                    {r.cta}
                    <ArrowRight className="h-3.5 w-3.5" strokeWidth={2.5} />
                  </Link>
                </li>
              );
            })}
          </ul>
        </div>

        <div data-reveal className="mt-8 grid gap-6 sm:grid-cols-[1fr_auto] sm:items-center">
          <ul className="space-y-2 text-sm text-ink-soft">
            {[
              "Every feature in every plan. Plans only change how many records you keep in the cloud.",
              "On the web: UPI, cards or netbanking through Razorpay, 30 days per payment, no auto-renewal.",
              "On iPhone: billed monthly by Apple. Cancel any time in your Apple ID settings.",
            ].map((t) => (
              <li key={t} className="flex items-start gap-2">
                <Check className="mt-0.5 h-4 w-4 shrink-0 text-accent" strokeWidth={3} />
                {t}
              </li>
            ))}
          </ul>
          <AppStoreBadge className="justify-self-center sm:justify-self-end" />
        </div>
      </div>
    </section>
  );
}
