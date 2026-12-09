import type { Metadata } from "next";
import { PlansEmbed } from "@/components/PlansEmbed";

export const metadata: Metadata = {
  title: "Plans",
  description: "Pick a Record Lab plan.",
  robots: { index: false, follow: false },
};

/** The plan and payment page the iPhone app opens in a sheet (?app=1). Also works in any browser. */
export default function PlansPage() {
  return <PlansEmbed />;
}
