import { Smartphone } from "lucide-react";

/** Set once the app is approved, e.g. https://apps.apple.com/app/id1234567890. */
const APP_STORE_URL = process.env.NEXT_PUBLIC_APP_STORE_URL ?? "";

/**
 * Download link for the iPhone app. Until NEXT_PUBLIC_APP_STORE_URL is set it reads "Coming soon" and links
 * nowhere. Before launch, swap the drawn badge for Apple's official "Download on the App Store" artwork from
 * developer.apple.com/app-store/marketing/guidelines (Apple asks that the official badge be used unaltered).
 */
export function AppStoreBadge({ className = "", tone = "dark" }: { className?: string; tone?: "dark" | "light" }) {
  const live = !!APP_STORE_URL;
  const look =
    tone === "dark"
      ? "bg-ink text-paper ring-1 ring-ink/10"
      : "bg-paper text-ink ring-1 ring-paper/20";
  const body = (
    <>
      <Smartphone className="h-6 w-6 shrink-0" strokeWidth={1.75} aria-hidden />
      <span className="text-left leading-none">
        <span className="block text-[10px] font-medium opacity-75">{live ? "Download on the" : "Coming soon on the"}</span>
        <span className="mt-0.5 block text-lg font-semibold tracking-tight">App Store</span>
      </span>
    </>
  );
  const shape = `inline-flex h-14 items-center gap-2.5 rounded-xl px-4 ${look} ${className}`;
  return live ? (
    <a href={APP_STORE_URL} target="_blank" rel="noopener noreferrer" className={`${shape} transition-opacity hover:opacity-90 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-accent`}>
      {body}
    </a>
  ) : (
    <span className={`${shape} opacity-80`} aria-label="Record Lab for iPhone is coming soon to the App Store">
      {body}
    </span>
  );
}
