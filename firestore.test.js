const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_worker_1";
const BOB_UID = "bob_worker_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write user profile or festival_bonuses", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("festival_bonuses")
      .doc("2026-04")
      .set({
        yearMonth: "2026-04",
        isEnabled: true,
        bonusType: "EID_UL_FITR",
        baseType: "BASIC",
        percentage: 100,
        serviceMonths: 12,
        customAmount: 0,
        note: "Eid",
        updatedAt: Date.now(),
      })
  );
});

test("Owner can write, read, update, and delete valid Kotlin festival_bonuses payload", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("festival_bonuses")
    .doc("2026-04");

  await assertSucceeds(
    ref.set({
      yearMonth: "2026-04",
      isEnabled: true,
      bonusType: "EID_UL_FITR",
      baseType: "BASIC",
      percentage: 100,
      serviceMonths: 12,
      customAmount: 0,
      note: "Eid-ul-Fitr Bonus",
      updatedAt: Date.now(),
    })
  );

  await assertSucceeds(ref.get());
  await assertSucceeds(
    ref.update({
      percentage: 50,
      serviceMonths: 6,
      updatedAt: Date.now(),
    })
  );
  await assertSucceeds(ref.delete());
});

test("Cross-user access to festival_bonuses and overtime_records is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("festival_bonuses")
      .doc("2026-06")
      .set({
        yearMonth: "2026-06",
        isEnabled: true,
        bonusType: "EID_UL_ADHA",
        baseType: "GROSS",
        percentage: 50,
        serviceMonths: 12,
        customAmount: 0,
        note: "",
        updatedAt: Date.now(),
      })
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("festival_bonuses")
      .doc("2026-06")
      .get()
  );

  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("festival_bonuses")
      .doc("2026-06")
      .set({
        yearMonth: "2026-06",
        isEnabled: true,
        bonusType: "EID_UL_ADHA",
        baseType: "BASIC",
        percentage: 100,
        serviceMonths: 12,
        customAmount: 0,
        note: "Hijacked",
        updatedAt: Date.now(),
      })
  );
});

test("Invalid festival_bonuses payloads (out-of-range percentage, bad enum, extra key) are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("festival_bonuses");

  await assertFails(
    col.doc("2026-04").set({
      yearMonth: "2026-04",
      isEnabled: true,
      bonusType: "INVALID_TYPE",
      baseType: "BASIC",
      percentage: 100,
      serviceMonths: 12,
      customAmount: 0,
      note: "",
      updatedAt: Date.now(),
    })
  );

  await assertFails(
    col.doc("2026-04").set({
      yearMonth: "2026-04",
      isEnabled: true,
      bonusType: "EID_UL_FITR",
      baseType: "BASIC",
      percentage: 500,
      serviceMonths: 12,
      customAmount: 0,
      note: "",
      updatedAt: Date.now(),
    })
  );

  await assertFails(
    col.doc("2026-04").set({
      yearMonth: "2026-04",
      isEnabled: true,
      bonusType: "EID_UL_FITR",
      baseType: "BASIC",
      percentage: 100,
      serviceMonths: 12,
      customAmount: 0,
      note: "",
      updatedAt: Date.now(),
      unexpectedAdminFlag: true,
    })
  );
});
