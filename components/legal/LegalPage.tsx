import Link from "next/link";
import { BRAND, SITE_NAME } from "@/lib/site";

export const LEGAL_UPDATED = "8 December 2026";

export interface LegalSection {
  id: string;
  title: string;
  body: React.ReactNode;
}

/**
 * The shared frame for /privacy and /terms: a single readable column on the app's canvas, a contents list that
 * jumps to each numbered clause, and the date it last changed.
 */
export function LegalPage({ title, intro, sections }: { title: string; intro: React.ReactNode; sections: LegalSection[] }) {
  return (
    <main className="app-canvas fixed inset-0 overflow-y-auto text-ink">
      <div className="mx-auto max-w-[42rem] px-5 py-12 sm:py-20">
        <Link href="/" className="text-sm font-semibold text-ink-soft hover:text-accent">
          ← {SITE_NAME}
        </Link>
        <h1 className="mt-4 font-serif text-4xl font-bold tracking-tight sm:text-5xl">{title}</h1>
        <p className="mt-2 text-sm text-ink-soft">Last updated {LEGAL_UPDATED}</p>
        <div className="mt-6 text-[15px] leading-relaxed text-ink-soft">{intro}</div>

        <nav aria-label="Contents" className="mt-8 rounded-2xl border border-line bg-white px-5 py-4">
          <ol className="grid gap-x-6 gap-y-1.5 text-sm sm:grid-cols-2">
            {sections.map((s, i) => (
              <li key={s.id}>
                <a href={`#${s.id}`} className="text-accent-ink underline-offset-4 hover:underline">
                  {i + 1}. {s.title}
                </a>
              </li>
            ))}
          </ol>
        </nav>

        <div className="mt-10 space-y-10">
          {sections.map((s, i) => (
            <section key={s.id} id={s.id} className="scroll-mt-8">
              <h2 className="font-serif text-2xl font-bold tracking-tight text-ink">
                <span className="mr-2 text-accent/50">{i + 1}.</span>
                {s.title}
              </h2>
              <div className="legal-body mt-3 space-y-3 text-[15px] leading-relaxed text-ink-soft [&_a]:font-semibold [&_a]:text-accent-ink [&_a]:underline-offset-4 hover:[&_a]:underline [&_li]:pl-1 [&_strong]:text-ink [&_ul]:list-disc [&_ul]:space-y-1.5 [&_ul]:pl-5">
                {s.body}
              </div>
            </section>
          ))}
        </div>

        <p className="mt-14 border-t border-line pt-6 text-sm text-ink-soft">
          {SITE_NAME} is a{" "}
          <a href={BRAND.url} className="font-semibold text-accent-ink underline-offset-4 hover:underline" rel="noopener noreferrer" target="_blank">
            {BRAND.name}
          </a>{" "}
          product. See also the <Link href="/privacy" className="font-semibold text-accent-ink underline-offset-4 hover:underline">Privacy Policy</Link> and{" "}
          <Link href="/terms" className="font-semibold text-accent-ink underline-offset-4 hover:underline">Terms of Use</Link>.
        </p>
      </div>
    </main>
  );
}
