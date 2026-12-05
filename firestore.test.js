const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SUPER_ADMIN_UID = "super_admin_1";
const SUPER_ADMIN_EMAIL = "lawanmuhammad325@gmail.com";
const ALICE_UID = "alice_customer_1";
const BOB_UID = "bob_customer_2";
const SUPPORT_UID = "support_staff_1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const nowPast = () => new Date(Date.now() - 2000);
const nowFuture = () => new Date(Date.now() + 60000);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user: denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("wallets").doc(ALICE_UID).get());
  await assertFails(db.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("data_plans").where("catalogPublic", "==", true).get());
  await assertFails(db.collection("admin_logs").get());
});

test("Users PII isolation & self-role escalation blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const ts = nowPast();

  // Valid customer profile create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Amina Yusuf",
      email: "alice@example.com",
      phoneNumber: "08031234567",
      emailVerified: true,
      accountStatus: "ACTIVE",
      role: "CUSTOMER",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Ghost field / role escalation rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Bob Escalator",
      email: "bob@example.com",
      phoneNumber: "08020000000",
      emailVerified: true,
      accountStatus: "ACTIVE",
      role: "SUPER_ADMIN",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user PII read & list rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Owner allowed to update fullName and phoneNumber only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Amina M. Yusuf",
      phoneNumber: "08039998888",
      updatedAt: nowPast(),
    })
  );

  // Owner cannot mutate accountStatus or createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("Email spoofing test: unverified super admin email denied", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: SUPER_ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofDb.collection("users").get());
  await assertFails(spoofDb.collection("admin_logs").get());
});

test("Wallets: non-negative balance & real balance protected from client crediting", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  // Cannot create wallet with non-zero real balance
  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balanceKobo: 500000,
      demoBalanceKobo: 0,
      totalCreditedKobo: 500000,
      totalDebitedKobo: 0,
      currency: "NGN",
      locked: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid zero-initialized wallet
  await assertSucceeds(
    aliceDb.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balanceKobo: 0,
      demoBalanceKobo: 0,
      totalCreditedKobo: 0,
      totalDebitedKobo: 0,
      currency: "NGN",
      locked: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Customer can adjust DEMO sandbox balance (>= 0)
  await assertSucceeds(
    aliceDb.collection("wallets").doc(ALICE_UID).update({
      demoBalanceKobo: 500000,
      updatedAt: nowPast(),
    })
  );

  // Customer CANNOT set negative demo balance
  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).update({
      demoBalanceKobo: -100,
      updatedAt: nowPast(),
    })
  );

  // Customer CANNOT credit real balanceKobo from client
  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).update({
      balanceKobo: 1000000,
      updatedAt: nowPast(),
    })
  );
});

test("Orders: customer creates PENDING only, cannot spoof SUCCESSFUL, profit integrity enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  // Reject customer creating SUCCESSFUL order directly
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_1").set({
      userId: ALICE_UID,
      reference: "MLA-ORD-0001",
      idempotencyKey: "idem_0001",
      serviceCategory: "DATA",
      networkCode: "MTN",
      planId: "mtn_1gb",
      planName: "MTN 1GB SME",
      phoneNumber: "08031234567",
      sellingPriceKobo: 30000,
      providerCostKobo: 26000,
      profitKobo: 4000,
      status: "SUCCESSFUL",
      providerName: "DEMO_MODE",
      demoOrder: true,
      statusMessage: "Spoofed",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject wrong profit math
  await assertFails(
    aliceDb.collection("orders").doc("ord_bad_2").set({
      userId: ALICE_UID,
      reference: "MLA-ORD-0002",
      idempotencyKey: "idem_0002",
      serviceCategory: "DATA",
      networkCode: "MTN",
      planId: "mtn_1gb",
      planName: "MTN 1GB SME",
      phoneNumber: "08031234567",
      sellingPriceKobo: 30000,
      providerCostKobo: 26000,
      profitKobo: 99999,
      status: "PENDING",
      providerName: "DEMO_MODE",
      demoOrder: true,
      statusMessage: "Pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid PENDING order succeeds
  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_ok_1").set({
      userId: ALICE_UID,
      reference: "MLA-ORD-0003",
      idempotencyKey: "idem_0003",
      serviceCategory: "DATA",
      networkCode: "MTN",
      planId: "mtn_1gb",
      planName: "MTN 1GB SME",
      phoneNumber: "08031234567",
      sellingPriceKobo: 30000,
      providerCostKobo: 26000,
      profitKobo: 4000,
      status: "PENDING",
      providerName: "DEMO_MODE",
      demoOrder: true,
      statusMessage: "DEMO MODE — Awaiting provider API connection",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query succeeds, unfiltered query fails for customer
  await assertSucceeds(
    aliceDb.collection("orders").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("orders").get());
  await assertFails(bobDb.collection("orders").doc("ord_ok_1").get());

  // Customer cannot update order status
  await assertFails(
    aliceDb.collection("orders").doc("ord_ok_1").update({
      status: "SUCCESSFUL",
      updatedAt: nowPast(),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("orders").doc("ord_future").set({
      userId: ALICE_UID,
      reference: "MLA-ORD-0004",
      idempotencyKey: "idem_0004",
      serviceCategory: "AIRTIME",
      networkCode: "GLO",
      planId: "airtime",
      planName: "Glo Airtime",
      phoneNumber: "08051234567",
      sellingPriceKobo: 10000,
      providerCostKobo: 9700,
      profitKobo: 300,
      status: "PENDING",
      providerName: "DEMO_MODE",
      demoOrder: true,
      statusMessage: "Pending",
      createdAt: nowFuture(),
      updatedAt: nowFuture(),
    })
  );
});

test("RBAC: only Super Admin assigns admin roles; audit logs immutable", async () => {
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  // Regular user cannot create admin role
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      fullName: "Alice",
      role: "ADMIN",
      active: true,
      assignedBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Super Admin can assign CUSTOMER_SUPPORT role
  await assertSucceeds(
    superDb.collection("admins").doc(SUPPORT_UID).set({
      uid: SUPPORT_UID,
      email: "support@mladatahub.com",
      fullName: "Support Agent",
      role: "CUSTOMER_SUPPORT",
      active: true,
      assignedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Support staff can write audit log, CANNOT update/delete it, CANNOT assign new admins
  const supportDb = testEnv.authenticatedContext(SUPPORT_UID, {
    email: "support@mladatahub.com",
    email_verified: true,
  }).firestore();

  await assertFails(
    supportDb.collection("admins").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@mladatahub.com",
      fullName: "Bob",
      role: "ADMIN",
      active: true,
      assignedBy: SUPPORT_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    supportDb.collection("admin_logs").doc("log_1").set({
      actorUid: SUPPORT_UID,
      actorEmail: "support@mladatahub.com",
      actorRole: "CUSTOMER_SUPPORT",
      action: "REVIEW_ORDER",
      targetType: "ORDER",
      targetId: "ord_ok_1",
      details: "Reviewed pending order",
      createdAt: ts,
    })
  );

  await assertFails(
    superDb.collection("admin_logs").doc("log_1").update({ details: "Tampered" })
  );
  await assertFails(superDb.collection("admin_logs").doc("log_1").delete());
});

test("Catalog queries: authenticated customers query catalogPublic == true; only finance/admin writes", async () => {
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  await assertSucceeds(
    superDb.collection("data_plans").doc("mtn_sme_1gb").set({
      networkCode: "MTN",
      planCode: "MTN-SME-1GB",
      name: "MTN 1GB SME",
      dataVolume: "1GB",
      validity: "30 Days",
      planType: "SME",
      providerCostKobo: 26000,
      sellingPriceKobo: 30000,
      active: true,
      catalogPublic: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("data_plans").where("catalogPublic", "==", true).get()
  );
  await assertFails(aliceDb.collection("data_plans").get());
  await assertFails(
    aliceDb.collection("data_plans").doc("mtn_sme_1gb").update({
      sellingPriceKobo: 100,
      updatedAt: nowPast(),
    })
  );
});

test("User notifications subcollection: owner reads/updates read flag only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").set({
      title: "Order Pending",
      message: "Your DEMO order MLA-ORD-0003 is pending.",
      category: "ORDER",
      read: false,
      reference: "MLA-ORD-0003",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").update({
      read: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n1").update({
      title: "Tampered",
    })
  );
});

test("Hardened admin isolation: public, regular users, and unverified staff denied all admin collections", async () => {
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ts = nowPast();

  // Super Admin creates staff role for SUPPORT_UID
  await assertSucceeds(
    superDb.collection("admins").doc(SUPPORT_UID).set({
      uid: SUPPORT_UID,
      email: "support@mladatahub.com",
      fullName: "Support Staff",
      role: "ADMIN",
      active: true,
      assignedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular user CANNOT list admins, read vtu_providers, or read admin_logs
  await assertFails(aliceDb.collection("admins").get());
  await assertFails(aliceDb.collection("admins").doc(SUPPORT_UID).get());
  await assertFails(aliceDb.collection("vtu_providers").get());
  await assertFails(aliceDb.collection("admin_logs").get());

  // Unverified email staff account is DENIED even with an active admin doc
  const unverifiedStaffDb = testEnv.authenticatedContext(SUPPORT_UID, {
    email: "support@mladatahub.com",
    email_verified: false,
  }).firestore();
  await assertFails(unverifiedStaffDb.collection("users").get());
  await assertFails(unverifiedStaffDb.collection("vtu_providers").get());
  await assertFails(unverifiedStaffDb.collection("admin_logs").get());

  // HTTP (non-HTTPS) provider URL rejected at rules level
  await assertFails(
    superDb.collection("vtu_providers").doc("vtu_http_bad").set({
      name: "Insecure HTTP",
      category: "VTU",
      baseUrl: "http://evil.example.com/api",
      environment: "LIVE",
      configured: true,
      active: true,
      notes: "Should fail",
      updatedAt: ts,
    })
  );
});

test("Suspended customer lockout: blocked from placing orders or funding wallet", async () => {
  const superDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: SUPER_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Customer",
      email: "alice@example.com",
      phoneNumber: "08031234567",
      emailVerified: true,
      accountStatus: "ACTIVE",
      role: "CUSTOMER",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balanceKobo: 0,
      demoBalanceKobo: 0,
      totalCreditedKobo: 0,
      totalDebitedKobo: 0,
      currency: "NGN",
      locked: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin suspends Alice
  await assertSucceeds(
    superDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: nowPast(),
    })
  );

  // Suspended Alice cannot update profile, fund demo wallet, or place orders
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Alice Renamed",
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).update({
      demoBalanceKobo: 50000,
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    aliceDb.collection("orders").doc("ord_susp").set({
      userId: ALICE_UID,
      reference: "MLA-SUSP-01",
      idempotencyKey: "idem_susp_01",
      serviceCategory: "DATA",
      networkCode: "MTN",
      planId: "mtn_1gb",
      planName: "MTN 1GB SME",
      phoneNumber: "08031234567",
      sellingPriceKobo: 30000,
      providerCostKobo: 26000,
      profitKobo: 4000,
      status: "PENDING",
      providerName: "DEMO_MODE",
      demoOrder: true,
      statusMessage: "Pending",
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("Refund amount integrity: inflated refund request rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("orders").doc("ord_ref_1").set({
      userId: ALICE_UID,
      reference: "MLA-REF-001",
      idempotencyKey: "idem_ref_001",
      serviceCategory: "DATA",
      networkCode: "MTN",
      planId: "mtn_1gb",
      planName: "MTN 1GB SME",
      phoneNumber: "08031234567",
      sellingPriceKobo: 30000,
      providerCostKobo: 26000,
      profitKobo: 4000,
      status: "PENDING",
      providerName: "DEMO_MODE",
      demoOrder: true,
      statusMessage: "Pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Inflated refund amount rejected
  await assertFails(
    aliceDb.collection("refunds").doc("ref_bad").set({
      userId: ALICE_UID,
      orderId: "ord_ref_1",
      orderReference: "MLA-REF-001",
      amountKobo: 99999900,
      reason: "Inflated amount attempt",
      status: "PENDING",
      demoRefund: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Spoofing demoOrder as real refund rejected
  await assertFails(
    aliceDb.collection("refunds").doc("ref_spoof_real").set({
      userId: ALICE_UID,
      orderId: "ord_ref_1",
      orderReference: "MLA-REF-001",
      amountKobo: 30000,
      reason: "Convert demo to real NGN attempt",
      status: "PENDING",
      demoRefund: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Exact matching refund succeeds
  await assertSucceeds(
    aliceDb.collection("refunds").doc("ref_ok").set({
      userId: ALICE_UID,
      orderId: "ord_ref_1",
      orderReference: "MLA-REF-001",
      amountKobo: 30000,
      reason: "Order delayed",
      status: "PENDING",
      demoRefund: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

