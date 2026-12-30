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

function validWordPayload(userId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId,
    word: "serendipity",
    phonetic: "/ˌser.ənˈdɪp.ə.ti/",
    partOfSpeech: "noun",
    meaningVi: "sự tình cờ may mắn",
    simpleDefinitionEn: "Finding something good by chance.",
    exampleEn: "Meeting her at the bookshop was pure serendipity.",
    exampleVi: "Gặp cô ấy ở hiệu sách thật là một sự tình cờ may mắn.",
    synonyms: ["chance", "luck", "fortune"],
    memoryTipVi: "Nhớ âm 'seren' êm dịu như một món quà bất ngờ.",
    topic: "Hằng ngày",
    intervalDays: 0,
    easeFactor: 2.5,
    repetitions: 0,
    lapses: 0,
    nextReviewAtMillis: Date.now() - 1000,
    lastReviewedAtMillis: 0,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validPrefsPayload(userId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId,
    selectedTopics: ["Hằng ngày", "Công việc"],
    wordsPerReminder: 3,
    remindersEnabled: true,
    morningEnabled: true,
    morningHour: 7,
    morningMinute: 30,
    noonEnabled: true,
    noonHour: 12,
    noonMinute: 15,
    eveningEnabled: true,
    eveningHour: 20,
    eveningMinute: 30,
    speechRate: 0.95,
    streakCount: 0,
    lastStudyDay: "",
    createdAt: past,
    updatedAt: past,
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

test("Unauthenticated user cannot read or write words or settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("words").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("words")
      .doc("word_1")
      .set(validWordPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .set(validPrefsPayload(ALICE_UID))
  );
});

test("Owner can list empty collection, create, review, edit, and delete words", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const wordsCol = aliceDb.collection("users").doc(ALICE_UID).collection("words");

  // Empty subcollection list must succeed
  await assertSucceeds(wordsCol.get());

  // Create
  const wordRef = wordsCol.doc("word_1");
  await assertSucceeds(wordRef.set(validWordPayload(ALICE_UID)));

  // Review action update (SRS fields + updatedAt)
  await assertSucceeds(
    wordRef.update({
      intervalDays: 1,
      easeFactor: 2.5,
      repetitions: 1,
      lapses: 0,
      nextReviewAtMillis: Date.now() + 86400000,
      lastReviewedAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Content edit action update
  await assertSucceeds(
    wordRef.update({
      meaningVi: "sự may mắn tình cờ",
      topic: "Cảm xúc",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete
  await assertSucceeds(wordRef.delete());
});

test("Rejects invalid word payloads, extra id field, shadow fields, future timestamps, and immutable field edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const wordsCol = aliceDb.collection("users").doc(ALICE_UID).collection("words");

  // Reject @DocumentId `id` field in payload
  await assertFails(
    wordsCol.doc("word_id").set(validWordPayload(ALICE_UID, { id: "word_id" }))
  );

  // Reject shadow field
  await assertFails(
    wordsCol.doc("word_shadow").set(validWordPayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject future timestamp
  await assertFails(
    wordsCol.doc("word_future").set(
      validWordPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Reject out-of-range easeFactor
  await assertFails(
    wordsCol.doc("word_ease").set(validWordPayload(ALICE_UID, { easeFactor: 0.5 }))
  );

  // Reject spoofed userId
  await assertFails(
    wordsCol.doc("word_spoof").set(validWordPayload(BOB_UID))
  );

  // Create valid doc, then test immutable createdAt & mixed action rejection
  const wordRef = wordsCol.doc("word_valid");
  await assertSucceeds(wordRef.set(validWordPayload(ALICE_UID)));

  await assertFails(
    wordRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mixing content field + SRS field in wrong action? No, both allowed separately, so test bogus field
  await assertFails(
    wordRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access is strictly denied for words and settings", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("words")
      .doc("bob_w1")
      .set(validWordPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("preferences")
      .set(validPrefsPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("words").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("words").doc("bob_w1").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("words")
      .doc("bob_w1")
      .update({ meaningVi: "hijack", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
});

test("Owner preferences create, update, and validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const prefsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("preferences");

  await assertSucceeds(prefsRef.set(validPrefsPayload(ALICE_UID)));

  await assertSucceeds(
    prefsRef.update({
      wordsPerReminder: 5,
      morningHour: 8,
      morningMinute: 0,
      speechRate: 0.85,
      streakCount: 3,
      lastStudyDay: "2026-12-30",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range wordsPerReminder
  await assertFails(
    prefsRef.update({
      wordsPerReminder: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject wrong settingId
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("other")
      .set(validPrefsPayload(ALICE_UID))
  );
});
