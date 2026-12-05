# MLA Data Hub — Setup, Architecture & API Integration Guide

Owned by **MLA Integrated Resources Limited, Nigeria**.  
Currency: **Nigerian Naira (₦)** (stored internally as integer **kobo** to avoid floating-point errors).  
Time Zone: **Africa/Lagos (WAT)**.

---

## 1. Platform Scope
This repository is a native **Android (Kotlin + Jetpack Compose)** application backed by **Firebase Authentication (Google Sign-In)** and **Cloud Firestore**.
- If you also need a standalone web/PWA site on a custom domain, connect a Next.js/React frontend to the exact same Firestore database (`firebase-blueprint.json`) and security rules (`firestore.rules`).

## 2. Features Ready Out of the Box
- **Google Sign-In via Jetpack Credential Manager** (`GetSignInWithGoogleOption` + silent auto sign-in).
- **Customer Dashboard**: Verified NGN wallet, isolated DEMO Sandbox wallet, Total/Successful/Pending/Failed KPIs, quick actions, and recent activities.
- **VTU Services (MTN, Airtel, Glo, 9mobile)**:
  - Mobile Data (SME, Corporate, Gifting) with Nigerian prefix auto-detection, 8-step confirmation & receipt flow, and idempotency keys.
  - Airtime VTU purchase flow.
  - Expandable **locked** modules for Electricity Bills, Cable TV, and Educational PINs (deactivated until legitimate APIs are connected).
- **Zero-Trust Wallet & Ledger**: Non-negative balance enforcement in `firestore.rules`, isolated DEMO Sandbox balance, immutable `wallet_transactions`, Paystack & Flutterwave `PENDING` funding initiation (no card storage, no client-side real wallet crediting).
- **Private Admin Portal (`/admin`)**:
  - Role-Based Access Control (`SUPER_ADMIN`, `ADMIN`, `CUSTOMER_SUPPORT`, `FINANCE_MANAGER`).
  - Only `SUPER_ADMIN` can assign/revoke staff roles in `/admins/{uid}`.
  - Real financial reporting calculated from actual `sellingPriceKobo - providerCostKobo` (daily/weekly/monthly sales, revenue, provider cost, gross profit, refunds, success rate) + Canvas chart + CSV export.
  - Data Plan CRUD, Network toggles, Order status review, Customer/Wallet lock management, Atomic Refund approval, and immutable `admin_logs`.
- **In-App Notifications & Company/Legal Pages**: About Us, Pricing, Contact Us, Privacy Policy, Terms & Conditions.

## 3. Features Requiring External Credentials / Backend Proxy
Until these are connected on a secure backend server (e.g., Cloud Functions for Firebase or Node.js/Python API), the app operates in **clearly labelled DEMO MODE**:
1. **Live VTU Provider API**: Connect your licensed Nigerian VTU aggregator on your backend proxy matching `MlaBackendApiService` (`vtu/data/purchase`, `vtu/airtime/purchase`, `vtu/transactions/{reference}/status`).
2. **Paystack Verification**: Configure `PAYSTACK_SECRET_KEY` on your backend server and verify `/transaction/verify/{reference}` + webhook signatures before crediting `wallets/{uid}.balanceKobo`.
3. **Flutterwave Verification**: Configure `FLUTTERWAVE_SECRET_KEY` on your backend server and verify `/v3/transactions/{id}/verify` + webhook signatures before crediting `wallets/{uid}.balanceKobo`.
4. **Electricity / Cable TV / Educational PINs**: Connect and test verified DISCO, cable, and exam PIN APIs before activating.
5. **Email / SMS / WhatsApp Notifications**: Connect Firebase Console email templates and optional server-side SMS (e.g., Termii) or WhatsApp Business Cloud webhooks.
6. **Optional Email/Password Auth**: Google Sign-In is provisioned automatically. Enable Email/Password in the Firebase Console if you also want password-based login.

## 4. Security Rules & Local Testing
Run the Firestore security rules test suite against the local emulator on port `8085`:
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
Build the Android APK:
```bash
gradle :app:assembleDebug
```
