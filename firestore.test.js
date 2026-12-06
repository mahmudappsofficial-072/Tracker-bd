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

function validProfilePayload(overrides = {}) {
  return {
    userName: "Abdul Karim",
    companyName: "Dhaka Knitwear Ltd",
    designation: "Operator",
    workerId: "OP-1024",
    grade: "Grade 4",
    isCustomSalary: false,
    basicSalary: 8390.0,
    houseRent: 4195.0,
    medicalAllowance: 750.0,
    conveyanceAllowance: 450.0,
    foodAllowance: 1250.0,
    attendanceBonus: 1000.0,
    maxAbsentForBonus: 0,
    maxLeaveForBonus: -1,
    nightBillRate: 150.0,
    tiffinBillRate: 50.0,
    customOtRate: 0.0,
    monthlyOtTargetHours: 60.0,
    language: "bn",
    lastSyncTime: Date.now(),
    hasAcceptedPrivacyPolicy: true,
    privacyPolicyAcceptedAt: Date.now() - 5000,
    consentAudit: {
      isConsentGiven: true,
      policyVersion: "2026-10-30",
      appVersion: "1.1.2",
      consentDeclaration: "User agreed to Terms and Privacy Policy before storing salary and overtime data in Firestore.",
      consentTimestamp: Date.now() - 5000,
      consentDateTimeBD: "2026-12-04 01:00:00 PM (Asia/Dhaka, UTC+06:00)",
      consentDateTimeIso: "2026-12-04T07:00:00Z",
    },
    ...overrides,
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

test("app_config allows unauthenticated get only on version_control and denies list/writes/other docs", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("app_config").doc("version_control").set({
      min_version_code: 30,
      latest_version_code: 34,
      force_update: false,
    });
    await db.collection("app_config").doc("internal_secrets").set({
      note: "restricted",
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("app_config").doc("version_control").get());
  await assertFails(unauthDb.collection("app_config").doc("internal_secrets").get());
  await assertFails(unauthDb.collection("app_config").get());
  await assertFails(
    unauthDb.collection("app_config").doc("version_control").set({ min_version_code: 1 })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("app_config").doc("version_control").get());
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(
    aliceDb.collection("app_config").doc("version_control").update({ latest_version_code: 99 })
  );
});

test("Unauthenticated user cannot read or write any user profile or subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload()));
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("overtime_records").get()
  );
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

test("New user can create, merge-update, list, and delete across all 7 Kotlin collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const now = Date.now();

  // 1. Consent-first create -> full profile merge -> lastSyncTime merge
  await assertSucceeds(
    userRef.set(
      {
        hasAcceptedPrivacyPolicy: true,
        privacyPolicyAcceptedAt: now,
        consentAudit: {
          isConsentGiven: true,
          policyVersion: "2026-10-30",
          appVersion: "1.1.2",
        },
      },
      { merge: true }
    )
  );
  await assertSucceeds(userRef.set(validProfilePayload(), { merge: true }));
  await assertSucceeds(userRef.set({ lastSyncTime: now + 100 }, { merge: true }));
  await assertSucceeds(userRef.get());

  // 2. overtime_records + delta query
  const otRef = userRef.collection("overtime_records").doc("2026-12-04");
  await assertSucceeds(
    otRef.set(
      {
        id: 1,
        date: "2026-12-04",
        yearMonth: "2026-12",
        otHours: 3.5,
        hasNightBill: false,
        hasTiffinBill: true,
        isHoliday: false,
        shiftType: "REGULAR",
        note: "Line 2 urgent shipment",
        hourlyRateSnapshot: 80.67,
        calculatedAmount: 282.35,
        createdAt: now,
        updatedAt: now,
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    userRef.collection("overtime_records").where("updatedAt", ">", 0).get()
  );

  // 3. piece_rate_records + delta query
  const prRef = userRef.collection("piece_rate_records").doc("101");
  await assertSucceeds(
    prRef.set(
      {
        id: 101,
        date: "2026-12-04",
        yearMonth: "2026-12",
        itemName: "Collar Attach",
        pieceCount: 180,
        ratePerPiece: 2.5,
        totalAmount: 450.0,
        note: "",
        createdAt: now,
        updatedAt: now,
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    userRef.collection("piece_rate_records").where("updatedAt", ">", 0).get()
  );

  // 4. monthly_salary_settings
  const msRef = userRef.collection("monthly_salary_settings").doc("2026-12");
  await assertSucceeds(
    msRef.set(
      {
        yearMonth: "2026-12",
        basicSalary: 8390.0,
        houseRent: 4195.0,
        medicalAllowance: 750.0,
        conveyanceAllowance: 450.0,
        foodAllowance: 1250.0,
        grossSalary: 15035.0,
        hourlyOtRate: 80.67,
        attendanceBonus: 1000.0,
        maxAbsentForBonus: 0,
        maxLeaveForBonus: -1,
        nightBillRate: 150.0,
        tiffinBillRate: 50.0,
        isCustomSalary: false,
        userName: "Abdul Karim",
        companyName: "Dhaka Knitwear Ltd",
        designation: "Operator",
        workerId: "OP-1024",
        grade: "Grade 4",
        customOtRate: 0.0,
        monthlyOtTargetHours: 60.0,
        isLocked: false,
        lockedAt: 0,
        updatedAt: now,
      },
      { merge: true }
    )
  );

  // 5. deduction_records (legacy without updatedAt + new with updatedAt + delta query)
  const dedLegacyRef = userRef.collection("deduction_records").doc("200");
  await assertSucceeds(
    dedLegacyRef.set(
      {
        id: 200,
        type: "ADVANCE",
        date: "2026-12-03",
        yearMonth: "2026-12",
        amount: 500.0,
        description: "Legacy advance",
        createdAt: now - 1000,
      },
      { merge: true }
    )
  );
  const dedRef = userRef.collection("deduction_records").doc("201");
  await assertSucceeds(
    dedRef.set(
      {
        id: 201,
        type: "APON_BAZAR",
        date: "2026-12-04",
        yearMonth: "2026-12",
        amount: 650.0,
        description: "Groceries",
        createdAt: now,
        updatedAt: now,
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    dedLegacyRef.set({ updatedAt: now + 50, amount: 550.0 }, { merge: true })
  );
  await assertSucceeds(
    userRef.collection("deduction_records").where("createdAt", ">", 0).get()
  );
  await assertSucceeds(
    userRef.collection("deduction_records").where("updatedAt", ">", 0).get()
  );

  // 6. trash_records + expire query + delete
  const trRef = userRef.collection("trash_records").doc("301");
  await assertSucceeds(
    trRef.set(
      {
        id: 301,
        itemType: "OT",
        originalId: 1,
        title: "OT: 2026-12-04",
        subtitle: "3.5 hrs",
        date: "2026-12-04",
        jsonData: "{\"id\":1,\"date\":\"2026-12-04\",\"otHours\":3.5}",
        deletedAt: now,
        expireAt: now + 86400000,
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    userRef.collection("trash_records").where("deletedAt", "<=", now + 1000).get()
  );
  await assertSucceeds(trRef.delete());

  // 7. festival_bonuses
  const fbRef = userRef.collection("festival_bonuses").doc("2026-04");
  await assertSucceeds(
    fbRef.set(
      {
        yearMonth: "2026-04",
        isEnabled: true,
        bonusType: "EID_UL_FITR",
        baseType: "BASIC",
        percentage: 100,
        serviceMonths: 12,
        customAmount: 0,
        note: "Eid-ul-Fitr Bonus",
        updatedAt: now,
      },
      { merge: true }
    )
  );
  await assertSucceeds(fbRef.get());
  await assertSucceeds(fbRef.delete());

  // 8. deleted_records tombstone + delta query + delete
  const tombRef = userRef.collection("deleted_records").doc("OT_2026-12-04");
  await assertSucceeds(
    tombRef.set(
      {
        collectionType: "OT",
        targetId: "2026-12-04",
        deletedAt: now,
        updatedAt: now,
        expireAt: now + 2592000000,
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    tombRef.set({ updatedAt: now + 100 }, { merge: true })
  );
  await assertSucceeds(
    userRef.collection("deleted_records").where("updatedAt", ">", 0).get()
  );
  await assertSucceeds(tombRef.delete());
});

test("Legacy users with extra unknown keys, empty language, and null fields work 100% seamlessly", async () => {
  const now = Date.now();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const userRef = ctx.firestore().collection("users").doc(ALICE_UID);
    await userRef.set({
      uid: ALICE_UID,
      email: "alice@example.com",
      cloudSyncStatus: "Synced",
      lastCloudSyncTime: now - 86400000,
      userName: "Legacy User",
      grade: null,
      maxLeaveForBonus: null,
      privacyPolicyAcceptedAt: null,
      language: "",
      hasAcceptedPrivacyPolicy: true,
      basicSalary: 8000,
    });
    await userRef.collection("overtime_records").doc("2025-05-10").set({
      id: 1,
      date: "2025-05-10",
      yearMonth: "2025-05",
      otHours: 4.0,
      shiftType: "REGULAR",
      note: null,
      legacyTag: "v1_import",
    });
    await userRef.collection("monthly_salary_settings").doc("2025-05").set({
      yearMonth: "2025-05",
      basicSalary: 8000,
      maxLeaveForBonus: null,
      legacySnapshotFlag: true,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceUserRef = aliceDb.collection("users").doc(ALICE_UID);

  // Merge lastSyncTime onto legacy user doc containing unknown keys, empty language, and null fields
  await assertSucceeds(aliceUserRef.set({ lastSyncTime: now }, { merge: true }));

  // Consent backfill merge onto legacy user doc
  await assertSucceeds(
    aliceUserRef.set(
      {
        privacyPolicyAcceptedAt: now,
        consentAudit: {
          isConsentGiven: true,
          consentTimestamp: now,
          policyVersion: "2026-10-30",
        },
      },
      { merge: true }
    )
  );

  // Merge update onto legacy overtime record and monthly salary doc containing legacy keys & null fields
  await assertSucceeds(
    aliceUserRef.collection("overtime_records").doc("2025-05-10").set(
      {
        id: 1,
        date: "2025-05-10",
        yearMonth: "2025-05",
        otHours: 5.0,
        shiftType: "DAY",
        updatedAt: now,
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    aliceUserRef.collection("monthly_salary_settings").doc("2025-05").set(
      {
        yearMonth: "2025-05",
        basicSalary: 8500,
        updatedAt: now,
      },
      { merge: true }
    )
  );

  // Non-merge full profile wipe (deleteAllUserData) cleanly overwrites and drops legacy unknown keys
  await assertSucceeds(aliceUserRef.set(validProfilePayload({ userName: "", lastSyncTime: 0 })));
});

test("Cross-user access across all paths is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const aliceRef = ctx.firestore().collection("users").doc(ALICE_UID);
    await aliceRef.set(validProfilePayload());
    await aliceRef.collection("overtime_records").doc("2026-12-04").set({
      date: "2026-12-04",
      yearMonth: "2026-12",
      otHours: 2.0,
      shiftType: "REGULAR",
    });
    await aliceRef.collection("festival_bonuses").doc("2026-06").set({
      yearMonth: "2026-06",
      bonusType: "EID_UL_ADHA",
      baseType: "GROSS",
      percentage: 50,
      serviceMonths: 12,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).set({ lastSyncTime: Date.now() }, { merge: true }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("overtime_records").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("festival_bonuses").doc("2026-06").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("festival_bonuses").doc("2026-06").delete()
  );
});

test("New ghost fields, invalid types, out-of-range values, required-key deletions, and oversized doc IDs are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Create with ghost field fails
  await assertFails(userRef.set(validProfilePayload({ isAdmin: true })));

  // Valid create, then update with ghost field or invalid numeric fails
  await assertSucceeds(userRef.set(validProfilePayload()));
  await assertFails(userRef.set({ isAdmin: true }, { merge: true }));
  await assertFails(userRef.update({ basicSalary: -100 }));
  await assertFails(userRef.update({ maxAbsentForBonus: 99 }));

  const otCol = userRef.collection("overtime_records");
  // Overwriting existing doc without required keys fails
  await assertSucceeds(otCol.doc("2026-12-04").set({
    date: "2026-12-04",
    yearMonth: "2026-12",
    otHours: 2.0,
    shiftType: "REGULAR",
  }));
  await assertFails(otCol.doc("2026-12-04").set({
    date: "2026-12-04",
  }));

  // Subcollection invalid payloads & oversized doc ID
  await assertFails(otCol.doc("x".repeat(129)).set({
    date: "2026-12-04",
    yearMonth: "2026-12",
    otHours: 2.0,
    shiftType: "REGULAR",
  }));
  await assertFails(otCol.doc("2026-12-04").set({
    date: "2026-12-04",
    yearMonth: "2026-12",
    otHours: 25.0,
    shiftType: "REGULAR",
  }));
  await assertFails(otCol.doc("2026-12-04").set({
    date: "2026-12-04",
    yearMonth: "2026-12",
    otHours: 2.0,
    shiftType: "UNKNOWN_SHIFT",
  }));

  // Festival bonus invalid payloads
  const fbCol = userRef.collection("festival_bonuses");
  await assertFails(fbCol.doc("2026-04").set({
    yearMonth: "2026-04",
    bonusType: "INVALID_TYPE",
    baseType: "BASIC",
    percentage: 100,
    serviceMonths: 12,
  }));
  await assertFails(fbCol.doc("2026-04").set({
    yearMonth: "2026-04",
    bonusType: "EID_UL_FITR",
    baseType: "BASIC",
    percentage: 500,
    serviceMonths: 12,
  }));
  await assertFails(fbCol.doc("2026-04").set({
    yearMonth: "2026-04",
    bonusType: "EID_UL_FITR",
    baseType: "BASIC",
    percentage: 100,
    serviceMonths: 12,
    unexpectedAdminFlag: true,
  }));

  // deleted_records invalid payloads, cross-user, and unauthenticated checks
  const tombCol = userRef.collection("deleted_records");
  await assertFails(tombCol.doc("BAD_TYPE").set({
    collectionType: "UNKNOWN_COLLECTION",
    targetId: "123",
    deletedAt: Date.now(),
    updatedAt: Date.now(),
  }));
  await assertFails(tombCol.doc("EMPTY_TARGET").set({
    collectionType: "OT",
    targetId: "",
    deletedAt: Date.now(),
    updatedAt: Date.now(),
  }));
  await assertFails(tombCol.doc("GHOST_KEY").set({
    collectionType: "OT",
    targetId: "2026-12-04",
    deletedAt: Date.now(),
    updatedAt: Date.now(),
    isAdmin: true,
  }));
  await assertFails(tombCol.doc("NEG_TIME").set({
    collectionType: "PIECE",
    targetId: "55",
    deletedAt: -1,
    updatedAt: Date.now(),
  }));

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("deleted_records").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("deleted_records").doc("OT_2026-12-04").set({
    collectionType: "OT",
    targetId: "2026-12-04",
    deletedAt: Date.now(),
    updatedAt: Date.now(),
  }));
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("deleted_records").get());
});

test("Restored original string character bounds accept max and reject overflow", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const now = Date.now();

  // userName max 120
  await assertSucceeds(userRef.set(validProfilePayload({ userName: "u".repeat(120) })));
  await assertFails(userRef.update({ userName: "u".repeat(121) }));

  // overtime note max 500
  const otRef = userRef.collection("overtime_records").doc("2026-12-04");
  await assertSucceeds(otRef.set({
    date: "2026-12-04",
    yearMonth: "2026-12",
    otHours: 2.0,
    shiftType: "REGULAR",
    note: "n".repeat(500),
  }));
  await assertFails(otRef.update({ note: "n".repeat(501) }));

  // trash jsonData max 5000
  const trRef = userRef.collection("trash_records").doc("401");
  await assertSucceeds(trRef.set({
    itemType: "OT",
    jsonData: "j".repeat(5000),
    deletedAt: now,
  }));
  await assertFails(trRef.update({ jsonData: "j".repeat(5001) }));
});

test("Hardened consentAudit allows valid timestamps and legacy partial backfill while blocking ghost keys or oversized values", async () => {
  const now = Date.now();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      hasAcceptedPrivacyPolicy: true,
      consentAudit: {
        isConsentGiven: true,
        legacyConsentSource: "v1_dialog",
      },
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Legacy consent backfill merge preserving legacyConsentSource succeeds
  await assertSucceeds(
    userRef.set(
      {
        privacyPolicyAcceptedAt: now,
        consentAudit: {
          policyVersion: "2026-10-30",
          appVersion: "1.1.2",
          consentTimestamp: now,
          consentServerTimestamp: new Date(now - 1000),
        },
      },
      { merge: true }
    )
  );

  // Injecting unknown ghost key or oversized declaration inside consentAudit fails
  await assertFails(
    userRef.set(
      {
        consentAudit: {
          maliciousRole: "superadmin",
        },
      },
      { merge: true }
    )
  );
  await assertFails(
    userRef.set(
      {
        consentAudit: {
          consentDeclaration: "d".repeat(301),
        },
      },
      { merge: true }
    )
  );
  await assertFails(
    userRef.set(
      {
        consentAudit: {
          consentServerTimestamp: new Date(now + 60000),
        },
      },
      { merge: true }
    )
  );
});

