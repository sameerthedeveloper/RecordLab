import type { Metadata } from "next";
import Link from "next/link";
import { LegalPage, type LegalSection } from "@/components/legal/LegalPage";
import { FREE_LIMIT } from "@/lib/billingShared";
import { BRAND, SITE_NAME } from "@/lib/site";

export const metadata: Metadata = {
  title: "Privacy Policy",
  description: "What Record Lab collects, why, who processes it, and how to delete it. Covers the web app and the iPhone app.",
  alternates: { canonical: "/privacy" },
};

const sections: LegalSection[] = [
  {
    id: "collect",
    title: "What we collect",
    body: (
      <>
        <ul>
          <li>
            <strong>Your account.</strong> Your name, email address, profile picture and how you sign in (email and password, or Google). Stored by Firebase
            Authentication.
          </li>
          <li>
            <strong>What you write.</strong> Records you save to the cloud, their images and output, your subjects, layouts and settings, and details you enter such as
            your register number, department and college. Stored in Google Cloud Firestore.
          </li>
          <li>
            <strong>Unsaved work.</strong> The record you are editing is kept in your own browser&apos;s storage so it survives a reload. It is not sent to us until you
            save it.
          </li>
          <li>
            <strong>Usage.</strong> Which features are used (for example &quot;exported a PDF&quot;), counted with Google Analytics for Firebase and our own counters. We do not
            record what you type for this.
          </li>
          <li>
            <strong>Plans and payments.</strong> Which plan you are on and when it ends, plus order and payment IDs, amount and date. We never receive your card, UPI or bank
            details.
          </li>
        </ul>
        <p>Record Lab shows no ads and does not sell or rent your information to anyone.</p>
      </>
    ),
  },
  {
    id: "use",
    title: "How we use it",
    body: (
      <ul>
        <li>To run the app: sign you in, keep your records and settings in sync across devices, and lay out and export your pages.</li>
        <li>To apply your plan: count your saved records against your plan&apos;s limit ({FREE_LIMIT} on Free).</li>
        <li>To help you: Record Lab administrators can read saved records to answer support requests and keep the service healthy.</li>
        <li>To send account email you ask for, such as a password reset or a promo code issued to you.</li>
        <li>To understand which features matter, from the usage counts above.</li>
      </ul>
    ),
  },
  {
    id: "services",
    title: "Services that process your data",
    body: (
      <>
        <p>Some features only work by sending data to another service. Each one gets only what that feature needs, and only when you use it.</p>
        <ul>
          <li>
            <strong>Google Firebase</strong> (authentication, database, analytics, hosting of your records).
          </li>
          <li>
            <strong>Running code:</strong> when you press Run, the code and its input are sent to Judge0 (ce.judge0.com) to be executed, and the output comes back.
          </li>
          <li>
            <strong>AI assistant:</strong> when you ask it to draft, the prompt (your aim, department and section titles, and any text you include) is sent to an AI
            provider: Puter if you linked a Puter account, otherwise the provider Record Lab is set up with (such as Anthropic or an OpenAI-compatible service).
          </li>
          <li>
            <strong>Google Drive:</strong> only if you choose to export there, using the access you grant at that moment.
          </li>
          <li>
            <strong>Razorpay</strong> takes payments on the web. Your payment details go to Razorpay, not to us. See Razorpay&apos;s privacy policy.
          </li>
          <li>
            <strong>Apple</strong> takes payments in the iPhone app, under your Apple ID and Apple&apos;s privacy policy.
          </li>
          <li>
            <strong>RevenueCat</strong> manages subscriptions bought in the iPhone app, and gets a copy of plans bought on the web so we can see how plans are used. It
            holds your account ID and plan, not your name or email.
          </li>
        </ul>
      </>
    ),
  },
  {
    id: "sharing",
    title: "Share links",
    body: (
      <p>
        When you share a record or a subject, anyone with the link can view a copy of it, until you revoke the link in Settings › Account. Revoking stops the link from
        working; copies someone already saved to their own account stay with them.
      </p>
    ),
  },
  {
    id: "keep",
    title: "How long we keep it, and deleting it",
    body: (
      <>
        <p>We keep your account and saved records until you delete them.</p>
        <ul>
          <li>Delete any record from your files at any time.</li>
          <li>
            <strong>Delete your account</strong> in Settings › Account (web or iPhone). This removes your records, subjects, settings, profile and sign-in. It cannot be
            undone.
          </li>
          <li>
            Payment records (order IDs, amounts, dates) are kept as long as tax and accounting law requires, even after an account is deleted. Deleting your account does
            not cancel an App Store subscription: cancel that in your Apple ID settings.
          </li>
        </ul>
      </>
    ),
  },
  {
    id: "security",
    title: "Security",
    body: (
      <p>
        Data travels over HTTPS and is stored by Google Cloud. Database rules let only you read and change your own records (plus administrators, as above). No system is
        perfectly secure, so use a strong password and keep your sign-in to yourself.
      </p>
    ),
  },
  {
    id: "children",
    title: "Children",
    body: <p>Record Lab is made for college and university students. It is not directed at children under 13, and we do not knowingly collect their information.</p>,
  },
  {
    id: "rights",
    title: "Your choices",
    body: (
      <p>
        You can see and change your details in Settings › Account, download your records as PDF or Word, and delete your account at any time. To ask what we hold about you,
        or to have something corrected or removed, contact us as below.
      </p>
    ),
  },
  {
    id: "changes",
    title: "Changes and contact",
    body: (
      <p>
        If this policy changes, the new version will be posted here with a new date, and big changes will be announced in the app. Questions:{" "}
        <a href={BRAND.url} target="_blank" rel="noopener noreferrer">
          contact {BRAND.name}
        </a>
        . The <Link href="/terms">Terms of Use</Link> cover how the service and plans work.
      </p>
    ),
  },
];

export default function PrivacyPage() {
  return (
    <LegalPage
      title="Privacy Policy"
      intro={
        <p>
          This policy covers {SITE_NAME} on the web and the {SITE_NAME} iPhone app, made by {BRAND.name}. In short: we keep what you write so you can get it back on any
          device, we use a few services to run code, draft with AI and take payments, we never sell your data, and you can delete everything yourself.
        </p>
      }
      sections={sections}
    />
  );
}
