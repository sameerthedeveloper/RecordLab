import type { Metadata } from "next";
import Link from "next/link";
import { LegalPage, type LegalSection } from "@/components/legal/LegalPage";
import { FREE_LIMIT, formatInr, PLANS } from "@/lib/billingShared";
import { BRAND, SITE_NAME } from "@/lib/site";

export const metadata: Metadata = {
  title: "Terms of Use",
  description: "The terms for using Record Lab on the web and on iPhone, including the Free, Basic and Pro plans.",
  alternates: { canonical: "/terms" },
};

const [basic, pro] = PLANS;

const sections: LegalSection[] = [
  {
    id: "service",
    title: "The service",
    body: (
      <p>
        {SITE_NAME} helps you write, lay out and export lab records. By using it on the web or in the iPhone app you agree to these terms. If you don&apos;t agree, please
        don&apos;t use it.
      </p>
    ),
  },
  {
    id: "account",
    title: "Your account",
    body: (
      <p>
        You need an account to save records to the cloud. Keep your sign-in details to yourself; you are responsible for what happens under your account. Tell us if you
        think someone else has used it.
      </p>
    ),
  },
  {
    id: "content",
    title: "Your records",
    body: (
      <>
        <p>
          What you write stays yours. You give us only the permission we need to store it, show it back to you, lay it out and export it, and to show a copy to people you
          send a share link to.
        </p>
        <p>
          Your lab work must follow your institution&apos;s rules. Code output comes from actually running your code, and the AI assistant only drafts: check everything
          before you hand it in. You are responsible for the records you submit.
        </p>
      </>
    ),
  },
  {
    id: "acceptable",
    title: "Fair use",
    body: (
      <ul>
        <li>Don&apos;t use Record Lab to break the law, or to store or share content that is illegal, harmful or someone else&apos;s without permission.</li>
        <li>Don&apos;t use the code runner or AI assistant to attack other systems, mine cryptocurrency, or send automated bulk requests.</li>
        <li>Don&apos;t try to get around plan limits, access other people&apos;s accounts, or disrupt the service.</li>
      </ul>
    ),
  },
  {
    id: "plans",
    title: "Plans and payments",
    body: (
      <>
        <p>
          Every feature is in every plan. Plans only change how many records you can keep in the cloud: <strong>Free</strong> keeps {FREE_LIMIT},{" "}
          <strong>{basic.name}</strong> keeps {basic.limit} and <strong>{pro.name}</strong> has no limit. When an account is full you can still open, edit, export and
          delete its records; you just can&apos;t save new ones until there is room or you change plan. If a plan ends, nothing is deleted.
        </p>
        <p>
          <strong>On the web</strong>, {basic.name} costs {formatInr(basic.paise)} and {pro.name} {formatInr(pro.paise)} for {basic.days} days, paid once through
          Razorpay. It does not renew by itself; paying again adds {basic.days} more days. Prices include any applicable taxes.
        </p>
        <p>
          <strong>In the iPhone app</strong>, {basic.name} and {pro.name} are auto-renewing monthly subscriptions billed to your Apple ID. Payment is charged when you
          confirm the purchase. The subscription renews automatically unless you turn off auto-renew at least 24 hours before the end of the current period, and your
          account is charged for renewal within 24 hours before that. Manage or cancel it in Settings › Apple ID › Subscriptions on your iPhone. Apple&apos;s{" "}
          <a href="https://www.apple.com/legal/internet-services/itunes/dev/stdeula/" target="_blank" rel="noopener noreferrer">
            Licensed Application End User License Agreement
          </a>{" "}
          also applies to the app.
        </p>
        <p>
          A plan applies where you bought it: a web plan raises your limit on the web, and an iPhone subscription raises it in the iPhone app. Buy the plan where you
          save most of your records.
        </p>
        <p>
          <strong>Refunds.</strong> Web payments are for time already made available to you and are not refundable, except where the law requires it or a payment was
          taken twice or in error, which we will put right. Refunds for App Store purchases are handled by Apple at reportaproblem.apple.com.
        </p>
        <p>We may change prices for future periods. A change never affects time you have already paid for, and App Store subscribers are told in advance by Apple.</p>
      </>
    ),
  },
  {
    id: "availability",
    title: "Availability and changes",
    body: (
      <p>
        We work to keep {SITE_NAME} running, but it is provided as it is, without a promise that it will always be available or free of mistakes. Keep your own copy of
        anything important: export PDFs of records you need. We may change or improve features; if we ever stop the service, we will give reasonable notice so you can
        export your records.
      </p>
    ),
  },
  {
    id: "ending",
    title: "Ending your use",
    body: (
      <p>
        You can delete your account at any time in Settings › Account. We may suspend an account that seriously or repeatedly breaks these terms. If we close an account
        for reasons that are not your fault, we will refund any unused web plan time.
      </p>
    ),
  },
  {
    id: "liability",
    title: "Liability",
    body: (
      <p>
        To the extent the law allows, {BRAND.name} is not liable for indirect losses, such as lost marks or lost work, arising from using {SITE_NAME}. Our total liability
        for anything relating to the service is limited to what you paid us in the 12 months before the claim. Nothing here limits rights you have that the law does not
        allow to be limited.
      </p>
    ),
  },
  {
    id: "law",
    title: "Law and contact",
    body: (
      <p>
        These terms are governed by the laws of India. If they change, the new version will be posted here with a new date. Questions:{" "}
        <a href={BRAND.url} target="_blank" rel="noopener noreferrer">
          contact {BRAND.name}
        </a>
        . How we handle your data is in the <Link href="/privacy">Privacy Policy</Link>.
      </p>
    ),
  },
];

export default function TermsPage() {
  return (
    <LegalPage
      title="Terms of Use"
      intro={
        <p>
          These terms cover {SITE_NAME} on the web and the {SITE_NAME} iPhone app, made by {BRAND.name}. The short version: your records are yours, every feature is in
          every plan, and a plan only buys room to keep more records.
        </p>
      }
      sections={sections}
    />
  );
}
