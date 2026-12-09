# Paid plans (Razorpay + RevenueCat) and the faculty switch

## What it does
- **Free**: up to 15 cloud records. **Basic**: up to 100. **Pro**: unlimited. Every feature is in every plan; existing records are never deleted, a full account just can't save new ones.
- **Firestore holds the web plan.** `subscriptions/<uid>` (written only by the server) is the source of truth: `ends.basic` / `ends.pro` per plan, plus `plan` / `expiresAt` for the best one running. `/api/billing/plan` reads it.
  - Web: one-time Razorpay payment of ₹50 (Basic) or ₹100 (Pro) for 30 days. Paying again adds 30 days to the end.
  - **RevenueCat is analytics only.** After a payment or promo code the server copies the grant to RevenueCat (entitlement on the Firebase uid) if `REVENUECAT_SECRET_KEY` is set. A failed copy is logged and never blocks the payment.
  - iPhone app: plans are bought on the website (the paywall's button opens `/editor?plans=1`); there is no in-app purchase. Subscriptions already bought through Apple stay in RevenueCat (`ios/RecordLab/Services/SubscriptionStore.swift`); the web does not read them. The app also listens to `subscriptions/<uid>`, so a web plan works there too; the better of the two plans wins.
- Limits and prices are fixed in `lib/billingShared.ts` (web) and `SubscriptionStore.Plan` (iOS). Keep them in step with App Store Connect.
- Admin > Billing has one switch, **Charge for plans on the web** (stored at `config/billing`, on when missing). Off: the web is free and unlimited.
- The web limit is checked in the browser (`assertCanCreateRecord` in `lib/billing.ts`), because Firestore rules cannot count documents. It asks `/api/billing/plan`.

## Setup (once)
1. `firebase deploy --only firestore:rules` (adds `config/billing`, `subscriptions`, `payments`, `promoCodes`).
2. Server env vars (never commit them):
   ```
   RAZORPAY_KEY_ID=rzp_test_xxx
   RAZORPAY_KEY_SECRET=xxx
   RAZORPAY_WEBHOOK_SECRET=xxx
   FIREBASE_SERVICE_ACCOUNT={"type":"service_account",...}
   REVENUECAT_SECRET_KEY=sk_xxx        # optional, analytics copy: v2 secret key with "Customer information: read & write"
   REVENUECAT_PROJECT_ID=proj084c4425
      NEXT_PUBLIC_APP_STORE_URL=https://apps.apple.com/app/idXXXXXXXXXX   # once the app is approved
   ```
3. Razorpay > Settings > Webhooks: URL `https://<your-domain>/api/billing/webhook`, events **payment.captured** and **order.paid**, secret = `RAZORPAY_WEBHOOK_SECRET`.
4. Admin > Billing shows which of these the server can see.

## How a web payment flows
1. `POST /api/billing/order`: checks sign-in, prices the plan on the server, creates a Razorpay order tagged with uid and plan.
2. Razorpay Checkout opens in the browser.
3. `POST /api/billing/verify` (and the webhook): checks the signature and that the order is the caller's, then `activateOrder` claims `payments/<paymentId>` in a transaction and grants the entitlement in RevenueCat until (current end or now) + 30 days. A second caller for the same payment waits for that result instead of granting twice; if the grant fails the claim is released so the webhook retry can finish it.
4. `subscriptions/<uid>` keeps a copy of web plans for Admin > Billing. App Store subscribers are listed in the RevenueCat dashboard.

## Files
`lib/billingShared.ts` (plans, limits, prices) · `lib/billing.ts` (browser: plan, limit check, checkout) · `lib/server/{razorpay,revenuecat,billing,firebaseAdmin}.ts` · `app/api/billing/*` · `components/SubscriptionPanel.tsx` · `components/UpgradeModal.tsx` · `components/admin/BillingPage.tsx` · `components/landing/PricingSection.tsx` · `app/privacy`, `app/terms`.

## Faculty switch
Admin > Faculty > **Let faculty sign in**. Off: `/faculty` shows a pause notice to everyone (even signed out), and the rules refuse faculty creating classes, editing experiments, reviewing, or reading submitted records. Students, records and submissions are untouched; turning it on restores everything. Stored at `config/app`.

## Setup (once)
1. `firebase deploy --only firestore:rules` (adds `config/app`, `config/billing`, `subscriptions`, `payments`).
2. Razorpay dashboard > Settings > API keys: generate a key (use **Test mode** first). Set on the server:
   ```
   RAZORPAY_KEY_ID=rzp_test_xxx
   RAZORPAY_KEY_SECRET=xxx
   ```
3. Firebase console > Project settings > Service accounts > Generate new private key. Put the whole JSON (or its base64) in:
   ```
   FIREBASE_SERVICE_ACCOUNT={"type":"service_account",...}
   ```
   This is what lets the server write `subscriptions/<uid>` after a payment. Never commit it.
4. Razorpay > Settings > Webhooks > Add: URL `https://<your-domain>/api/billing/webhook`, events **payment.captured** and **order.paid**, and a secret. Set the same secret as:
   ```
   RAZORPAY_WEBHOOK_SECRET=xxx
   ```
   The webhook credits a payment even if the buyer closes the tab before the browser can confirm it.
5. Admin > Billing shows a checklist of which of these the server can see. Set prices, then switch **Charge for Pro** on.
6. Test with Razorpay test cards/UPI, then swap in live keys.

## How a payment flows
1. `POST /api/billing/order`: checks the sign-in, prices the plan **on the server** from `config/billing`, creates a Razorpay order tagged with the uid and plan.
2. Razorpay Checkout opens in the browser.
3. `POST /api/billing/verify`: checks Razorpay's signature, checks the order belongs to the caller, then `activateOrder` extends `subscriptions/<uid>`.
4. The webhook runs the same `activateOrder`. The payment id is stored once in `payments/<id>` inside a transaction, so confirming twice never adds time twice.

## Files
`lib/billingShared.ts` (types, prices) · `lib/billing.ts` (browser: limit check, checkout) · `lib/server/{razorpay,billing,firebaseAdmin}.ts` · `app/api/billing/*` · `components/UpgradeModal.tsx` · `components/admin/BillingPage.tsx` · `lib/appConfig.ts` (faculty switch).

## Promo codes (free Pro for one person)
Admin > Billing > **Promo codes**: enter an email, how long Pro lasts (1 week to 1 year), and how long they have to redeem it (3 days to 1 month), optionally a message. The code (`RL-XXXX-XXXX`) is emailed to them with the existing Gmail setup (docs/admin-mail.md); if mail isn't set up you can copy it and send it yourself.
- The code works **only for a person signed in with that email address**, once, and only before its redeem-by date. Expired and used codes stay in the list. Unused ones can be resent or deleted.
- **Lifetime Pro:** pick **Lifetime** under "Pro lasts". Redeeming sets Pro's end to 31 Dec 9999 (shown as "Lifetime" on the web, in the iPhone app and in Admin > Billing). It exists only as an admin code: there is no way to buy it. RevenueCat's copy is dated 2100.
- Redeeming adds the code's days of Pro in RevenueCat, after any Pro they already have. They enter it in **Settings > Billing** > "Have a promo code?". It works even while "Charge for Pro" is off.
- Stored in `promoCodes/<code>`, written only by the server (`/api/admin/promo`, `/api/billing/redeem`). Needs the same `FIREBASE_SERVICE_ACCOUNT` as payments, and the updated `firestore.rules` for the admin list.

## Where people manage their plan
**Settings > Billing** (web) holds the plan, how full it is, Basic/Pro checkout and the promo code field. **Settings > Account** shows a one-line summary. The upgrade sheet opens when an account is full, and from the landing page's plan buttons (`/editor?plans=1`). On iPhone: **Settings > Plan** and the paywall. A plan bought in the iPhone app shows on the web with a note to manage it in the Apple ID settings.
