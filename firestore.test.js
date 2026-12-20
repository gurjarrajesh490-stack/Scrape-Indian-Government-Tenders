const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSavedTenderPayload(uid, tenderId, nowOffsetMs = -1000) {
  const ts = new Date(Date.now() + nowOffsetMs);
  return {
    userId: uid,
    tenderId: tenderId,
    title: "Construction of CC Road in Kotputli Ward 14",
    department: "PWD Rajasthan",
    sourcePortal: "eProc Rajasthan",
    city: "kotputli",
    state: "rajasthan",
    category: "Construction",
    estimatedValue: 18500000,
    emdAmount: 370000,
    closingDate: "2026-12-28",
    pdfUrl: "https://eproc.rajasthan.gov.in/nicgep/app",
    createdAt: ts,
    updatedAt: ts,
  };
}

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Public read allowed on tenders; client writes strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("tenders").doc("GEM-2026-001").set({
      tender_id: "GEM-2026-001",
      title: "Solar Street Light Supply Jaipur",
      department: "GeM",
      source_portal: "GeM",
      city: "jaipur",
      state: "rajasthan",
      category: "Supply",
      estimated_value: 4500000,
      emd_amount: 90000,
      closing_date: "2026-12-25",
      pdf_url: "https://gem.gov.in/view_contracts",
      updated_at: new Date(Date.now() - 1000),
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(unauthDb.collection("tenders").get());
  await assertSucceeds(unauthDb.collection("tenders").doc("GEM-2026-001").get());
  await assertFails(
    aliceDb.collection("tenders").doc("GEM-2026-002").set({
      tender_id: "GEM-2026-002",
      title: "Tampered Tender",
    })
  );
  await assertFails(
    aliceDb.collection("tenders").doc("GEM-2026-001").delete()
  );
});

test("Unauthenticated users cannot access savedTenders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("savedTenders").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("savedTenders")
      .doc("GEM-2026-001")
      .set(validSavedTenderPayload(ALICE_UID, "GEM-2026-001"))
  );
});

test("Owner can create, read, update, and delete savedTenders with valid Kotlin payload", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("savedTenders")
    .doc("RJ-PWD-2026-101");

  await assertSucceeds(
    ref.set(validSavedTenderPayload(ALICE_UID, "RJ-PWD-2026-101", -10000))
  );
  await assertSucceeds(ref.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedTenders").get()
  );

  // Partial update preserves immutable createdAt, userId, tenderId
  await assertSucceeds(
    ref.update({
      title: "Updated CC Road Tender Title",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject extra ghost field / @DocumentId 'id'
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("savedTenders")
      .doc("RJ-PWD-2026-102")
      .set({
        ...validSavedTenderPayload(ALICE_UID, "RJ-PWD-2026-102"),
        id: "RJ-PWD-2026-102",
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("savedTenders")
      .doc("RJ-PWD-2026-103")
      .set(validSavedTenderPayload(ALICE_UID, "RJ-PWD-2026-103", 60000))
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to savedTenders is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("savedTenders")
      .doc("BOB-001")
      .set(validSavedTenderPayload(BOB_UID, "BOB-001"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("savedTenders")
      .doc("BOB-001")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("savedTenders")
      .doc("BOB-001")
      .delete()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("savedTenders")
      .doc("ALICE-INJECT")
      .set(validSavedTenderPayload(ALICE_UID, "ALICE-INJECT"))
  );
});
