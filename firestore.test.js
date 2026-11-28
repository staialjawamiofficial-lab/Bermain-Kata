const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_rangkai_123";
const BOB_UID = "bob_rangkai_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function buildProfilePayload(uid, overrides = {}) {
  const past = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "Pemain Kata",
    totalScore: 0,
    coins: 50,
    highestLevel: 1,
    completedLevels: [],
    blitzBestScore: 0,
    katlaWins: 0,
    wordsSolved: 0,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function buildSessionPayload(uid, overrides = {}) {
  return {
    userId: uid,
    mode: "ADVENTURE",
    score: 180,
    wordsCount: 4,
    detail: "Level 1 • Alam Nusantara",
    createdAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write profile or sessions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .set(buildSessionPayload(ALICE_UID))
  );
});

test("Owner can create and partially update PlayerProfile mirroring Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(buildProfilePayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  await assertSucceeds(
    profileRef.update({
      totalScore: 240,
      coins: 65,
      highestLevel: 2,
      completedLevels: [1],
      wordsSolved: 4,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Profile rejects shadow fields, immutable mutations, invalid bounds, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(profileRef.set(buildProfilePayload(ALICE_UID)));

  // Shadow/ghost field on update
  await assertFails(
    profileRef.update({
      totalScore: 999,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating createdAt
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Invalid highestLevel (< 1)
  await assertFails(
    profileRef.update({
      highestLevel: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .set(buildProfilePayload(BOB_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Extra @DocumentId 'id' field on create
  await assertFails(
    testEnv
      .authenticatedContext(BOB_UID)
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(buildProfilePayload(BOB_UID, { id: BOB_UID }))
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's profile or sessions", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(buildProfilePayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_alice")
      .set(buildSessionPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      coins: 9999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_hack")
      .set(buildSessionPayload(BOB_UID))
  );
});

test("Owner can list empty/non-empty sessions, create valid sessions, and cannot update sessions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sessionsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions");

  // Empty list query must succeed (no undefined existing() property trap)
  await assertSucceeds(sessionsRef.orderBy("createdAt", "desc").limit(20).get());

  // Valid create for each mode
  await assertSucceeds(
    sessionsRef.doc("sess_1").set(buildSessionPayload(ALICE_UID, { mode: "ADVENTURE" }))
  );
  await assertSucceeds(
    sessionsRef.doc("sess_2").set(
      buildSessionPayload(ALICE_UID, {
        mode: "BLITZ",
        score: 320,
        wordsCount: 7,
        detail: "Tantangan Kilat • 7 kata",
      })
    )
  );
  await assertSucceeds(
    sessionsRef.doc("sess_3").set(
      buildSessionPayload(ALICE_UID, {
        mode: "KATLA",
        score: 150,
        wordsCount: 1,
        detail: "Katla: BATIK (3 tebakan)",
      })
    )
  );

  await assertSucceeds(sessionsRef.orderBy("createdAt", "desc").limit(20).get());

  // Reject invalid mode
  await assertFails(
    sessionsRef
      .doc("sess_bad")
      .set(buildSessionPayload(ALICE_UID, { mode: "UNKNOWN" }))
  );

  // Reject @DocumentId 'id' field in session
  await assertFails(
    sessionsRef
      .doc("sess_id_leak")
      .set(buildSessionPayload(ALICE_UID, { id: "sess_id_leak" }))
  );

  // Reject updates on immutable session log
  await assertFails(sessionsRef.doc("sess_1").update({ score: 9999 }));
});
